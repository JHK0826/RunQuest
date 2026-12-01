package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.random.Random

/**
 * 판정 규칙(정확도·모의 위치·속도·제자리·새 구간)은 좌표를 다듬지 않는 [FilterConfig.RAW] 로 정확한 좌표에서 시험하고,
 * 칼만 필터로 다듬는 앱 기본 설정은 아래 '다듬기' 테스트에서 시험한다.
 */
class LocationFilterTest {

    /** 위도 1도 ≈ 111.2km. 북쪽으로 meters 만큼 떨어진 좌표를 만든다. */
    private fun north(meters: Double, t: Long, acc: Float = 5f, speed: Float? = null, mock: Boolean = false) =
        LocationSample(37.0 + meters / 111_195.0, 127.0, t, acc, speed, mock)

    @Test
    fun `첫 좌표는 거리 0인 새 구간 시작점`() {
        val f = LocationFilter(FilterConfig.RAW)
        val r = f.process(north(0.0, 0))
        assertEquals(FilterResult.Accepted(0.0, startsNewSegment = true, position = north(0.0, 0).latLng), r)
    }

    @Test
    fun `정상 러닝 속도는 거리 누적`() {
        val f = LocationFilter(FilterConfig.RAW)
        f.process(north(0.0, 0))
        val r = f.process(north(3.0 * 5, 5_000)) as FilterResult.Accepted // 3 m/s
        assertEquals(15.0, r.distanceMeters, 0.2)
        assertEquals(false, r.startsNewSegment)
    }

    @Test
    fun `정확도가 낮은 좌표는 거부`() {
        val f = LocationFilter(FilterConfig.RAW)
        assertEquals(FilterResult.Rejected(RejectReason.LOW_ACCURACY), f.process(north(0.0, 0, acc = 50f)))
    }

    @Test
    fun `모의 위치는 설정에 따라 거부 또는 허용`() {
        assertEquals(
            FilterResult.Rejected(RejectReason.MOCK_LOCATION),
            LocationFilter(FilterConfig.RAW).process(north(0.0, 0, mock = true)),
        )
        assertTrue(LocationFilter(FilterConfig.RAW.copy(allowMock = true)).process(north(0.0, 0, mock = true)) is FilterResult.Accepted)
    }

    @Test
    fun `제자리 흔들림은 거리로 인정하지 않지만 천천히 움직이면 결국 누적`() {
        val f = LocationFilter(FilterConfig.RAW)
        f.process(north(0.0, 0))
        assertEquals(FilterResult.Stationary, f.process(north(1.0, 1_000)))
        assertEquals(FilterResult.Stationary, f.process(north(2.0, 2_000)))
        val r = f.process(north(4.0, 3_000)) as FilterResult.Accepted
        assertEquals(4.0, r.distanceMeters, 0.1)
    }

    @Test
    fun `한 번 튀는 좌표는 무시하고 기준점을 유지`() {
        val f = LocationFilter(FilterConfig.RAW)
        f.process(north(0.0, 0))
        val spike = f.process(north(200.0, 1_000)) // 200 m/s
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), spike)
        val r = f.process(north(6.0, 2_000)) as FilterResult.Accepted
        assertEquals(6.0, r.distanceMeters, 0.1)
        assertEquals(false, r.startsNewSegment)
    }

    @Test
    fun `차량 속도가 지속되면 해당 거리를 제외하고 새 구간에서 다시 측정`() {
        val f = LocationFilter(FilterConfig.RAW)
        f.process(north(0.0, 0))
        // 15 m/s (54 km/h) 로 3초 이동
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), f.process(north(15.0, 1_000)))
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), f.process(north(30.0, 2_000)))
        val relocated = f.process(north(45.0, 3_000)) as FilterResult.Rejected
        assertEquals(RejectReason.TOO_FAST, relocated.reason)
        assertEquals(45.0, relocated.skippedMeters, 0.5)
        // 내린 뒤 다시 달리기: 첫 좌표는 새 구간 시작(거리 0), 그 다음부터 누적
        val first = f.process(north(55.0, 6_000)) as FilterResult.Accepted
        assertEquals(FilterResult.Accepted(0.0, startsNewSegment = true, position = north(55.0, 6_000).latLng), first)
        val next = f.process(north(65.0, 9_000)) as FilterResult.Accepted
        assertEquals(10.0, next.distanceMeters, 0.1)
    }

    @Test
    fun `기기가 보고한 속도가 한계를 넘어도 거부`() {
        val f = LocationFilter(FilterConfig.RAW)
        f.process(north(0.0, 0))
        assertEquals(FilterResult.Rejected(RejectReason.TOO_FAST), f.process(north(5.0, 1_000, speed = 12f)))
    }

    @Test
    fun `시간이 역행하는 좌표는 거부`() {
        val f = LocationFilter(FilterConfig.RAW)
        f.process(north(0.0, 5_000))
        assertEquals(FilterResult.Rejected(RejectReason.OUT_OF_ORDER), f.process(north(10.0, 4_000)))
    }

    @Test
    fun `새 구간 시작 시 이전 좌표와 연결하지 않음`() {
        val f = LocationFilter(FilterConfig.RAW)
        f.process(north(0.0, 0))
        f.startNewSegment()
        assertEquals(
            FilterResult.Accepted(0.0, startsNewSegment = true, position = north(500.0, 1_000).latLng),
            f.process(north(500.0, 1_000)),
        )
    }

    // ── 다듬기 (앱 기본 설정: 칼만 필터 + 5m 문턱) ──

    /** 북쪽으로 north m, 동쪽으로 east m 떨어진 좌표 */
    private fun at(north: Double, east: Double, t: Long, acc: Float = 4f) =
        LocationSample(37.0 + north / 111_195.0, 127.0 + east / (111_195.0 * kotlin.math.cos(Math.toRadians(37.0))), t, acc)

    private fun LatLng.northMeters() = (latitude - 37.0) * 111_195.0
    private fun LatLng.eastMeters() = (longitude - 127.0) * 111_195.0 * kotlin.math.cos(Math.toRadians(37.0))

    /** 좌표들을 필터에 넣어 (누적 거리, 경로 좌표) 를 돌려준다 */
    private fun record(f: LocationFilter, samples: List<LocationSample>): Pair<Double, List<LatLng>> {
        var dist = 0.0
        val route = ArrayList<LatLng>()
        for (s in samples) {
            val r = f.process(s)
            if (r is FilterResult.Accepted) {
                dist += r.distanceMeters
                route += r.position
            }
        }
        return dist to route
    }

    /** 경로가 꺾인 각도의 합(°). 지그재그일수록 크다 */
    private fun turning(route: List<LatLng>): Double = route.windowed(3).sumOf { (a, b, c) ->
        val h1 = atan2(b.northMeters() - a.northMeters(), b.eastMeters() - a.eastMeters())
        val h2 = atan2(c.northMeters() - b.northMeters(), c.eastMeters() - b.eastMeters())
        abs(Math.toDegrees((h2 - h1 + 3 * Math.PI) % (2 * Math.PI) - Math.PI))
    }

    /** 1.3 m/s 로 북쪽으로 2분 걷는 동안 GPS 가 ±3m 안팎으로 흔들림 (서서히 흘러가는 오차 + 순간 잡음) */
    private fun jitteryWalk(seed: Int): List<LocationSample> {
        val rnd = Random(seed)
        var en = 0.0
        var ee = 0.0
        return (0..120).map { t ->
            en = 0.9 * en + 1.1 * rnd.nextDouble(-1.0, 1.0)
            ee = 0.9 * ee + 1.1 * rnd.nextDouble(-1.0, 1.0)
            at(1.3 * t + en + rnd.nextDouble(-1.0, 1.0), ee + rnd.nextDouble(-1.0, 1.0), t * 1_000L)
        }
    }

    @Test
    fun `다듬기 - 흔들리는 좌표의 지그재그와 거리 부풀림을 줄인다`() {
        val truth = 1.3 * 120
        var rawTurning = 0.0
        var smoothTurning = 0.0
        val log = StringBuilder()
        repeat(5) { seed ->
            val samples = jitteryWalk(seed)
            val (rawDist, rawRoute) = record(LocationFilter(FilterConfig.RAW), samples)
            val (dist, route) = record(LocationFilter(), samples)
            rawTurning += turning(rawRoute)
            smoothTurning += turning(route)
            log.append("seed $seed: 거리 원시 ${"%.1f".format(rawDist)} → ${"%.1f".format(dist)} (실제 $truth), 꺾임 ${"%.0f".format(turning(rawRoute))} → ${"%.0f".format(turning(route))}\n")
            assertTrue("다듬은 거리가 실제에 더 가까워야 함\n$log", abs(dist - truth) < abs(rawDist - truth))
            assertTrue("다듬은 거리 오차 10% 이내\n$log", abs(dist / truth - 1) < 0.10)
        }
        println(log)
        assertTrue("꺾임 합계 ${"%.0f".format(smoothTurning)} 가 원시 ${"%.0f".format(rawTurning)} 의 60% 미만이어야 함\n$log", smoothTurning < rawTurning * 0.6)
    }

    @Test
    fun `다듬기 - 흔들림이 없으면 곧은 길과 직각으로 꺾는 길을 그대로 따라간다`() {
        // 3 m/s 로 북쪽 60초 → 동쪽 60초 (360m)
        val samples = (0..60).map { at(3.0 * it, 0.0, it * 1_000L, acc = 5f) } +
            (1..60).map { at(180.0, 3.0 * it, (60 + it) * 1_000L, acc = 5f) }
        val (dist, route) = record(LocationFilter(), samples)
        assertEquals(360.0, dist, 6.0) // 마지막 5m 미만 이동은 아직 더하지 않음
        val maxOff = route.maxOf { p ->
            val n = p.northMeters()
            val e = p.eastMeters()
            minOf(if (n <= 180) abs(e) else Double.MAX_VALUE, if (e >= 0) abs(n - 180) else Double.MAX_VALUE, Math.hypot(n - 180, e))
        }
        assertTrue("꺾는 곳에서 벗어난 거리 $maxOff", maxOff < 2.5)
    }

    @Test
    fun `다듬기 - 버린 좌표는 쓰지 않고 새 구간과 긴 끊김 뒤에는 받은 좌표에서 새로 시작한다`() {
        val f = LocationFilter()
        f.process(at(0.0, 0.0, 0))
        (1..10).forEach { f.process(at(1.3 * it, 0.0, it * 1_000L)) }
        // 한 번 튀는 좌표(200m)는 버리고, 다음 좌표가 그쪽으로 끌려가지 않는다
        assertTrue(f.process(at(213.0, 0.0, 11_000)) is FilterResult.Rejected)
        val next = (12..20).map { f.process(at(1.3 * it, 0.0, it * 1_000L)) }.filterIsInstance<FilterResult.Accepted>().last()
        assertTrue("튀는 좌표에 끌려감: ${next.position.northMeters()}", next.position.northMeters() < 1.3 * 20 + 3)
        // 새 구간: 첫 좌표는 받은 좌표 그대로
        f.startNewSegment()
        val first = f.process(at(500.0, 40.0, 30_000)) as FilterResult.Accepted
        assertEquals(at(500.0, 40.0, 30_000).latLng, first.position)
        // 긴 끊김(10초 초과) 뒤에는 속도를 모르므로 받은 좌표에서 새로 시작한다
        val g = GpsSmoother(1.0)
        g.update(at(0.0, 0.0, 0))
        g.update(at(3.0, 0.0, 1_000))
        assertEquals(at(60.0, 0.0, 20_000).latLng, g.update(at(60.0, 0.0, 20_000)))
    }
}
