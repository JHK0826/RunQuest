package com.runquest.app.domain

import com.runquest.app.domain.model.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackingSessionTest {

    private fun north(meters: Double, t: Long) = LocationSample(37.0 + meters / 111_195.0, 127.0, t, 5f)

    @Test
    fun `시작 일시정지 재개 종료 시 시간과 거리 누적`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(nowElapsed = 0, nowWallClock = 1_000_000)
        s.onLocation(north(0.0, 0))
        s.onLocation(north(30.0, 10_000))
        s.tick(10_000)
        assertEquals(10_000, s.snapshot().activeMillis)

        s.pause(20_000)
        s.onLocation(north(200.0, 50_000)) // 일시정지 중 이동은 무시
        assertEquals(TrackingStatus.PAUSED, s.snapshot().status)

        s.resume(60_000)
        s.onLocation(north(300.0, 61_000)) // 재개 후 첫 좌표: 새 구간, 거리 0
        s.onLocation(north(330.0, 71_000))
        val result = s.finish(nowElapsed = 80_000, nowWallClock = 1_080_000)!!

        assertEquals(20_000 + 20_000, result.activeMillis)
        assertEquals(60.0, result.distanceMeters, 0.5)
        assertEquals(2, result.segments.size)
        assertEquals(1_000_000, result.startedAt)
        assertEquals(TrackingStatus.IDLE, s.snapshot().status)
    }

    @Test
    fun `대기 중에는 종료해도 결과 없음`() {
        assertNull(TrackingSession(FilterConfig.RAW).finish(0, 0))
    }

    @Test
    fun `대기 중에도 현재 위치는 갱신`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.onLocation(north(0.0, 0))
        assertEquals(37.0, s.snapshot().lastLocation!!.latitude, 1e-9)
        assertEquals(0.0, s.snapshot().distanceMeters, 0.0)
    }

    @Test
    fun `유효 거리 500m 마다 드롭 추첨 - 일시정지·비정상 구간 제외`() {
        val levels = mutableListOf<Int>()
        var n = 0
        val roller = LootRoller { level -> levels += level; n++; if (n % 2 == 1) Drop.Gold(10) else null }
        val s = TrackingSession(FilterConfig.RAW, lootRoller = roller)
        s.start(0, 0, level = 7)
        // 3 m/s 로 1,200m 이동 (400초, 10초 간격)
        for (i in 0..40) s.onLocation(north(i * 30.0, i * 10_000L))
        assertEquals(1200.0, s.snapshot().distanceMeters, 1.0)
        assertEquals(2, levels.size) // 500m, 1,000m
        assertEquals(listOf(7, 7), levels)
        assertEquals(1, s.snapshot().drops.size) // 두 번째 추첨은 꽝
        assertEquals(10, s.snapshot().goldCollected)

        // 일시정지 중 이동은 추첨 없음
        s.pause(410_000)
        s.onLocation(north(2_000.0, 420_000))
        // 차량 속도(15 m/s)로 이동해도 추첨 없음
        s.resume(430_000)
        s.onLocation(north(2_000.0, 431_000))
        for (i in 1..20) s.onLocation(north(2_000.0 + i * 15.0, 431_000L + i * 1_000L))
        assertEquals(2, levels.size)

        val result = s.finish(500_000, 500_000)!!
        assertEquals(listOf<Drop>(Drop.Gold(10)), result.drops)
    }
}

