package com.runquest.app.screenshots

import com.runquest.app.ui.navigation.RunQuestNavHost
import com.runquest.app.ui.social.LeaderboardScreen
import com.runquest.app.ui.social.LeaderboardViewModel
import com.runquest.app.ui.social.RankingSource
import com.runquest.app.domain.social.RankingEntry
import android.Manifest
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.runquest.app.CloseAppContainerRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.runquest.app.RunQuestApplication
import com.runquest.app.data.db.EggEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.db.StopVisitEntity
import com.runquest.app.data.places.PlacesSource
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.Loadout
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.StopDay
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.StopReward
import com.runquest.app.domain.StopRewardRoller
import com.runquest.app.ui.inventory.InventoryPane
import com.runquest.app.ui.inventory.PetSynthesisScreen
import com.runquest.app.ui.run.RunViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import java.time.Instant
import kotlin.random.Random
import com.runquest.app.ui.account.ConsentScreen
import com.runquest.app.data.account.AccountUser
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.ConsentPolicy
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.Drop
import com.runquest.app.domain.ItemAffix
import com.runquest.app.domain.ItemCatalog
import com.runquest.app.domain.LootRoller
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.Sex
import com.runquest.app.domain.Split
import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import com.runquest.app.domain.sync.DataSummary
import com.runquest.app.domain.sync.SyncAction
import com.runquest.app.ui.account.AccountSetupScreen
import com.runquest.app.ui.account.LoginScreen
import com.runquest.app.ui.account.PrivacyChoice
import com.runquest.app.ui.account.SessionState
import com.runquest.app.ui.character.CharacterCreationScreen
import com.runquest.app.ui.character.CharacterScreen
import com.runquest.app.ui.character.HeroSelectScreen
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.ui.history.HistoryScreen
import com.runquest.app.ui.history.RunDetailScreen
import com.runquest.app.ui.inventory.InventoryScreen
import com.runquest.app.ui.inventory.SynthesisScreen
import com.runquest.app.ui.quest.RaidScreen
import com.runquest.app.ui.quest.DungeonScreen
import com.runquest.app.ui.quest.WorldBossSource
import com.runquest.app.ui.quest.RaidViewModel
import com.runquest.app.domain.WorldBossEntry
import com.runquest.app.domain.Raid
import com.runquest.app.ui.quest.QuestScreen
import com.runquest.app.ui.run.RunScreen
import com.runquest.app.ui.settings.PrivacyPolicyScreen
import com.runquest.app.ui.settings.SettingsScreen
import com.runquest.app.ui.theme.RunQuestTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

/**
 * 주요 화면 스크린샷. `./gradlew recordRoborazziDebug` 로 docs/screenshots/ 에 PNG 를 만든다.
 * 일반 테스트 실행(`testDebugUnitTest`)에서는 이미지를 쓰지 않고 화면이 오류 없이 그려지는지만 확인한다.
 * 지도(osmdroid)는 테스트 환경에서 타일을 받지 않으므로 경로 선만 회색 배경 위에 그려진다.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    /** 화면(액티비티·ViewModel)이 모두 닫힌 뒤 앱 컨테이너를 닫는다 (compose 규칙보다 바깥) */
    @get:Rule(order = 0)
    val closeContainer = CloseAppContainerRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<RunQuestApplication>()
    private val c get() = app.container

    private fun file(name: String) = "$DIR/$name.png"

    private fun setScreen(dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            RunQuestTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        setScreen(dark, content)
        compose.onRoot().captureRoboImage(file(name))
    }

    private val originalZone: TimeZone = TimeZone.getDefault()

    @Before
    fun seed(): Unit = runBlocking {
        // 언제 찍어도 '지금'이 현지 오후 2시가 되는 시간대로 맞춰, 오늘 아침·점심 러닝이 항상 오늘이 되게 한다
        TimeZone.setDefault(TimeZone.getTimeZone(zoneWhereNowIs(14)))
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        // 주변 거점은 앱에 든 데이터 대신 고정 목록, 러닝 중 거점 보상도 고정 (골드 32 → 골드 28 + 희귀 알 → 골드 25)
        c.placesSource = PlacesSource { _, _ -> SAMPLE_STOPS }
        c.stopRewardRoller = scriptedStopRoller()
        // 시작 동의(신체 정보 포함)를 마친 상태. 날짜가 화면에 보이므로 고정
        c.appSettings.update { it.copy(consent = ConsentRecord(ConsentPolicy.VERSION, CONSENT_AT, bodyInfo = true)) }
        // 첫 캐릭터: 궁수 (신체 정보는 계정 공통)
        c.characterRepository.createHero(
            "바람의러너", CharacterClass.ARCHER, Appearance(skin = 1, face = 2, hairStyle = 0, hairColor = 1, outfit = 0),
            BodyProfile(172.0, 64.0, 2001, Sex.MALE),
        )
        val zone = ZoneId.systemDefault()
        sampleRuns(LocalDate.now(zone)).forEachIndexed { i, (startAt, km, paceSec) ->
            val active = (km * paceSec * 1000).toLong()
            val start = startAt.atZone(zone).toInstant().toEpochMilli()
            c.runRepository.saveRun(
                CompletedRun(
                    startedAt = start,
                    endedAt = start + active,
                    distanceMeters = km * 1000,
                    activeMillis = active,
                    segments = listOf(loop(km, i)),
                    rejectedPoints = 3 + i,
                    flaggedDistanceMeters = if (i == 2) 180.0 else 0.0,
                    drops = sampleDrops(i),
                    splits = splits(km, paceSec, i),
                    steps = (active / 60_000.0 * 168).toInt(),
                ),
            )
        }
        // 장비 장착·강화
        val items = c.database.itemDao().getAll()
        items.groupBy { it.toItem().slot }.values.mapNotNull { list -> list.maxByOrNull { Rarity.valueOf(it.rarity).ordinal } }
            .take(4).forEach { c.itemRepository.equip(it.id) }
        items.firstOrNull { it.rarity == "EPIC" }?.let { c.database.itemDao().update(it.copy(enhanceLevel = 3)) }
        // 정리할 거리: 장착하지 않은 일반·고급 아이템 몇 개 (러닝과 연결하지 않음)
        val heroId = c.characterRepository.activeHero()!!.id
        val now = System.currentTimeMillis()
        c.database.itemDao().insertAll(
            listOf(
                Triple("boots", "COMMON", "ENDURANCE"), Triple("broadsword", "COMMON", null), Triple("earrings", "UNCOMMON", "AGILITY+WILLPOWER"),
                Triple("winter_gloves", "COMMON", "WILLPOWER"), Triple("bow_arrow", "UNCOMMON", null),
            ).mapIndexed { i, (t, r, affix) ->
                val b = ItemCatalog.get(t)!!.baseStats
                ItemEntity(
                    templateId = t, rarity = r, level = 6 + i, strength = b.strength, endurance = b.endurance, agility = b.agility,
                    willpower = b.willpower, intelligence = b.intelligence, acquiredAt = now - (i + 1) * 3_600_000L, heroId = heroId, affix = affix,
                )
            },
        )
        // 장착하지 않은 희귀 장갑(수식어 있음)은 잠가 두고, 추가 옵션(민첩 +7)을 붙여 둔다. 부여석 3개
        items.firstOrNull { it.templateId == "gloves" }?.let {
            c.database.itemDao().update(it.copy(locked = true).withOption(com.runquest.app.domain.ItemOption(com.runquest.app.domain.StatType.AGILITY, 7)))
        }
        c.database.heroDao().update(c.database.heroDao().get(heroId)!!.let { h -> h.copy(stones = 3) })
        // 펫 6마리(희귀 바람여우 +2 가 동행 중)와 알 2개: 영웅 알은 오늘 러닝(5.1 km)으로 부화하고, 전설 알은 아직 남는다
        c.database.petDao().insertAll(samplePets(heroId, now))
        c.database.petDao().insertEggs(
            listOf(
                EggEntity(heroId = heroId, rarity = Rarity.EPIC.name, progressMeters = 3_500.0, acquiredAt = now - 3 * DAY),
                EggEntity(heroId = heroId, rarity = Rarity.LEGENDARY.name, progressMeters = 2_400.0, acquiredAt = now - DAY),
            ),
        )
        // 오늘 점심 러닝에서 이미 보상을 받은 거점 1곳 (지도에서 흐리게)
        c.database.stopVisitDao().insertAll(listOf(StopVisitEntity(VISITED_STOP, StopDay.key(Instant.ofEpochMilli(now), zone), now - 2 * HOUR)))
        Unit
    }

    /** 주변 거점을 불러오고(고정 목록) 러닝 추적에도 넣는다. 앱에서는 AppContainer 가 같은 일을 한다. */
    private fun loadStops() = runBlocking {
        c.stopRepository.update(LatLng(37.5283, 126.9326))
        withTimeout(10_000) { c.stopRepository.state.first { it.stops.isNotEmpty() && VISITED_STOP in it.visitedToday } }
        c.trackingManager.updateStops(SAMPLE_STOPS, setOf(VISITED_STOP))
    }

    @After
    fun restoreZone() = TimeZone.setDefault(originalZone)

    @Test
    fun login() = shot("01_login") { LoginScreen(busy = false, error = null, onSignIn = {}) }

    @Test
    fun accountSetup() = shot("02_account_setup") {
        AccountSetupScreen(
            state = SessionState.Setup(
                user = AccountUser("uid", "runner@example.com", "러너"),
                loading = false,
                local = DataSummary(totalXp = 2400, level = 9, runCount = 5, totalDistanceMeters = 25_300.0, itemCount = 7),
                cloud = DataSummary(totalXp = 900, level = 5, runCount = 2, totalDistanceMeters = 8_100.0, itemCount = 3),
                action = SyncAction.ASK_USER,
                suggestedNickname = "바람의러너",
                privacy = PrivacyChoice(uploadRoutes = true, uploadBodyInfo = false, joinLeaderboard = true),
            ),
            onComplete = { _, _, _ -> },
            onRetry = {},
            onCancel = {},
        )
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun runIdle() {
        c.appSettings.update { it.copy(lastGoal = RunGoal.Distance(5_000.0)) }
        loadStops()
        c.trackingManager.onLocation(LocationSample(37.5283, 126.9326, SystemClock.elapsedRealtime(), 4f))
        shotWhenShown("03_run_idle", "주변 거점 10곳") { RunScreen() }
    }

    /**
     * 러닝 중 화면용: 한강 공원을 도는 약 5.1km 를 5'03" 페이스로, 1초에 1점씩 달린다 (목표 10km 면 51%).
     * 349 m 에서 거점 「물빛 광장 분수」, 4.15 km 에서 「바람의 조형물」을 지난다.
     */
    private inner class RunSim(goal: RunGoal? = RunGoal.Distance(10_000.0), seconds: Int = 1_560, private val mps: Double = 3.3) {
        val path = loop(seconds * mps / 1000.0, 7, points = seconds)
        private val tm = c.trackingManager
        private val base: Long

        /** 다음에 넣을 점 */
        private var next = 0

        /** 시계가 가리키는 점 (점 i 의 시각 = 시작 + i 초) */
        private var clockAt = 0

        init {
            c.lootRoller = scriptedRoller()
            tm.start(level = 13, goal = goal)
            loadStops()
            base = SystemClock.elapsedRealtime()
            tm.onSteps(50_000)
        }

        /** [end] 번째 점 앞까지 달리고, 시계를 마지막으로 넣은 점의 시각에 맞춘다 */
        fun runTo(end: Int = path.size) {
            for (i in next until end) {
                val p = path[i]
                tm.onLocation(LocationSample(p.latitude, p.longitude, base + i * 1000L, 4f, mps.toFloat()))
                if (i % 10 == 0) tm.onSteps(50_000L + i * 172 / 60)
            }
            next = end
            ShadowSystemClock.advanceBy(Duration.ofSeconds(end - 1L - clockAt))
            clockAt = end - 1
            tm.tick()
        }
    }

    private fun simulateRun(goal: RunGoal? = RunGoal.Distance(10_000.0)) = RunSim(goal).also { it.runTo() }

    @Test
    fun runActive() {
        simulateRun()
        shot("04_run_active") { RunScreen() }
    }

    @Test
    fun runActiveDark() {
        simulateRun()
        shot("04_run_active_dark", dark = true) { RunScreen() }
    }

    /** 러닝 중 거점(바람의 조형물)에 닿은 순간: 위쪽 거점 배너와 지도 위 거점들 */
    @Test
    fun runStop() {
        val run = RunSim()
        // 거점 반경(40 m)에 닿기 조금 전까지 달린 뒤 화면을 띄운다 (배너는 화면이 뜬 뒤 방문이 늘 때 나온다)
        run.runTo(STOP_B_INDEX - 20)
        setScreen { RunScreen() }
        compose.mainClock.autoAdvance = false
        run.runTo(STOP_B_INDEX + 8)
        compose.waitUntil(10_000) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodesWithText("거점 · 바람의 조형물").fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(800) // 나타나는 연출이 끝나도록 (배너는 4초 동안 보인다)
        compose.onRoot().captureRoboImage(file("26_run_stop"))
    }

    @Test
    @Config(qualifiers = "w411dp-h1400dp-xxhdpi")
    fun rewardDialog() {
        // 목표 5km 달성 + 앞선 기록보다 빠른 1km·5km → 새 기록. 거점 2곳(희귀 알 1개), 영웅 알 부화(불씨참새로 고정)
        simulateRun(goal = RunGoal.Distance(5_000.0))
        val vm = RunViewModel(
            c.trackingController, c.locationClient, RunRepository(c.database, random = FixedRandom(3)), c.characterRepository,
            c.appSettings, c.appScope, stopRepository = c.stopRepository, petRepository = c.petRepository,
        )
        setScreen { RunScreen(viewModel = vm) }
        compose.onNodeWithText("종료").performClick()
        compose.onNode(hasText("종료") and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("총 획득", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        captureScreenRoboImage(file("05_reward"))
    }

    /** DB 에서 읽어 오는 화면은 내용이 나타날 때까지 기다린 뒤 찍는다. */
    private fun shotWhenShown(name: String, waitForText: String, dark: Boolean = false, content: @Composable () -> Unit) {
        setScreen(dark, content)
        // 기기 없이 도는 CI·전체 테스트 중에는 DB 읽기가 늦을 수 있어 넉넉히 기다린다
        try {
            compose.waitUntil(30_000) { compose.onAllNodesWithText(waitForText, substring = true).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            // 원인을 찾을 수 있게 그때의 화면과 모든 스레드가 무엇을 하고 있었는지 남긴다
            val dump = Thread.getAllStackTraces().entries.joinToString("\n\n") { (t, st) ->
                "\"${t.name}\" ${t.state}\n" + st.joinToString("\n") { "    at $it" }
            }
            val tree = runCatching { compose.onRoot(useUnmergedTree = true).printToString() }.getOrElse { it.toString() }
            // CI 에서도 보이도록 테스트 보고서(실패 메시지)에 남긴다
            throw AssertionError("'$waitForText' 가 화면에 나타나지 않음\n\n[화면]\n$tree\n\n[스레드]\n$dump", e)
        }
        compose.onRoot().captureRoboImage(file(name))
    }

    @Test
    @Config(qualifiers = "w411dp-h1640dp-xxhdpi")
    fun character() = shotWhenShown("06_character", "스테이터스") { CharacterScreen() }

    @Test
    @Config(qualifiers = "w411dp-h1640dp-xxhdpi")
    fun characterDark() = shotWhenShown("06_character_dark", "스테이터스", dark = true) { CharacterScreen() }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun characterCreation() = shot("15_character_creation") {
        CharacterCreationScreen(first = true, onDone = {})
    }

    /** 두 번째 캐릭터(마법사, 1레벨부터)를 만든 뒤 원래 궁수로 돌아온다 */
    private fun addSecondHero() = runBlocking {
        val archer = c.characterRepository.activeHero()!!.id
        c.characterRepository.createHero("별빛", CharacterClass.MAGE, Appearance(skin = 0, face = 1, hairStyle = 3, hairColor = 5, outfit = 1))
        c.characterRepository.switchHero(archer)
    }

    /** 캐릭터 목록: 직업 6칸 (궁수·마법사는 상태, 나머지는 "캐릭터를 만들어주세요!") */
    @Test
    @Config(qualifiers = "w411dp-h900dp-xxhdpi")
    fun heroSelect() {
        addSecondHero()
        shotWhenShown("16_hero_select", "별빛") { HeroSelectScreen(onBack = {}, onCreate = {}) }
    }

    /** 캐릭터 초기화 확인 창 (마법사 '별빛') */
    @Test
    fun heroReset() {
        addSecondHero()
        setScreen { HeroSelectScreen(onBack = {}, onCreate = {}) }
        compose.waitUntil(30_000) { compose.onAllNodesWithText("별빛").fetchSemanticsNodes().isNotEmpty() }
        // 직업 순서(기사·전사·궁수·마법사…)에서 두 번째 초기화 버튼이 마법사
        compose.onAllNodesWithText("초기화")[1].performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("캐릭터 초기화") and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty() }
        captureScreenRoboImage(file("30_hero_reset"))
    }

    @Test
    fun quests() = shot("07_quests") { QuestScreen() }

    @Test
    fun questsDark() = shot("07_quests_dark", dark = true) { QuestScreen() }

    @Test
    fun ranking() {
        // 로그인한 상태처럼: 가짜 랭킹 (전체 직업 주간 거리, 내 순위 4위)
        val names = listOf("새벽질주", "한강러너", "불꽃다리", "바람의러너", "달빛조깅", "초코러너", "산들바람", "거북이")
        val classes = listOf("ROGUE", "ARCHER", "WARRIOR", "ARCHER", "PRIEST", "MAGE", "KNIGHT", "PRIEST")
        val entries = names.mapIndexed { i, n ->
            RankingEntry(if (n == "바람의러너") "me" else "u$i", n, listOf(21, 18, 16, 13, 12, 9, 11, 6)[i], 42_300.0 - i * 4_870, classes[i], i.toLong())
        }
        val source = object : RankingSource {
            override suspend fun top(boardKey: String) = entries
            override suspend fun friends(boardKey: String) = entries.filter { it.uid == "me" || it.nickname == "한강러너" }
            override suspend fun me(boardKey: String) = entries[3] to 4
        }
        val vm = LeaderboardViewModel(auth = null, source = source)
        shotWhenShown("08_ranking", "새벽질주") { LeaderboardScreen(viewModel = vm) }
    }

    @Test
    fun tabBar() = shotWhenShown("22_tab_bar", "인벤토리") { RunQuestNavHost() }

    @Test
    @Config(qualifiers = "w411dp-h1400dp-xxhdpi")
    fun history() = shotWhenShown("09_history", "최고 기록") { HistoryScreen(onOpenRun = {}) }

    @Test
    @Config(qualifiers = "w411dp-h1400dp-xxhdpi")
    fun historyDark() = shotWhenShown("09_history_dark", "최고 기록", dark = true) { HistoryScreen(onOpenRun = {}) }

    private fun latestRunId() = runBlocking { c.database.runDao().getAll().first().id }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun runDetail() {
        val id = latestRunId()
        shotWhenShown("10_run_detail", "직전 대비") { RunDetailScreen(runId = id, onBack = {}) }
    }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun runDetailDark() {
        val id = latestRunId()
        shotWhenShown("10_run_detail_dark", "직전 대비", dark = true) { RunDetailScreen(runId = id, onBack = {}) }
    }

    @Test
    fun inventory() = shotWhenShown("11_inventory", "보유 아이템") { InventoryScreen() }

    @Test
    fun inventoryDark() = shotWhenShown("11_inventory_dark", "보유 아이템", dark = true) { InventoryScreen() }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun itemSheet() {
        setScreen { InventoryScreen() }
        // 장착하지 않은 잠긴 장갑(수식어 있음): 장착 시 전투력 변화와 추가 효과가 보인다
        val gloves = runBlocking { c.database.itemDao().getAll().first { it.templateId == "gloves" }.toItem() }
        // 인벤토리 목록이 DB 에서 읽혀 화면에 뜰 때까지 기다린 뒤 누른다
        compose.waitUntil(10_000) { compose.onAllNodesWithText(gloves.name).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(gloves.name).onFirst().performClick()
        compose.waitForIdle()
        captureScreenRoboImage(file("12_item_sheet"))
    }

    @Test
    @Config(qualifiers = "w411dp-h1500dp-xxhdpi")
    fun synthesis() {
        // 일반 Lv.1 구간 장비를 9개 넘게 모아 둔 상태
        runBlocking {
            val heroId = c.characterRepository.activeHero()!!.id
            c.database.itemDao().insertAll(
                listOf("boots", "gloves", "earrings", "broadsword", "primitive_necklace", "leather_armor").mapIndexed { i, t ->
                    ItemEntity(templateId = t, rarity = "COMMON", level = 3 + i % 5, strength = 1, endurance = 1, agility = 1, willpower = 1, acquiredAt = i.toLong(), heroId = heroId)
                },
            )
        }
        setScreen { SynthesisScreen(onBack = {}) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("자동 넣기").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("자동 넣기").performClick()
        compose.onNodeWithText("방어구").performClick()
        compose.onNodeWithText("경갑").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(file("19_synthesis"))
    }

    @Test
    @Config(qualifiers = "w411dp-h2200dp-xxhdpi")
    fun raid() {
        // 로그인한 상태처럼: 가짜 랭킹(이번 주 4위, 지난주 2위 → 보상 받기)
        val zone = java.time.ZoneId.systemDefault()
        val now = java.time.Instant.now()
        val myDamage = runBlocking {
            val hero = c.characterRepository.activeHero()!!
            val equipped = c.database.itemDao().getEquippedByHero(hero.id).map { it.toItem() }
            val power = Loadout.combatPower(hero.cls, hero.level, equipped, c.database.petDao().getCompanion(hero.id)?.toPet())
            Raid.weekDamage(c.database.runDao().getAll().map { it.toRaidInput() }, power, now, zone)
        }
        val names = listOf("새벽질주", "한강러너", "불꽃다리", "바람의러너", "달빛조깅", "초코러너", "산들바람", "거북이", "토끼발", "주말전사")
        val damages = listOf(myDamage * 3 + 1_234, myDamage * 2 + 567, myDamage + 890, myDamage) + (1..6).map { myDamage * (7 - it) / 8 }
        val top = names.zip(damages).mapIndexed { i, (n, d) ->
            WorldBossEntry(if (n == "바람의러너") "me" else "u$i", n, listOf(21, 18, 16, 13, 12, 9, 11, 6, 7, 5)[i], d, listOf(6, 5, 4, 2, 3, 3, 2, 2, 1, 1)[i])
        }
        val week = Raid.weekKey(now, zone)
        val source = object : WorldBossSource {
            override suspend fun top(weekKey: String) = top
            override suspend fun me(weekKey: String) =
                if (weekKey == week) top[3] to 4 else WorldBossEntry("me", "바람의러너", 12, 18_420, 4) to 2
            override suspend fun totals(weekKey: String) = if (weekKey == week) 23 to top.sumOf { it.damage } + 31_870 else 19 to 210_000L
        }
        val vm = RaidViewModel(c.characterRepository, c.runRepository, c.itemRepository, c.raidRewardRepository, source)
        shotWhenShown("20_raid", "피해 순위") { RaidScreen(viewModel = vm) }
    }

    @Test
    @Config(qualifiers = "w411dp-h2600dp-xxhdpi")
    fun dungeon() = shotWhenShown("21_dungeon", "오늘의 던전") { DungeonScreen() }

    /** 입장 → 전투 시작 → 연출(관문 돌파 순간) → 결과 */
    @Test
    fun dungeonBattle() {
        setScreen { DungeonScreen() }
        compose.waitUntil(30_000) { compose.onAllNodesWithText("입장하기").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("입장하기").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("⚔️ 전투 시작").fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage(file("23_dungeon_ready"))

        compose.onNodeWithText("⚔️ 전투 시작").performClick()
        compose.mainClock.autoAdvance = false
        compose.waitUntil(10_000) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodesWithText("건너뛰기").fetchSemanticsNodes().isNotEmpty()
        }
        // 1관문 돌파 뒤 2관문 공격 중: 1관문 문이 열려 있고 피해 숫자가 떠오른다
        compose.mainClock.advanceTimeBy(BATTLE_FRAME_MS)
        compose.onRoot().captureRoboImage(file("24_dungeon_battle"))

        compose.mainClock.autoAdvance = true
        compose.waitUntil(30_000) { compose.onAllNodesWithText("받은 보상").fetchSemanticsNodes().isNotEmpty() }
        compose.onRoot().captureRoboImage(file("25_dungeon_result"))
    }

    @Test
    fun bulkSell() {
        setScreen { InventoryScreen() }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("일괄 판매").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("일괄 판매").performClick()
        compose.onNodeWithText("고급").performClick() // 일반 + 고급
        compose.waitForIdle()
        captureScreenRoboImage(file("18_bulk_sell"))
    }

    @Test
    @Config(qualifiers = "w411dp-h960dp-xxhdpi")
    fun inventoryPets() = shotWhenShown("27_inventory_pets", "부화까지") { InventoryScreen(pane = InventoryPane.PETS) }

    @Test
    @Config(qualifiers = "w411dp-h960dp-xxhdpi")
    fun inventoryPetsDark() = shotWhenShown("27_inventory_pets_dark", "부화까지", dark = true) { InventoryScreen(pane = InventoryPane.PETS) }

    /** 동행 중이 아닌 펫(고급 불씨참새)의 상세: 동행하면 바뀌는 전투력·능력치, 동행·강화 버튼 */
    @Test
    @Config(qualifiers = "w411dp-h1200dp-xxhdpi")
    fun petSheet() {
        setScreen { InventoryScreen(pane = InventoryPane.PETS) }
        compose.waitUntil(10_000) { compose.onAllNodesWithText(PetSpecies.EMBER_SPARROW.label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(PetSpecies.EMBER_SPARROW.label).performClick()
        compose.waitForIdle()
        captureScreenRoboImage(file("28_pet_sheet"))
    }

    /** 일반 펫 3마리를 자동으로 넣고, 결과로 구름토끼를 고른 상태 */
    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun petSynthesis() {
        setScreen { PetSynthesisScreen(onBack = {}) }
        // 재료 목록이 DB 에서 읽혀 뜬 뒤 자동 넣기를 누른다
        compose.waitUntil(10_000) { compose.onAllNodesWithText(PetSpecies.ROCK_BEAR.label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("자동 넣기").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("합성하기 (3/3)").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("구름토끼 · 균형").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(file("29_pet_synthesis"))
    }

    @Test
    @Config(qualifiers = "w411dp-h1300dp-xxhdpi")
    fun settings() = shot("13_settings") { SettingsScreen(onOpenAccount = {}) }

    @Test
    @Config(qualifiers = "w411dp-h1300dp-xxhdpi")
    fun settingsDark() = shot("13_settings_dark", dark = true) { SettingsScreen(onOpenAccount = {}) }

    @Test
    fun privacyPolicy() = shot("14_privacy_policy") { PrivacyPolicyScreen(onBack = {}) }

    @Test
    @Config(qualifiers = "w411dp-h1000dp-xxhdpi")
    fun consent() {
        setScreen { ConsentScreen(onAgree = {}, onOpenPrivacyPolicy = {}) }
        compose.onNodeWithText("[필수] 위치정보 수집·이용").performClick()
        compose.onNodeWithText("[필수] 만 14세 이상입니다").performClick()
        compose.onAllNodesWithText("보기")[1].performClick() // 위치정보 요약 펼치기
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(file("17_consent"))
    }

    companion object {
        /** 모듈(app) 폴더 기준 → 저장소의 docs/screenshots */
        const val DIR = "../docs/screenshots"
        const val BATTLE_FRAME_MS = 3_100L

        /** 동의 시각 (2026-11-30) */
        const val CONSENT_AT = 1_796_007_600_000L

        const val HOUR = 3_600_000L
        const val DAY = 24 * HOUR

        /** 러닝 경로에서 거점 「바람의 조형물」이 있는 점 (약 4.15 km 지점) */
        const val STOP_B_INDEX = 1_249

        /** 오늘 이미 보상을 받은 거점 */
        const val VISITED_STOP = "node/9008"

        /**
         * 주변 거점 (가짜 출처). 앞의 6곳은 러닝 중 화면의 경로(한강 공원 고리) 근처, 뒤의 4곳은 대기 화면의 현재 위치 근처.
         * 분수·조형물은 경로 위(349 m, 4.15 km 지점)에 있어 러닝 중에 보상을 받고, 나머지는 경로에서 130 m 넘게 떨어져 있다.
         */
        val SAMPLE_STOPS = listOf(
            StopPoint("node/9001", "물빛 광장 분수", StopKind.FOUNTAIN, 37.5357007, 126.9503254),
            StopPoint("node/9002", "바람의 조형물", StopKind.ARTWORK, 37.5289980, 126.9441372),
            StopPoint("way/9003", "강나루 공원", StopKind.PARK, 37.5344, 126.95495, radiusMeters = 90.0),
            StopPoint("node/9004", "강변 작은도서관", StopKind.LIBRARY, 37.5321, 126.9495),
            StopPoint("node/9005", "시민 기념비", StopKind.MONUMENT, 37.5366, 126.9540),
            StopPoint("way/9010", "버드나무 공원", StopKind.PARK, 37.5264, 126.9467, radiusMeters = 70.0),
            StopPoint("way/9006", "강변 잔디공원", StopKind.PARK, 37.5268, 126.9301, radiusMeters = 120.0),
            StopPoint("node/9007", "노을 전망대", StopKind.VIEWPOINT, 37.5306, 126.9360),
            StopPoint(VISITED_STOP, "작은 강 박물관", StopKind.MUSEUM, 37.5262, 126.9372),
            StopPoint("node/9009", "물결 조각", StopKind.ARTWORK, 37.5299, 126.9290),
        )

        /** 러닝 중 거점 보상: 골드 32 → 골드 28 + 희귀 알 → 골드 25 (이후 반복) */
        fun scriptedStopRoller(): StopRewardRoller {
            val script = listOf(StopReward(32), StopReward(28, Rarity.RARE), StopReward(25))
            var i = 0
            return StopRewardRoller { script[minOf(i++, script.lastIndex)] }
        }

        /** 펫 6마리: 동행 중인 희귀 바람여우 +2, 고급 2마리, 합성 재료가 되는 일반 3마리 */
        fun samplePets(heroId: Long, now: Long): List<PetEntity> = listOf(
            PetEntity(heroId = heroId, species = PetSpecies.WIND_FOX.name, rarity = Rarity.RARE.name, level = 12, enhanceLevel = 2, companion = true, acquiredAt = now - 2 * DAY),
            PetEntity(heroId = heroId, species = PetSpecies.EMBER_SPARROW.name, rarity = Rarity.UNCOMMON.name, level = 12, acquiredAt = now - 3 * DAY),
            PetEntity(heroId = heroId, species = PetSpecies.STAR_OWL.name, rarity = Rarity.UNCOMMON.name, level = 11, enhanceLevel = 1, acquiredAt = now - 4 * DAY),
            PetEntity(heroId = heroId, species = PetSpecies.ROCK_BEAR.name, rarity = Rarity.COMMON.name, level = 9, acquiredAt = now - 7 * DAY),
            PetEntity(heroId = heroId, species = PetSpecies.MOSS_TURTLE.name, rarity = Rarity.COMMON.name, level = 10, acquiredAt = now - 6 * DAY),
            PetEntity(heroId = heroId, species = PetSpecies.CLOUD_RABBIT.name, rarity = Rarity.COMMON.name, level = 11, acquiredAt = now - 5 * DAY),
        )

        /**
         * (시작 시각, km, 페이스 초/km). 지난주 수·금·토 저녁 + 오늘 아침·점심이라,
         * 어느 요일·시각에 다시 찍어도 주간 그래프·퀘스트·연속 일수가 같은 모양이다 (지금 = 현지 오후 2시).
         */
        fun sampleRuns(today: LocalDate): List<Triple<LocalDateTime, Double, Double>> {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return listOf(
                Triple(monday.minusDays(5).atTime(19, 0), 3.2, 372.0),
                Triple(monday.minusDays(3).atTime(19, 0), 5.1, 355.0),
                Triple(monday.minusDays(2).atTime(19, 0), 4.0, 398.0),
                Triple(today.atTime(7, 0), 6.4, 342.0),
                Triple(today.atTime(12, 0), 7.3, 336.0),
            )
        }

        /** 지금이 현지 [hour]시인 고정 시차 시간대 (UTC−12 ~ +14 안에서) */
        fun zoneWhereNowIs(hour: Int): ZoneOffset {
            var offset = hour - ZonedDateTime.now(ZoneOffset.UTC).hour
            if (offset > 14) offset -= 24
            if (offset < -12) offset += 24
            return ZoneOffset.ofHours(offset)
        }

        /** 한강 공원 근처를 도는 그럴듯한 경로 */
        fun loop(km: Double, seed: Int, points: Int = 240): List<LatLng> {
            val center = LatLng(37.5283 + seed * 0.0007, 126.9326 + seed * 0.0011)
            val radiusDeg = km / (2 * Math.PI) / 111.0
            return List(points) { i ->
                val t = 2 * Math.PI * i / (points - 1)
                LatLng(center.latitude + radiusDeg * 0.6 * sin(t), center.longitude + radiusDeg * 1.3 * cos(t) / 0.79)
            }
        }

        fun splits(km: Double, paceSec: Double, seed: Int): List<Split> {
            val full = km.toInt()
            val wobble = listOf(8, -4, 3, -9, 5, -2, -7, 6)
            val list = (0 until full).map { i -> Split(i, 1000.0, ((paceSec + wobble[(i + seed) % wobble.size]) * 1000).toLong()) }
            val rest = (km - full) * 1000
            return if (rest >= 1) list + Split(full, rest, (rest / 1000 * (paceSec - 6) * 1000).toLong()) else list
        }

        fun sampleDrops(seed: Int): List<Drop> {
            val templates = listOf("plain_dagger", "running_shoe", "gem_pendant", "breastplate", "gloves", "crystal_earrings", "battle_axe")
            val rarities = listOf(Rarity.EPIC, Rarity.RARE, Rarity.UNCOMMON, Rarity.COMMON, Rarity.RARE, Rarity.LEGENDARY, Rarity.UNCOMMON)
            val t = templates[seed % templates.size]
            val r = rarities[seed % rarities.size]
            val template = ItemCatalog.get(t)!!
            val stats = template.baseStats.let { b -> CharacterStats(b.strength * 2, b.endurance * 2, b.agility * 2, b.willpower * 2) }
            // 예전 러닝일수록 낮은 레벨에서 얻은 아이템 (지금 캐릭터는 Lv.13)
            val level = listOf(2, 5, 8, 11, 13)[seed % 5]
            // 방어구·장신구에는 수식어
            val affix = mapOf(
                "running_shoe" to "AGILITY+ENDURANCE",
                "gem_pendant" to "INTELLIGENCE",
                "breastplate" to "STRENGTH",
                "gloves" to "STRENGTH+INTELLIGENCE",
                "crystal_earrings" to "AGILITY+WILLPOWER",
            )[t].let(ItemAffix::fromId)
            return listOf(Drop.Gold(20 + seed * 7), Drop.NewItem(t, r, level, stats, affix), Drop.Gold(15 + seed))
        }

        /** 러닝 중 화면용: 골드·영웅 단검·골드·꽝·희귀 신발 … 순서로 고정 */
        fun scriptedRoller(): LootRoller {
            val script = listOf<Drop?>(
                Drop.Gold(23),
                Drop.NewItem("plain_dagger", Rarity.EPIC, 13, CharacterStats(3, 0, 12, 0)),
                Drop.Gold(18),
                null,
                Drop.NewItem("running_shoe", Rarity.RARE, 13, CharacterStats(0, 2, 8, 0), ItemAffix.fromId("AGILITY")),
                Drop.Gold(27),
                Drop.Gold(21),
                Drop.NewItem("gem_pendant", Rarity.LEGENDARY, 13, CharacterStats(0, 5, 0, 20), ItemAffix.fromId("INTELLIGENCE+WILLPOWER")),
            )
            var i = 0
            return LootRoller { script.getOrNull(i++ % script.size) }
        }
    }
}

/** 늘 같은 수를 내는 난수: 부화하는 펫의 종을 고정한다 (스크린샷을 다시 찍어도 같게) */
private class FixedRandom(private val value: Int) : Random() {
    override fun nextBits(bitCount: Int) = 0
    override fun nextInt(until: Int) = value % until
}
