package com.runquest.app.domain

import com.runquest.app.domain.model.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFilterTest {

    /** 위도 1도 ≈ 111.2km. 북쪽으로 meters 만큼 떨어진 좌표를 만든다. */
    private fun north(meters: Double, t: Long, acc: Float = 5f, speed: Float? = null, mock: Boolean = false) =
        LocationSample(37.0 + meters / 111_195.0, 127.0, t, acc, speed, mock)

    @Test
    fun `첫 좌표는 거리 0인 새 구간 시작점`() {
        val f = LocationFilter()
        val r = f.process(north(0.0, 0))
        assertEquals(FilterResult.Accepted(0.0, startsNewSegment = true), r)
    }

    @Test
    fun `정상 러닝 속도는 거리 누적`() {
        val f = LocationFilter()
        f.process(north(0.0, 0))
        val r = f.process(north(3.0 * 5, 5_000)) as FilterResult.Accepted // 3 m/s
        assertEquals(15.0, r.distanceMeters, 0.2)
        assertEquals(false, r.startsNewSegment)
    }

    @Test
    fun `정확도가 낮은 좌표는 거부`() {
        val f = LocationFilter()
        assertEquals(FilterResult.Rejected(RejectReason.LOW_ACCURACY), f.process(north(0.0, 0, acc = 50f)))
    }

    @Test
    fun `모의 위치는 설정에 따라 거부 또는 허용`() {
        assertEquals(
            FilterResult.Rejected(RejectReason.MOCK_LOCATION),
            LocationFilter().process(north(0.0, 0, mock = true)),
        )
        assertTrue(LocationFilter(FilterConfig(allowMock = true)).process(north(0.0, 0, mock = true)) is FilterResult.Accepted)
    }

    @Test
    fun `제자리 흔들림은 거리로 인정하지 않지만 천천히 움직이면 결국 누적`() {
        val f = LocationFilter()
        f.process(north(0.0, 0))
        assertEquals(FilterResult.Stationary, f.process(north(1.0, 1_000)))
        assertEquals(FilterResult.Stationary, f.process(north(2.0, 2_000)))
        val r = f.process(north(4.0, 3_000)) as FilterResult.Accepted
        assertEquals(4.0, r.distanceMeters, 0.1)
    }

    @Test
    fun `한 번 튀는 좌표는 무시하고 기준점을 유지`() {
        val f = LocationFilter()
        f.process(north(0.0, 0))
        val spike = f.process(north(200.0, 1_000)) // 200 m/s
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), spike)
        val r = f.process(north(6.0, 2_000)) as FilterResult.Accepted
        assertEquals(6.0, r.distanceMeters, 0.1)
        assertEquals(false, r.startsNewSegment)
    }

    @Test
    fun `차량 속도가 지속되면 해당 거리를 제외하고 새 구간에서 다시 측정`() {
        val f = LocationFilter()
        f.process(north(0.0, 0))
        // 15 m/s (54 km/h) 로 3초 이동
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), f.process(north(15.0, 1_000)))
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), f.process(north(30.0, 2_000)))
        val relocated = f.process(north(45.0, 3_000)) as FilterResult.Rejected
        assertEquals(RejectReason.TOO_FAST, relocated.reason)
        assertEquals(45.0, relocated.skippedMeters, 0.5)
        // 내린 뒤 다시 달리기: 첫 좌표는 새 구간 시작(거리 0), 그 다음부터 누적
        val first = f.process(north(55.0, 6_000)) as FilterResult.Accepted
        assertEquals(FilterResult.Accepted(0.0, startsNewSegment = true), first)
        val next = f.process(north(65.0, 9_000)) as FilterResult.Accepted
        assertEquals(10.0, next.distanceMeters, 0.1)
    }

    @Test
    fun `기기가 보고한 속도가 한계를 넘어도 거부`() {
        val f = LocationFilter()
        f.process(north(0.0, 0))
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), f.process(north(5.0, 1_000, speed = 12f)))
    }

    @Test
    fun `시간이 역행하는 좌표는 거부`() {
        val f = LocationFilter()
        f.process(north(0.0, 5_000))
        assertEquals(FilterResult.Rejected(RejectReason.OUT_OF_ORDER), f.process(north(10.0, 4_000)))
    }

    @Test
    fun `새 구간 시작 시 이전 좌표와 연결하지 않음`() {
        val f = LocationFilter()
        f.process(north(0.0, 0))
        f.startNewSegment()
        assertEquals(FilterResult.Accepted(0.0, startsNewSegment = true), f.process(north(500.0, 1_000)))
    }
}
