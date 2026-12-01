package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import kotlin.math.cos

/**
 * GPS 좌표의 흔들림(지터)을 줄이는 칼만 필터. 동·북 두 축 각각에 [위치, 속도] 등속 모델을 쓴다.
 *
 * - 측정 잡음: 기기가 보고한 정확도(68% 신뢰 반경)를 축당 표준편차로 바꿔(÷1.5) 쓴다. 정확도가 나쁜 좌표일수록 덜 믿는다.
 * - 공정 잡음: 사람이 속도·방향을 바꾸는 정도(가속도 표준편차 [accelSigma], m/s²). 작을수록 매끈하지만 방향 전환을 늦게 따라간다.
 * - 좌표가 [MAX_GAP_MILLIS] 넘게 끊기면 그동안의 속도를 모르므로 그 좌표에서 새로 시작한다.
 *
 * 걷기·달리기 모의 실험(세 변 120m 안팎의 삼각형, GPS 오차 ±3~4m)에서 원시 좌표보다 경로의 꺾임이 1/3~1/4로 줄고
 * 거리 부풀림도 크게 줄었다(걷기 +7~41% → +2~7%, 달리기 +1~9% → 0~1%). 잡음이 없으면 직각으로 꺾을 때도 1.8m 안에서 따라간다.
 */
class GpsSmoother(private val accelSigma: Double) {
    private var ready = false
    private var originLat = 0.0
    private var originLng = 0.0
    private var metersPerDegLng = 0.0
    private var lastMillis = 0L
    private val east = Axis()
    private val north = Axis()

    /** 다음 좌표에서 새로 시작한다 (새 구간, 기준점 재설정). */
    fun reset() {
        ready = false
    }

    /** 측정 좌표를 넣고 다듬은 좌표를 돌려준다. 처음(또는 긴 끊김 뒤) 좌표는 그대로 돌려준다. */
    fun update(sample: LocationSample): LatLng {
        val r = measurementVariance(sample.accuracyMeters)
        if (!ready || sample.timestampMillis - lastMillis > MAX_GAP_MILLIS) {
            originLat = sample.latitude
            originLng = sample.longitude
            metersPerDegLng = METERS_PER_DEG_LAT * cos(Math.toRadians(originLat))
            east.start(r)
            north.start(r)
            lastMillis = sample.timestampMillis
            ready = true
            return sample.latLng
        }
        val dt = ((sample.timestampMillis - lastMillis) / 1000.0).coerceAtLeast(0.0)
        lastMillis = sample.timestampMillis
        val q = accelSigma * accelSigma
        east.step((sample.longitude - originLng) * metersPerDegLng, r, dt, q)
        north.step((sample.latitude - originLat) * METERS_PER_DEG_LAT, r, dt, q)
        return LatLng(originLat + north.position / METERS_PER_DEG_LAT, originLng + east.position / metersPerDegLng)
    }

    /** 한 축의 [위치, 속도]와 공분산 */
    private class Axis {
        var position = 0.0
        private var velocity = 0.0
        private var pp = 0.0
        private var pv = 0.0
        private var vv = 0.0

        fun start(r: Double) {
            position = 0.0
            velocity = 0.0
            pp = r
            pv = 0.0
            vv = INITIAL_SPEED_VARIANCE
        }

        fun step(z: Double, r: Double, dt: Double, q: Double) {
            // 예측: 같은 속도로 dt 만큼 이동, 가속도 잡음만큼 불확실성이 커진다
            position += velocity * dt
            val dt2 = dt * dt
            val ppPred = pp + 2 * dt * pv + dt2 * vv + q * dt2 * dt2 / 4
            val pvPred = pv + dt * vv + q * dt2 * dt / 2
            val vvPred = vv + q * dt2
            // 갱신: 측정값과의 차이를 칼만 이득만큼 반영
            val s = ppPred + r
            val kp = ppPred / s
            val kv = pvPred / s
            val innovation = z - position
            position += kp * innovation
            velocity += kv * innovation
            pp = (1 - kp) * ppPred
            pv = (1 - kp) * pvPred
            vv = vvPred - kv * pvPred
        }
    }

    companion object {
        /** 이보다 오래 좌표가 끊기면 새로 시작한다 */
        const val MAX_GAP_MILLIS = 10_000L

        /** 위도 1도의 길이 (m, 지구 평균 반지름 기준. [GeoUtils] 와 같다) */
        private const val METERS_PER_DEG_LAT = 111_195.0

        /** 처음 속도의 불확실성: (3 m/s)² */
        private const val INITIAL_SPEED_VARIANCE = 9.0

        /** 68% 신뢰 반경 ≈ 1.5σ (2차원 정규분포) */
        private fun measurementVariance(accuracyMeters: Float): Double {
            val sigma = accuracyMeters.coerceAtLeast(1f) / 1.5
            return sigma * sigma
        }
    }
}
