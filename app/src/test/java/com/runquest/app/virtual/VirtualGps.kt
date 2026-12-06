package com.runquest.app.virtual

import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.TrackingSession
import com.runquest.app.domain.TrackingState
import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 가상 테스트용 GPS. 실기기 없이 "어디를 얼마나 빠르게 움직였는지"로 1초마다 좌표를 만들어 앱의 추적 로직에 넣는다.
 *
 * 좌표 오차 = 서서히 흘러가는 오차(AR(1), 축마다 표준편차 [driftSigma], 1초 상관 [driftRho]) + 순간 잡음([whiteSigma]).
 * 기본값은 하늘이 트인 곳(운동장)의 휴대폰 GPS 와 비슷한 수준(보고 정확도 4m)이다.
 */
class VirtualGps(
    seed: Int = 1,
    private val driftSigma: Double = 2.5,
    private val driftRho: Double = 0.95,
    private val whiteSigma: Double = 0.4,
) {
    private val rnd = Random(seed)
    private var driftEast = 0.0
    private var driftNorth = 0.0

    private fun gauss(): Double {
        // Box–Muller
        val u = rnd.nextDouble(1e-12, 1.0)
        val v = rnd.nextDouble()
        return sqrt(-2 * kotlin.math.ln(u)) * cos(2 * PI * v)
    }

    /** 실제 위치(동·북 m)에 오차를 더한 좌표 */
    fun sample(
        east: Double,
        north: Double,
        tMillis: Long,
        accuracy: Float = 4f,
        speedMps: Float? = null,
        mock: Boolean = false,
        noise: Boolean = true,
    ): LocationSample {
        if (noise) {
            val k = sqrt(1 - driftRho * driftRho) * driftSigma
            driftEast = driftRho * driftEast + k * gauss()
            driftNorth = driftRho * driftNorth + k * gauss()
        }
        val e = east + if (noise) driftEast + whiteSigma * gauss() else 0.0
        val n = north + if (noise) driftNorth + whiteSigma * gauss() else 0.0
        return LocationSample(toLatLng(e, n).latitude, toLatLng(e, n).longitude, tMillis, accuracy, speedMps, mock)
    }

    companion object {
        const val BASE_LAT = 37.5
        const val BASE_LNG = 127.0
        private const val M_PER_DEG_LAT = 111_195.0
        private val M_PER_DEG_LNG = M_PER_DEG_LAT * cos(Math.toRadians(BASE_LAT))

        fun toLatLng(east: Double, north: Double) = LatLng(BASE_LAT + north / M_PER_DEG_LAT, BASE_LNG + east / M_PER_DEG_LNG)

        /** 좌표 → (동, 북) m */
        fun toMeters(p: LatLng) = Pair((p.longitude - BASE_LNG) * M_PER_DEG_LNG, (p.latitude - BASE_LAT) * M_PER_DEG_LAT)
    }
}

/** 지나간 거리 s(m) → 실제 위치(동, 북 m) */
fun interface Course {
    fun at(s: Double): Pair<Double, Double>
}

object Courses {
    /** 북쪽으로 곧은 길 */
    val straightNorth = Course { s -> 0.0 to s }

    /** 표준 400m 트랙 1레인 (직선 84.39m 두 개 + 반지름 36.8m 곡선 두 개 ≈ 400m) */
    val track400 = Course { s0 ->
        val straight = 84.39
        val r = 36.8
        val half = PI * r
        val lap = 2 * straight + 2 * half
        val s = ((s0 % lap) + lap) % lap
        when {
            s < straight -> s to 0.0
            s < straight + half -> {
                val a = (s - straight) / r - PI / 2
                (straight + r * cos(a)) to (r + r * sin(a))
            }
            s < 2 * straight + half -> (straight - (s - straight - half)) to 2 * r
            else -> {
                val a = (s - 2 * straight - half) / r + PI / 2
                (r * cos(a)) to (r + r * sin(a))
            }
        }
    }
    const val TRACK_LAP = 2 * 84.39 + 2 * PI * 36.8
}

/** 가상 러닝 1회: 초마다 (속도, 걸음/분, 정확도, 모의 위치) 를 정해 좌표·걸음을 넣고 1초마다 tick 한다. */
class VirtualRun(
    val session: TrackingSession,
    private val gps: VirtualGps = VirtualGps(),
    private val course: Course = Courses.straightNorth,
    goal: RunGoal? = null,
    private val stepSensor: Boolean = true,
    /** 시작 벽시계 (ms). 저장한 날짜가 중요한 테스트(거점 하루 1번)에서 지금 시각 근처로 준다 */
    private val wallStart: Long = 0L,
) {
    var t = 0L
        private set
    var trueMeters = 0.0
        private set
    private var steps = 10_000.0

    /** 상태를 1초마다 받아 보는 관찰자 (목표 안내·신호 표시 확인용) */
    val observed = ArrayList<TrackingState>()

    init {
        session.start(nowElapsed = 0, nowWallClock = wallStart, level = 1, goal = goal)
        feed(speed = 0.0, spm = 0.0)
    }

    /**
     * [seconds] 초 동안 [speed] m/s 로 움직인다.
     * @param spm 걸음/분 (0 이면 걸음 없음, 예: 자전거)
     * @param reportSpeed 기기가 속도를 보고하는지
     * @param accuracy 초 → 보고 정확도
     * @param offset 초 → 실제 위치에 더할 (동, 북) 어긋남 (건물 안에서 튀는 좌표 등)
     */
    fun move(
        seconds: Int,
        speed: Double,
        spm: Double = if (speed >= 2.0) 170.0 else 110.0,
        reportSpeed: Boolean = true,
        mock: Boolean = false,
        accuracy: (Int) -> Float = { 4f },
        offset: (Int) -> Pair<Double, Double> = { 0.0 to 0.0 },
    ) {
        repeat(seconds) { i ->
            t += 1_000
            trueMeters += speed
            feed(speed, spm, reportSpeed, mock, accuracy(i), offset(i))
        }
    }

    private fun feed(
        speed: Double,
        spm: Double,
        reportSpeed: Boolean = true,
        mock: Boolean = false,
        accuracy: Float = 4f,
        offset: Pair<Double, Double> = 0.0 to 0.0,
    ) {
        val (e, n) = course.at(trueMeters)
        session.onLocation(gps.sample(e + offset.first, n + offset.second, t, accuracy, if (reportSpeed) speed.toFloat() else null, mock))
        if (stepSensor) {
            steps += spm / 60.0
            session.onSteps(steps.toLong())
        }
        session.tick(t)
        observed += session.snapshot()
    }

    fun finish(): CompletedRun = session.finish(nowElapsed = t, nowWallClock = wallStart + t)!!

    /** 경로 좌표가 실제 코스에서 가장 멀리 벗어난 거리(m) */
    fun maxRouteOffset(route: List<LatLng>, samples: Int = 4_000): Double {
        val truth = (0..samples).map { course.at(trueMeters * it / samples) }
        return route.maxOfOrNull { p ->
            val (e, n) = VirtualGps.toMeters(p)
            truth.minOf { (te, tn) -> hypot(e - te, n - tn) }
        } ?: 0.0
    }
}
