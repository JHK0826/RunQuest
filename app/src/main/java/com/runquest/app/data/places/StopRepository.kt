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
    }

    /** 주변 거점 중 오늘 이미 받은 곳의 수 */
    val visitedCount: Int get() = stops.count { it.id in visitedToday }
}

/**
 * 주변 거점 목록을 관리한다.
 * - 위치가 들어오면([onLocation]) 저장된 목록을 쓰고, 처음이거나 불러온 중심에서 1 km 넘게 벗어났거나 7일이 지났으면 다시 불러온다.
 * - 불러오지 못하면 저장된 목록을 계속 쓰고, [RETRY_INTERVAL_MILLIS] 뒤에 다시 시도한다.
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
) {
    private val enabled = MutableStateFlow(true)
    private val loaded = MutableStateFlow<StopCache.Entry?>(null)
    private val status = MutableStateFlow(NearbyStops.Status.IDLE)
    private val today = MutableStateFlow(dayKey())
    private val mutex = Mutex()
    private var cacheRead = false
    private var lastAttemptAt: Long? = null

    val state: StateFlow<NearbyStops> = combine(enabled, loaded, status, visitDao.observeAll(), today) { on, entry, st, visits, day ->
        if (!on) {
            NearbyStops(status = NearbyStops.Status.OFF)
        } else {
            NearbyStops(
                stops = entry?.stops.orEmpty(),
                visitedToday = visits.filter { it.dayKey == day }.mapTo(HashSet()) { it.stopId },
                status = st,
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
        cache.clear()
        cacheRead = true
        lastAttemptAt = null
        status.value = NearbyStops.Status.IDLE
    }

    /** 러닝 중·대기 화면에서 위치가 들어올 때마다 부른다. 불러오기는 백그라운드에서 한다. */
    fun onLocation(sample: LocationSample) {
        if (!enabled.value || sample.accuracyMeters > MAX_ACCURACY_METERS) return
        scope.launch { update(sample.latLng) }
    }

    /** [p] 기준으로 필요하면 다시 불러온다. 이미 불러오는 중이면 아무것도 하지 않는다. */
    suspend fun update(p: LatLng) {
        today.value = dayKey()
        if (!enabled.value || !mutex.tryLock()) return
        try {
            if (!cacheRead) {
                cacheRead = true
                cache.read()?.let {
                    loaded.value = it
                    status.value = NearbyStops.Status.READY
                }
            }
            val entry = loaded.value
            val now = clock()
            if (entry != null && !needsRefresh(entry, p, now)) return
            val last = lastAttemptAt
            if (last != null && now - last < RETRY_INTERVAL_MILLIS) return
            lastAttemptAt = now
            status.value = NearbyStops.Status.LOADING
            val stops = try {
                source.fetch(p, StopConfig.FETCH_RADIUS_METERS)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                status.value = if (entry != null) NearbyStops.Status.READY else NearbyStops.Status.ERROR
                return
            }
            if (!enabled.value) return // 불러오는 사이에 껐다
            val fresh = StopCache.Entry(p, now, stops.take(StopConfig.MAX_STOPS))
            runCatching { cache.write(fresh) }
            loaded.value = fresh
            status.value = NearbyStops.Status.READY
        } finally {
            mutex.unlock()
        }
    }

    private fun needsRefresh(entry: StopCache.Entry, p: LatLng, now: Long): Boolean =
        now - entry.fetchedAt > StopConfig.CACHE_MAX_AGE_MILLIS ||
            now < entry.fetchedAt || // 기기 시각을 되돌렸다
            GeoUtils.distanceMeters(entry.center.latitude, entry.center.longitude, p.latitude, p.longitude) > StopConfig.REFETCH_DISTANCE_METERS

    private fun dayKey(): String = StopDay.key(Instant.ofEpochMilli(clock()), zone())

    companion object {
        /** 이보다 부정확한 위치로는 불러오지 않는다 */
        const val MAX_ACCURACY_METERS = 100f

        /** 불러오기 시도 사이 최소 간격 (실패했을 때 서버에 계속 요청하지 않게) */
        const val RETRY_INTERVAL_MILLIS = 2 * 60_000L
    }
}
