package com.runquest.app.virtual

import com.runquest.app.domain.FilterConfig
import com.runquest.app.domain.GoalMilestone
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.TrackingSession
import com.runquest.app.domain.TrackingStatus
import com.runquest.app.domain.VoiceScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * 실기기에서 하기 어려운 러닝 테스트를 가상 GPS 로 대신한다 (실기기 테스트 케이스의 ID 를 테스트 이름에 적는다).
 * 앱과 같은 추적 로직([TrackingSession], 기본 필터 = 칼만 필터 + 5m 문턱)에 1초마다 가상 좌표·걸음을 넣는다.
 */
class VirtualRunScenarioTest {

    private fun session(filter: FilterConfig = FilterConfig()) = TrackingSession(filter)

    @Test
    fun `F-09 러닝 목표 - 시간 20분 목표는 10분에 절반, 20분에 달성을 알린다`() {
        val goal = RunGoal.Time(20 * 60_000L)
        val run = VirtualRun(session(), goal = goal)
        run.move(seconds = 21 * 60, speed = 1.3) // 걷기 21분
        val crossings = milestones(run)
        assertEquals(listOf(GoalMilestone.HALF, GoalMilestone.REACHED), crossings.map { it.first })
        assertEquals(600.0, crossings[0].second / 1000.0, 3.0)
        assertEquals(1200.0, crossings[1].second / 1000.0, 3.0)
        assertEquals("목표 시간의 절반, 10분이 지났습니다.", VoiceScript.goal(goal, GoalMilestone.HALF))
        assertEquals("목표 20분 달성! 수고했어요.", VoiceScript.goal(goal, GoalMilestone.REACHED))
        assertTrue((run.finish().goalProgress ?: 0.0) >= 1.0)
    }

    @Test
    fun `F-09 러닝 목표 - 거리 3km 목표는 1_5km에 절반, 3km에 달성을 알린다`() {
        val goal = RunGoal.Distance(3_000.0)
        val run = VirtualRun(session(), goal = goal)
        run.move(seconds = 1_100, speed = 3.0) // 3 m/s 로 3.3km
        val crossings = milestones(run)
        assertEquals(listOf(GoalMilestone.HALF, GoalMilestone.REACHED), crossings.map { it.first })
        assertEquals(500.0, crossings[0].second / 1000.0, 500 * 0.05) // 1.5km ÷ 3 m/s, ±5%
        assertEquals(1000.0, crossings[1].second / 1000.0, 1000 * 0.05)
        assertTrue((run.finish().goalProgress ?: 0.0) >= 1.0)
    }

    /** 1초마다 본 상태에서 목표 안내 지점을 넘은 (지점, 운동 시간) — RunTrackingService 와 같은 방식 */
    private fun milestones(run: VirtualRun): List<Pair<GoalMilestone, Long>> {
        var prev = 0.0
        return run.observed.flatMap { s ->
            val now = s.goalProgress ?: 0.0
            GoalMilestone.crossed(prev, now).map { it to s.activeMillis }.also { prev = now }
        }
    }

    @Test
    fun `F-10 1km 구간 기록 - 2_3km 를 달리면 1km 구간 2개와 마지막 300m 구간, 1km 마다 안내 문구`() {
        val run = VirtualRun(session())
        run.move(seconds = 767, speed = 3.0) // 2.3km, 1km 당 5분 33초
        val result = run.finish()
        assertEquals(3, result.splits.size)
        result.splits.take(2).forEach { split ->
            assertEquals(1_000.0, split.distanceMeters, 0.01)
            assertEquals(333.0, split.durationMillis / 1000.0, 333 * 0.06)
        }
        assertEquals(300.0, result.splits[2].distanceMeters, 40.0)
        val first = VoiceScript.kilometer(result.splits[0], result.splits[0].durationMillis)
        assertTrue(first, first.startsWith("1킬로미터. 시간 5분"))
        assertTrue(first, first.contains("구간 페이스 5분"))
    }

    @Test
    fun `P-01 GPS 거리 정확도 - 400m 트랙 5바퀴(2km)를 3회 달려도 오차율 5% 이내`() {
        val laps = 5
        val report = StringBuilder()
        (1..3).forEach { seed ->
            val run = VirtualRun(session(), gps = VirtualGps(seed), course = Courses.track400)
            run.move(seconds = (Courses.TRACK_LAP * laps / 3.0).toInt(), speed = 3.0)
            val result = run.finish()
            val error = (result.distanceMeters - run.trueMeters) / run.trueMeters * 100
            report.append("${seed}회: 실제 ${"%.0f".format(run.trueMeters)}m → 앱 ${"%.0f".format(result.distanceMeters)}m (${"%+.1f".format(error)}%)\n")
            assertTrue("오차율 5% 초과\n$report", abs(error) <= 5.0)
            assertTrue("트랙에서 벗어난 경로\n$report", run.maxRouteOffset(result.segments.flatten()) < 10.0)
        }
        println(report)
    }

    @Test
    fun `P-04 장시간 러닝 - 2시간(좌표 7200개)을 처리해도 느려지지 않는다`() {
        val run = VirtualRun(session(), course = Courses.track400)
        val started = System.nanoTime()
        run.move(seconds = 60 * 60, speed = 3.0)
        val firstHourMs = (System.nanoTime() - started) / 1e6
        run.move(seconds = 60 * 60, speed = 3.0)
        val totalMs = (System.nanoTime() - started) / 1e6
        val checkpoint = run.session.checkpoint(run.t)!!
        val result = run.finish()
        println("1시간 ${"%.0f".format(firstHourMs)}ms, 2시간 ${"%.0f".format(totalMs)}ms, 경로 좌표 ${result.segments.sumOf { it.size }}개")
        assertEquals(2 * 60 * 60_000L, result.activeMillis)
        assertEquals(run.trueMeters, result.distanceMeters, run.trueMeters * 0.05)
        assertEquals(result.distanceMeters, checkpoint.distanceMeters, 0.01)
        // 좌표 1개 처리에 평균 1ms 를 넘지 않고(실제 좌표는 1초에 1개), 두 번째 시간도 첫 시간보다 크게 느려지지 않는다
        assertTrue("2시간 처리 ${totalMs}ms", totalMs < 7_200.0)
        assertTrue("두 번째 1시간이 느려짐: ${totalMs - firstHourMs}ms vs ${firstHourMs}ms", totalMs - firstHourMs < firstHourMs * 3 + 500)
    }

    @Test
    fun `S-01 모의 위치 차단 - 정식 빌드 설정은 모의 위치 좌표를 거리로 인정하지 않는다`() {
        val release = VirtualRun(session(FilterConfig(allowMock = false)))
        release.move(seconds = 300, speed = 1.3, mock = true)
        val blocked = release.finish()
        assertEquals(0.0, blocked.distanceMeters, 0.0)
        assertEquals(300, blocked.rejectedPoints) // 시작점(일반 좌표)을 뺀 모의 위치 300개 모두 거부
        // 디버그 빌드(에뮬레이터 경로 재생용)만 허용
        val debug = VirtualRun(session(FilterConfig(allowMock = true)))
        debug.move(seconds = 300, speed = 1.3, mock = true)
        assertEquals(390.0, debug.finish().distanceMeters, 390 * 0.1)
        // 빌드 설정: release 는 ALLOW_MOCK_LOCATION = false
        val gradle = File("build.gradle.kts").readText()
        fun allowMockIn(buildType: String) = gradle.substringAfter("$buildType {").substringAfter("\"ALLOW_MOCK_LOCATION\", \"").substringBefore("\"")
        assertEquals("false", allowMockIn("release"))
        assertEquals("true", allowMockIn("debug"))
    }

    @Test
    fun `S-02 차량 이동 차단 - 걷기 4분, 차량 3분(시속 54km), 걷기 4분이면 차량 구간을 거리에서 빼고 제외 거리로 남긴다`() {
        val run = VirtualRun(session())
        run.move(seconds = 240, speed = 1.3)
        val walkBefore = run.trueMeters
        run.move(seconds = 180, speed = 15.0, spm = 0.0)
        val car = run.trueMeters - walkBefore
        run.move(seconds = 240, speed = 1.3)
        val walk = run.trueMeters - car
        val result = run.finish()
        assertEquals(walk, result.distanceMeters, walk * 0.12)
        assertEquals(car, result.flaggedDistanceMeters, car * 0.10)
        assertTrue("차량 구간 앞뒤로 경로가 끊겨야 함", result.segments.size >= 2)
    }

    @Test
    fun `S-03 걸음 없는 이동 차단 - 자전거(초속 4_5m, 걸음 없음) 3분은 빼고, 이어서 걸은 2분은 인정한다`() {
        val run = VirtualRun(session())
        run.move(seconds = 180, speed = 4.5, spm = 0.0) // 속도 제한(6.5 m/s)보다 느린 자전거
        val bike = run.trueMeters
        run.move(seconds = 120, speed = 1.3)
        val walk = run.trueMeters - bike
        val result = run.finish()
        val noStep = result.flaggedDistanceMeters // 걸음 없는 이동 + 비정상 속도
        assertTrue("자전거 ${bike}m 중 제외 ${noStep}m", noStep >= bike * 0.8 && noStep <= bike * 1.05)
        assertEquals(walk, result.distanceMeters, 60.0)
        // 같은 시간을 걸음(170걸음/분)과 함께 달리면 제외하지 않는다
        val runner = VirtualRun(session())
        runner.move(seconds = 300, speed = 3.0)
        assertEquals(0.0, runner.finish().flaggedDistanceMeters, 0.0)
    }

    @Test
    fun `R-04 GPS 약한 곳 - 건물 안 45초 동안 신호 약함을 표시하고 튀는 좌표 없이 회복한다`() {
        val run = VirtualRun(session())
        run.move(seconds = 120, speed = 1.3)
        val weakFrom = run.observed.size
        // 건물 안: 정확도 35~60m 에 실제 위치에서 30~80m 씩 튀는 좌표
        run.move(
            seconds = 45,
            speed = 1.3,
            accuracy = { i -> 35f + (i % 6) * 5f },
            offset = { i -> if (i % 7 == 3) 80.0 to 30.0 else (i % 5) * 8.0 to 0.0 },
        )
        val weak = run.observed.subList(weakFrom, run.observed.size).toList()
        run.move(seconds = 120, speed = 1.3)
        val result = run.finish()
        assertTrue("신호 약함 표시", weak.drop(1).all { it.weakSignal })
        assertTrue("회복 후 신호 약함 해제·러닝 계속", !run.observed.last().weakSignal && run.observed.last().status == TrackingStatus.RUNNING)
        assertEquals(run.trueMeters, result.distanceMeters, run.trueMeters * 0.10)
        assertTrue("튀는 좌표가 경로에 들어감", run.maxRouteOffset(result.segments.flatten()) < 10.0)
    }

    @Test
    fun `R-04 GPS 끊긴 곳 - 달리는 중 2분씩 3번 신호가 끊겨도 운동 시간과 구간 페이스가 실제와 같다 (결함 11)`() {
        // 실기기 캡처 러닝(v0.6.1)의 재현: 끊긴 동안 자동 일시정지되어 시간만 빠지고 구간이 2'03"·4'35" 로 계산됐다
        val run = VirtualRun(session())
        repeat(3) {
            run.move(seconds = 300, speed = 2.53) // 6'35"/km
            run.move(seconds = 120, speed = 2.53, reportSpeed = false, accuracy = { 735f }) // 신호 끊김 (정확도 ±735m)
        }
        run.move(seconds = 240, speed = 2.53)
        val result = run.finish()
        assertEquals(run.t, result.activeMillis) // 끊긴 6분도 달린 시간
        assertEquals(run.trueMeters, result.distanceMeters, run.trueMeters * 0.05)
        val full = result.splits.filter { it.distanceMeters >= 999.0 }
        assertEquals(3, full.size)
        full.forEach {
            assertEquals(395.0, it.durationMillis / 1000.0, 395 * 0.06)
            assertTrue(it.isPlausible)
        }
    }
}
