package com.runquest.app.data.places

import com.runquest.app.data.db.StopVisitDao
import com.runquest.app.domain.GeoUtils
import com.runquest.app.domain.StopConfig
import com.runquest.app.domain.StopDay
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/** 주변 거점과 오늘 보상을 받은 거점 */
data class NearbyStops(
    val stops: List<StopPoint> = emptyList(),
    /** 오늘 이미 보상을 받은 거점 ID (자정에 초기화) */
    val visitedToday: Set<String> = emptySet(),
    val status: Status = Status.IDLE,
    /** 마지막 불러오기가 실패한 이유 (화면에 보여 줌). 성공하면 null */
    val error: String? = null,
) {
    enum class Status {
        /** 설정에서 "주변 거점 찾기"를 껐다 */
        OFF,

        /** 아직 위치를 받지 못했다 */
        IDLE,
        LOADING,
        READY,

        /** 불러오지 못했고 저장된 목록도 없다 */
        ERROR,

        /** 앱에 든 거점 데이터의 범위(한국) 밖이다 */
        OUTSIDE,
    }

    /** 주변 거점 중 오늘 이미 받은 곳의 수 */
    val visitedCount: Int get() = stops.count { it.id in visitedToday }
}

/**
 * 주변 거점 목록을 관리한다. 거점은 [source] 에서 찾는다(앱에서는 앱에 든 한국 거점 데이터, [BundledStopsSource]).
 * - 위치가 들어오면([onLocation]) 저장된 목록을 쓰고, 처음이거나 불러온 중심에서 1 km 넘게 벗어났거나 7일이 지났거나
 *   앱을 업데이트한 뒤([notBefore], 새 거점 데이터)면 다시 찾는다.
 * - 찾지 못하면 저장된 목록을 계속 쓰고, [RETRY_INTERVAL_MILLIS] 뒤에 다시 시도한다.
 *   연달아 실패하면 기다리는 시간을 두 배씩 늘린다(최대 [MAX_RETRY_INTERVAL_MILLIS]).
 * - 데이터 범위(한국) 밖이면 목록을 비우고 [NearbyStops.Status.OUTSIDE] 로 둔다(1 km 넘게 움직이면 다시 확인).
 * - 설정에서 끄면([setEnabled]) 불러오지 않고 저장된 목록을 지운다.
 * 오늘 받은 거점은 러닝을 저장할 때 기록한 거점 방문 기록(stop_visits)에서 읽는다.
 */
class StopRepository(
    private val source: PlacesSource,
    private val cache: StopCache,
    visitDao: StopVisitDao,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
    /** 이 시각보다 먼저 저장된 목록은 다시 찾는다 (앱에서는 앱을 설치·업데이트한 시각: 거점 데이터가 바뀌었을 수 있다) */
    private val notBefore: () -> Long = { 0L },
) {
    private val enabled = MutableStateFlow(true)
    private val loaded = MutableStateFlow<StopCache.Entry?>(null)
    /** 불러오기 상태와 실패 이유 (함께 바뀌도록 한 값으로 둔다) */
    private val load = MutableStateFlow(Load(NearbyStops.Status.IDLE))
    private val today = MutableStateFlow(dayKey())
    private val mutex = Mutex()
    private var cacheRead = false
    private var lastAttemptAt: Long? = null
    private var failures = 0
    private var lastPosition: LatLng? = null

    val state: StateFlow<NearbyStops> = combine(enabled, loaded, load, visitDao.observeAll(), today) { on, entry, (st, err), visits, day ->
        if (!on) {
            NearbyStops(status = NearbyStops.Status.OFF)
        } else {
            NearbyStops(
                stops = entry?.stops.orEmpty(),
                visitedToday = visits.filter { it.dayKey == day }.mapTo(HashSet()) { it.stopId },
                status = st,
                error = err,
            )
        }
    }.stateIn(scope, SharingStarted.Eagerly, NearbyStops())

    /** 설정 "주변 거점 찾기". 끄면 저장된 목록을 지운다. */
    fun setEnabled(on: Boolean) {
        if (enabled.value == on) return
        enabled.value = on
        if (!on) scope.launch { clear() }
    }

    /** 저장된 거점 목록을 지운다 (설정을 끄거나 로그아웃할 때) */
    suspend fun clear() = mutex.withLock {
        loaded.value = null
        cacheRead = true
        lastAttemptAt = null
        failures = 0
        load.value = Load(NearbyStops.Status.IDLE)
        cache.clear()
    }

    /**
     * "다시 시도": 기다리는 시간을 무시하고 마지막 위치에서 바로 다시 불러온다.
     * 저장된 목록이 있어도 실패한 뒤라면 새로 받는다. 위치를 아직 받지 못했으면 아무것도 하지 않는다.
     */
    fun retryNow() {
        val p = lastPosition ?: return
        scope.launch {
            mutex.withLock {
                lastAttemptAt = null
                failures = 0
            }
            update(p, force = true)
        }
    }

    /** 러닝 중·대기 화면에서 위치가 들어올 때마다 부른다. 불러오기는 백그라운드에서 한다. */
    fun onLocation(sample: LocationSample) {
        if (!enabled.value || sample.accuracyMeters > MAX_ACCURACY_METERS) return
        scope.launch { update(sample.latLng) }
    }

    /** [p] 기준으로 필요하면([force] 면 항상) 다시 불러온다. 이미 불러오는 중이면 아무것도 하지 않는다. */
    suspend fun update(p: LatLng, force: Boolean = false) {
        today.value = dayKey()
        lastPosition = p
        if (!enabled.value || !mutex.tryLock()) return
        try {
            if (!cacheRead) {
                cacheRead = true
                cache.read()?.let {
                    loaded.value = it
                    load.value = Load(NearbyStops.Status.READY)
                }
            }
            val entry = loaded.value
            val now = clock()
            if (entry != null && !force && !needsRefresh(entry, p, now)) return
            val last = lastAttemptAt
            if (last != null && now - last in 0 until retryDelay()) return
            lastAttemptAt = now
            load.value = load.value.copy(status = NearbyStops.Status.LOADING)
            val stops = try {
                source.fetch(p, StopConfig.FETCH_RADIUS_METERS)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: OutsideCoverageException) {
                // 한국 밖: 실패가 아니라 거점이 없는 곳. 멀리 있는 옛 목록은 지우고, 1 km 넘게 움직이면 다시 확인한다
                failures = 0
                lastAttemptAt = null
                loaded.value = StopCache.Entry(p, now, emptyList())
                load.value = Load(NearbyStops.Status.OUTSIDE, e.reason)
                return
            } catch (e: Exception) {
                failures++
                load.value = Load(
                    status = if (entry != null) NearbyStops.Status.READY else NearbyStops.Status.ERROR,
                    error = (e as? PlacesException)?.reason ?: "거점을 찾는 중 오류가 났어요",
                )
                return
            }
            failures = 0
            if (!enabled.value) return // 불러오는 사이에 껐다
            val fresh = StopCache.Entry(p, now, stops.take(StopConfig.MAX_STOPS))
            runCatching { cache.write(fresh) }
            loaded.value = fresh
            load.value = Load(NearbyStops.Status.READY)
        } finally {
            mutex.unlock()
        }
    }

    private fun needsRefresh(entry: StopCache.Entry, p: LatLng, now: Long): Boolean =
        now - entry.fetchedAt > StopConfig.CACHE_MAX_AGE_MILLIS ||
            now < entry.fetchedAt || // 기기 시각을 되돌렸다
            entry.fetchedAt < notBefore() || // 앱 업데이트로 거점 데이터가 바뀌었을 수 있다
            GeoUtils.distanceMeters(entry.center.latitude, entry.center.longitude, p.latitude, p.longitude) > StopConfig.REFETCH_DISTANCE_METERS

    /** 다음 시도까지 기다릴 시간: 실패가 없으면 [RETRY_INTERVAL_MILLIS], 실패할 때마다 두 배 */
    private fun retryDelay(): Long =
        (RETRY_INTERVAL_MILLIS shl (failures - 1).coerceIn(0, 10)).coerceAtMost(MAX_RETRY_INTERVAL_MILLIS)

    private fun dayKey(): String = StopDay.key(Instant.ofEpochMilli(clock()), zone())

    private data class Load(val status: NearbyStops.Status, val error: String? = null)

    companion object {
        /** 이보다 부정확한 위치로는 불러오지 않는다 */
        const val MAX_ACCURACY_METERS = 100f

        /** 불러오기 시도 사이 최소 간격 (실패했을 때 서버에 계속 요청하지 않게) */
        const val RETRY_INTERVAL_MILLIS = 2 * 60_000L

        /** 연달아 실패할 때 기다리는 최대 시간 */
        const val MAX_RETRY_INTERVAL_MILLIS = 30 * 60_000L
    }
}
