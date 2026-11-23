package com.runquest.app.domain

import com.runquest.app.domain.model.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackingSessionTest {

    private fun north(meters: Double, t: Long) = LocationSample(37.0 + meters / 111_195.0, 127.0, t, 5f)

    @Test
    fun `시작 일시정지 재개 종료 시 시간과 거리 누적`() {
        val s = TrackingSession()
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
        assertNull(TrackingSession().finish(0, 0))
    }

    @Test
    fun `대기 중에도 현재 위치는 갱신`() {
        val s = TrackingSession()
        s.onLocation(north(0.0, 0))
        assertEquals(37.0, s.snapshot().lastLocation!!.latitude, 1e-9)
        assertEquals(0.0, s.snapshot().distanceMeters, 0.0)
    }
}
