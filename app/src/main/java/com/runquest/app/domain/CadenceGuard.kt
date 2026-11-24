package com.runquest.app.domain

/**
 * 걸음 수로 "걸음 없는 이동"(자전거·킥보드 등 시속 23km 이하 이동)을 찾아낸다.
 *
 * 운동 시간 [windowMillis] 창마다 이동 거리와 걸음 수를 비교한다. 창 이동 거리가 [minDistanceMeters] 이상
 * (≈ 2 m/s 이상)인데 케이던스가 [minSpm] 미만인 창이 [requiredWindows] 번 연속되면 그 창들의 거리를 제외한다.
 * 달리기는 보통 150~190 걸음/분, 걷기도 100 걸음/분 이상이라 정상 러닝은 걸리지 않는다.
 * 연속 조건은 걸음 센서가 값을 몰아서 늦게 보내는 기기 때문에 생길 수 있는 오판을 줄이기 위한 것이다.
 */
class CadenceGuard(
    private val windowMillis: Long = 30_000,
    private val minDistanceMeters: Double = 60.0,
    private val minSpm: Double = 30.0,
    private val requiredWindows: Int = 2,
) {
    private var windowStart = 0L
    private var windowSteps = 0
    private var windowDistance = 0.0
    private var suspiciousDistance = 0.0
    private var suspiciousWindows = 0

    /** 시작·재개·복원 시 새 창을 연다. */
    fun reset(activeMillis: Long) {
        windowStart = activeMillis
        windowSteps = 0
        windowDistance = 0.0
        suspiciousDistance = 0.0
        suspiciousWindows = 0
    }

    fun onSteps(count: Int) {
        windowSteps += count
    }

    fun onDistance(meters: Double) {
        windowDistance += meters
    }

    /**
     * 창이 끝났으면 검사하고 다음 창을 연다.
     * @param enabled 걸음 센서를 쓸 수 있고 설정이 켜져 있을 때만 true. false 면 기록만 넘긴다.
     * @return 제외할 거리 (없으면 0)
     */
    fun evaluate(activeMillis: Long, enabled: Boolean): Double {
        val elapsed = activeMillis - windowStart
        if (elapsed < windowMillis) return 0.0
        val spm = windowSteps / (elapsed / 60_000.0)
        val suspicious = enabled && windowDistance >= minDistanceMeters && spm < minSpm
        var flagged = 0.0
        if (suspicious) {
            suspiciousWindows++
            suspiciousDistance += windowDistance
            if (suspiciousWindows >= requiredWindows) {
                flagged = suspiciousDistance
                suspiciousWindows = 0
                suspiciousDistance = 0.0
            }
        } else {
            suspiciousWindows = 0
            suspiciousDistance = 0.0
        }
        windowStart = activeMillis
        windowSteps = 0
        windowDistance = 0.0
        return flagged
    }
}
