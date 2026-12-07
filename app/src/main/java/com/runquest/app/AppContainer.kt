package com.runquest.app

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.runquest.app.data.account.AccountPrefs
import com.runquest.app.data.account.AuthRepository
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.location.LocationClient
import com.runquest.app.data.places.BundledStops
import com.runquest.app.data.places.BundledStopsSource
import com.runquest.app.data.places.PlacesSource
import com.runquest.app.data.places.StopCache
import com.runquest.app.data.places.StopRepository
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.DungeonRepository
import com.runquest.app.data.repository.PetRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.RaidRewardRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.data.sensor.StepCounterClient
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.data.social.SocialRepository
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.CloudSyncRepository
import com.runquest.app.data.sync.FirestoreCloudSync
import com.runquest.app.data.sync.LocalDataStore
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.data.tracking.ActiveRunStore
import com.runquest.app.domain.RandomStopRewardRoller
import com.runquest.app.domain.StopRewardRoller
import com.runquest.app.domain.FilterConfig
import com.runquest.app.domain.LootRoller
import com.runquest.app.domain.RandomLootRoller
import com.runquest.app.service.TrackingController
import com.runquest.app.service.TrackingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

/** Firebase 가 설정된 빌드에서만 만들어지는 계정·동기화·소셜 구성 요소 */
class FirebaseServices(
    val auth: FirebaseAuth,
    val firestore: FirebaseFirestore,
    val cloudSync: CloudSync,
    val syncRepository: CloudSyncRepository,
    val socialRepository: SocialRepository,
)

/** 간단한 수동 의존성 주입 컨테이너. 앱 전체에서 하나만 존재한다. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** 앱 수명 동안 살아 있는 백그라운드 작업용 (클라우드 반영 등) */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val databaseLazy = lazy { AppDatabase.create(appContext) }
    val database: AppDatabase by databaseLazy
    val locationClient: LocationClient by lazy { LocationClient(appContext) }
    val stepCounter: StepCounterClient by lazy { StepCounterClient(appContext) }
    val appSettings: AppSettings by lazy { AppSettings(appContext) }

    val accountPrefs: AccountPrefs by lazy { AccountPrefs(appContext) }
    val authRepository: AuthRepository by lazy { AuthRepository(appContext) }
    // 로그아웃·계정 삭제 때 기기의 거점 목록 캐시도 지운다
    val localDataStore: LocalDataStore by lazy { LocalDataStore(database) { stopRepository.clear() } }

    /** google-services.json 없이 빌드했으면 null ("로컬 전용 모드") */
    val firebase: FirebaseServices? by lazy {
        val auth = authRepository.auth ?: return@lazy null
        val firestore = FirebaseFirestore.getInstance()
        FirebaseServices(
            auth = auth,
            firestore = firestore,
            cloudSync = FirestoreCloudSync(firestore, auth, localDataStore, accountPrefs, appSettings, appScope),
            syncRepository = CloudSyncRepository(firestore, localDataStore, accountPrefs, appSettings),
            socialRepository = SocialRepository(firestore, accountPrefs),
        )
    }
    private val cloudSync: CloudSync get() = firebase?.cloudSync ?: NoOpCloudSync

    val runRepository: RunRepository by lazy { RunRepository(database, cloudSync) }
    val characterRepository: CharacterRepository by lazy { CharacterRepository(database, cloudSync) }
    val itemRepository: ItemRepository by lazy { ItemRepository(database, cloudSync) }
    val raidRewardRepository: RaidRewardRepository by lazy { RaidRewardRepository(database, cloudSync) }
    val dungeonRepository: DungeonRepository by lazy { DungeonRepository(database, cloudSync) }
    val petRepository: PetRepository by lazy { PetRepository(database, cloudSync) }

    /**
     * 거점 목록 출처: 앱에 든 한국 거점 데이터(OpenStreetMap, tools/build_stops.py). 위치를 밖으로 보내지 않는다.
     * 테스트에서 stopRepository 를 처음 쓰기 전에 바꿀 수 있다.
     */
    var placesSource: PlacesSource = BundledStopsSource { appContext.assets.open(BundledStops.ASSET) }

    /** 주변 거점 (캐시는 noBackupFilesDir: 기기 자동 백업 제외) */
    val stopRepository: StopRepository by lazy {
        StopRepository(
            // 늦게 바인딩: placesSource 를 나중에 바꿔도 반영된다
            source = PlacesSource { center, radius -> placesSource.fetch(center, radius) },
            cache = StopCache(File(appContext.noBackupFilesDir, "nearby_stops.json")),
            visitDao = database.stopVisitDao(),
            scope = appScope,
            // 앱을 업데이트하면 거점 데이터도 바뀌므로, 그 전에 저장한 목록은 다시 찾는다
            notBefore = { appUpdatedAt },
        )
    }

    /** 앱을 설치·업데이트한 시각 */
    private val appUpdatedAt: Long by lazy {
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).lastUpdateTime }.getOrDefault(0L)
    }

    /** 드롭 추첨기. 스크린샷 테스트에서 결과를 고정하려고 trackingManager 를 처음 쓰기 전에 바꿀 수 있다. */
    var lootRoller: LootRoller = RandomLootRoller()

    /** 거점 보상 추첨기 (골드 확정 + 확률로 알). lootRoller 와 마찬가지로 테스트에서 바꿀 수 있다. */
    var stopRewardRoller: StopRewardRoller = RandomStopRewardRoller()

    val trackingManager: TrackingManager by lazy {
        TrackingManager(
            filterConfig = FilterConfig(allowMock = BuildConfig.ALLOW_MOCK_LOCATION),
            // 늦게 바인딩: lootRoller·stopRewardRoller 를 나중에 바꿔도 반영된다
            lootRoller = LootRoller { level -> lootRoller.roll(level) },
            store = ActiveRunStore(database),
            scope = appScope,
            stopRewardRoller = StopRewardRoller { level -> stopRewardRoller.roll(level) },
        )
    }

    private var recoveryJob: Job? = null
    private var settingsJob: Job? = null
    private var stopsJob: Job? = null

    /** 설정 "주변 거점 찾기"를 거점 저장소에 반영하고, 주변 거점·오늘 받은 거점을 진행 중인 러닝에 넣는다. */
    fun startStopsSync() {
        if (stopsJob == null) {
            stopsJob = appScope.launch {
                launch { appSettings.settings.map { it.findStops }.distinctUntilChanged().collect { stopRepository.setEnabled(it) } }
                stopRepository.state.collect { trackingManager.updateStops(it.stops, it.visitedToday) }
            }
        }
    }

    /** 설정(자동 일시정지·걸음 검사)이 바뀌면 진행 중인 러닝에도 바로 반영한다. */
    fun startSettingsSync() {
        if (settingsJob == null) {
            settingsJob = appScope.launch {
                appSettings.settings.collect { trackingManager.updateConfig(it.trackingConfig()) }
            }
        }
    }

    /** 앱 시작 시: 강제 종료로 멈춘 러닝이 저장되어 있으면 일시정지 상태로 복원한다. */
    fun startRecovery() {
        if (recoveryJob == null) recoveryJob = appScope.launch { trackingManager.restoreFromStore() }
    }

    suspend fun awaitRecovery() {
        startRecovery()
        recoveryJob?.join()
    }
    val trackingController: TrackingController by lazy { TrackingController(appContext, trackingManager) }

    /**
     * 백그라운드 작업을 멈추고 DB 를 닫는다. 앱에서는 프로세스와 수명이 같아 부르지 않는다.
     * 테스트는 매번 새 앱(컨테이너)을 만들므로, 끝날 때 불러 이전 테스트의 작업·DB 연결이
     * 공용 작업 스레드를 붙잡아 다음 테스트의 DB 읽기가 멈추는 일을 막는다.
     */
    fun close() {
        appScope.cancel()
        if (databaseLazy.isInitialized()) database.close()
    }
}
