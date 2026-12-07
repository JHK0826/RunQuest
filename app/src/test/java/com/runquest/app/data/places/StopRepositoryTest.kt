package com.runquest.app.data.places

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.TestData
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.StopVisitEntity
import com.runquest.app.domain.StopConfig
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId

/** 주변 거점: 다시 불러오는 조건, 저장된 목록, 실패 처리, 설정 끄기, 오늘 받은 거점 */
@RunWith(AndroidJUnit4::class)
class StopRepositoryTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val metersPerDegLat = 111_195.0
    private val home = LatLng(37.5, 127.0)
    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private lateinit var cacheFile: File
    private var now = 0L
    private var fail = false

    /** 실패할 때 던질 예외 (null 이면 일반 IOException) */
    private var reason: PlacesException? = null
    private val calls = mutableListOf<Pair<LatLng, Double>>()

    /** 앱 데이터 범위 밖인 척한다 */
    private var outside = false

    /** 부를 때마다 중심에 거점 1곳을 돌려주는 가짜 출처 */
    private val source = PlacesSource { center, radius ->
        calls += center to radius
        if (outside) throw OutsideCoverageException()
        if (fail) throw reason ?: IOException("오프라인")
        listOf(StopPoint("node/${calls.size}", "거점 ${calls.size}", StopKind.PARK, center.latitude, center.longitude))
    }

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        cacheFile = File(TestData.context.noBackupFilesDir, "stops-test.json").also { it.delete() }
        now = at(6, 9)
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
        cacheFile.delete()
    }

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun north(meters: Double) = LatLng(home.latitude + meters / metersPerDegLat, home.longitude)

    private var updatedAt = 0L

    private fun repo() =
        StopRepository(source, StopCache(cacheFile), db.stopVisitDao(), scope, clock = { now }, zone = { zone }, notBefore = { updatedAt })

    private fun StopRepository.awaitState(condition: (NearbyStops) -> Boolean): NearbyStops =
        runBlocking { withTimeout(5_000) { state.first(condition) } }

    @Test
    fun fetchesOnFirstLocationThenOnlyAfterMovingOneKilometer() = runBlocking {
        val r = repo()
        r.update(home)
        assertEquals(listOf(home to StopConfig.FETCH_RADIUS_METERS), calls)
        val ready = r.awaitState { it.status == NearbyStops.Status.READY }
        assertEquals(listOf("node/1"), ready.stops.map { it.id })

        r.update(north(900.0)) // 1 km 안: 그대로
        assertEquals(1, calls.size)

        now += StopRepository.RETRY_INTERVAL_MILLIS
        r.update(north(1_100.0)) // 1 km 넘게 벗어남: 새 중심으로 다시
        assertEquals(2, calls.size)
        assertEquals(north(1_100.0), calls.last().first)
        r.awaitState { it.stops.map { s -> s.id } == listOf("node/2") }
        Unit
    }

    @Test
    fun usesSavedListWithoutNetworkUntilItIsAWeekOld() = runBlocking {
        repo().update(home)
        assertTrue(cacheFile.isFile)

        val restarted = repo() // 앱을 다시 켠 것처럼
        restarted.update(north(300.0))
        assertEquals("저장된 목록을 쓴다", 1, calls.size)
        assertEquals(listOf("node/1"), restarted.awaitState { it.stops.isNotEmpty() }.stops.map { it.id })

        now += StopConfig.CACHE_MAX_AGE_MILLIS + 1
        restarted.update(home)
        assertEquals("7일이 지나면 다시 불러온다", 2, calls.size)
    }

    @Test
    fun appUpdateReplacesTheSavedList() = runBlocking {
        repo().update(home)
        now += 60_000
        updatedAt = now // 앱을 업데이트했다 (새 거점 데이터)
        val restarted = repo()
        restarted.update(north(300.0))
        assertEquals("업데이트 전에 저장한 목록은 다시 찾는다", 2, calls.size)
        assertEquals(listOf("node/2"), restarted.awaitState { it.stops.map { s -> s.id } == listOf("node/2") }.stops.map { it.id })
    }

    @Test
    fun outsideKoreaShowsNoStopsWithoutCountingAsFailure() = runBlocking {
        val r = repo()
        r.update(home)
        r.awaitState { it.stops.isNotEmpty() }

        outside = true
        now += StopRepository.RETRY_INTERVAL_MILLIS
        r.update(north(5_000.0)) // 범위 밖으로 멀리 갔다 (실제로는 해외)
        // 목록과 상태는 따로 바뀌어 잠깐 섞인 값이 보일 수 있으니, 둘 다 바뀐 상태를 기다린다 (멀리 있는 옛 목록은 지운다)
        val away = r.awaitState { it.status == NearbyStops.Status.OUTSIDE && it.stops.isEmpty() }
        assertEquals("이 지역은 거점 데이터가 없어요 (한국만 지원)", away.error)

        r.update(north(5_500.0)) // 1 km 안에서는 다시 확인하지 않는다
        assertEquals(2, calls.size)
        outside = false
        r.update(home) // 돌아오면 (실패로 세지 않아 기다리지 않고) 바로 다시 찾는다
        assertEquals(3, calls.size)
        val back = r.awaitState { it.status == NearbyStops.Status.READY && it.stops.isNotEmpty() }
        assertNull(back.error)
    }

    @Test
    fun failureKeepsOldListAndWaitsBeforeRetrying() = runBlocking {
        val r = repo()
        fail = true
        r.update(home)
        assertEquals(1, calls.size)
        r.awaitState { it.status == NearbyStops.Status.ERROR }
        r.update(home) // 바로 다시 요청하지 않는다
        assertEquals(1, calls.size)

        now += StopRepository.RETRY_INTERVAL_MILLIS
        fail = false
        r.update(home)
        assertEquals(2, calls.size)
        r.awaitState { it.status == NearbyStops.Status.READY && it.stops.isNotEmpty() }

        // 멀리 벗어났는데 실패하면 이전 목록을 계속 쓴다
        fail = true
        now += StopRepository.RETRY_INTERVAL_MILLIS
        r.update(north(1_500.0))
        assertEquals(3, calls.size)
        val kept = r.awaitState { it.status == NearbyStops.Status.READY }
        assertEquals(listOf("node/2"), kept.stops.map { it.id })
    }

    @Test
    fun failureReasonIsShownAndRetryNowSkipsTheWait() = runBlocking {
        val r = repo()
        reason = PlacesException("거점 서버에 요청이 많아요 (429)")
        fail = true
        r.update(home)
        val failed = r.awaitState { it.status == NearbyStops.Status.ERROR }
        assertEquals("거점 서버에 요청이 많아요 (429)", failed.error)

        // 기다리는 시간 안이라 자동으로는 다시 요청하지 않지만, "다시 시도"는 바로 요청한다
        r.update(home)
        assertEquals(1, calls.size)
        fail = false
        r.retryNow()
        val ready = r.awaitState { it.status == NearbyStops.Status.READY && it.stops.isNotEmpty() }
        assertEquals(2, calls.size)
        assertNull("성공하면 이유를 지운다", ready.error)

        // 이유가 없는 예외는 일반 문구로 보여 주고, 저장된 목록은 그대로 쓴다
        reason = null
        fail = true
        r.retryNow()
        val kept = r.awaitState { it.error != null && calls.size == 3 }
        assertEquals("거점을 찾는 중 오류가 났어요", kept.error)
        assertEquals(NearbyStops.Status.READY, kept.status)
        assertEquals(listOf("node/2"), kept.stops.map { it.id })
    }

    @Test
    fun repeatedFailuresWaitLongerBeforeRetrying() = runBlocking {
        val r = repo()
        val step = StopRepository.RETRY_INTERVAL_MILLIS
        fail = true
        r.update(home) // 실패 1
        now += step
        r.update(home) // 2분 뒤 다시 → 실패 2
        assertEquals(2, calls.size)
        now += step
        r.update(home) // 이번에는 4분을 기다린다
        assertEquals(2, calls.size)
        now += step
        r.update(home) // 4분 지남 → 실패 3
        assertEquals(3, calls.size)
        now += 7 * 60_000L
        r.update(home) // 8분이 안 됐다
        assertEquals(3, calls.size)

        fail = false
        now += 60_000L
        r.update(home) // 8분 지남 → 성공
        assertEquals(4, calls.size)
        r.awaitState { it.status == NearbyStops.Status.READY && it.stops.isNotEmpty() }

        // 성공하면 다시 2분 간격 (1 km 넘게 옮겨 다시 불러올 때)
        fail = true
        now += step
        r.update(north(1_500.0))
        assertEquals(5, calls.size)
        now += step
        r.update(north(1_500.0))
        assertEquals(6, calls.size)
        Unit
    }

    @Test
    fun turningOffClearsSavedListAndStopsFetching() = runBlocking {
        val r = repo()
        r.update(home)
        r.awaitState { it.stops.isNotEmpty() }
        assertTrue(cacheFile.isFile)

        r.setEnabled(false)
        val off = r.awaitState { it.status == NearbyStops.Status.OFF }
        assertTrue(off.stops.isEmpty())
        withTimeout(5_000) { while (cacheFile.exists()) delay(10) }
        r.update(north(5_000.0))
        r.onLocation(LocationSample(37.6, 127.1, now, 5f))
        assertEquals(1, calls.size)

        r.setEnabled(true)
        r.update(home) // 지운 뒤라 바로 다시 불러온다
        assertEquals(2, calls.size)
    }

    @Test
    fun inaccurateLocationsAreIgnored() = runBlocking {
        val r = repo()
        r.onLocation(LocationSample(37.5, 127.0, now, 500f))
        r.onLocation(LocationSample(37.5, 127.0, now, 8f))
        r.awaitState { it.status == NearbyStops.Status.READY }
        assertEquals(1, calls.size)
    }

    @Test
    fun visitedTodayComesFromTodaysVisitsAndResetsAtMidnight() = runBlocking {
        db.stopVisitDao().insertAll(listOf(StopVisitEntity("node/1", "2026-12-06", 1), StopVisitEntity("node/9", "2026-12-05", 2)))
        val r = repo()
        r.update(home)
        val today = r.awaitState { it.stops.isNotEmpty() && it.visitedToday.isNotEmpty() }
        assertEquals(setOf("node/1"), today.visitedToday)
        assertEquals(1, today.visitedCount)

        now = at(7, 0, 5) // 자정이 지났다
        r.update(home)
        r.awaitState { it.visitedToday.isEmpty() }
        assertEquals("같은 곳이고 7일이 안 됐으므로 다시 불러오지 않는다", 1, calls.size)
    }

    @Test
    fun cacheRoundTripAndBrokenFile() {
        val cache = StopCache(cacheFile)
        assertNull(cache.read())
        val entry = StopCache.Entry(
            LatLng(37.5, 127.0), 123L,
            listOf(
                StopPoint("way/1", "작은공원", StopKind.PARK, 37.501, 127.0, 75.0),
                StopPoint("node/2", "조형물", StopKind.ARTWORK, 37.51, 127.01),
            ),
        )
        cache.write(entry)
        assertEquals(entry, cache.read())
        cacheFile.writeText("{broken")
        assertNull(cache.read())
        cache.clear()
        assertFalse(cacheFile.exists())
    }
}
