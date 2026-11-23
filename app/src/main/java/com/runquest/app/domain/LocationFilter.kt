package com.runquest.app.domain

import com.runquest.app.domain.model.LocationSample

/**
 * 부정 사용 방지 / 노이즈 제거 필터 설정값.
 *
 * @param maxAccuracyMeters 이보다 정확도가 나쁜(반경이 큰) 좌표는 버린다.
 * @param maxSpeedMps 사람이 달릴 수 있는 최대 속도. 6.5 m/s ≈ 23.4 km/h ≈ 2'34"/km 로,
 *   마라톤 세계기록 페이스(약 5.7 m/s)보다 빠르다. 이보다 빠른 구간은 자전거·차량으로 간주한다.
 * @param minMovementMeters 이보다 짧은 이동은 제자리 GPS 흔들림(지터)으로 보고 거리에 더하지 않는다.
 * @param relocateAfterViolations 연속으로 이만큼 속도 위반이 발생하면 "실제로 다른 곳으로 이동했다"고 보고
 *   기준점을 새 위치로 옮긴다. (한두 번의 튀는 좌표는 무시하고, 차량 탑승처럼 지속되는 경우만 재설정)
 * @param allowMock 모의 위치 허용 여부. 디버그 빌드(에뮬레이터 테스트)에서만 true 로 둔다.
 */
data class FilterConfig(
    val maxAccuracyMeters: Float = 25f,
    val maxSpeedMps: Double = 6.5,
    val minMovementMeters: Double = 3.0,
    val relocateAfterViolations: Int = 3,
    val allowMock: Boolean = false,
)

enum class RejectReason { LOW_ACCURACY, MOCK_LOCATION, OUT_OF_ORDER, TOO_FAST }

sealed interface FilterResult {
    /**
     * 경로에 추가할 좌표.
     * @param distanceMeters 이번 좌표로 누적할 거리
     * @param startsNewSegment true 이면 이전 좌표와 선으로 잇지 않는다(재개 직후, 비정상 구간 직후).
     */
    data class Accepted(val distanceMeters: Double, val startsNewSegment: Boolean) : FilterResult

    /** 의미 있는 이동이 없음(제자리 흔들림). 거리 누적 없음. */
    data object Stationary : FilterResult

    /**
     * 버려진 좌표.
     * @param skippedMeters 비정상 속도로 판정되어 거리에서 제외된 이동량(기준점 재설정 시점에만 값이 있음)
     */
    data class Rejected(val reason: RejectReason, val skippedMeters: Double = 0.0) : FilterResult
}

/**
 * 연속된 GPS 좌표를 받아 러닝 거리로 인정할지 판정하는 상태 기반 필터.
 *
 * 판정 순서:
 * 1. 모의 위치 → 거부
 * 2. 정확도 낮음 → 거부
 * 3. 기준점이 없으면 → 새 구간 시작점으로 채택(거리 0)
 * 4. 시간 역행/중복 → 거부
 * 5. 기준점 대비 속도(또는 기기 보고 속도)가 한계 초과 → 거부. 연속 N회면 기준점을 옮기고 해당 이동량을 "제외 거리"로 기록
 * 6. 이동량이 최소값 미만 → 제자리 (기준점 유지: 천천히 움직여도 결국 누적되도록)
 * 7. 그 외 → 채택
 */
class LocationFilter(private val config: FilterConfig = FilterConfig()) {

    private var anchor: LocationSample? = null
    private var pendingNewSegment = true
    private var consecutiveViolations = 0

    /** 일시정지 후 재개 등, 이전 좌표와 연결하지 않고 새 구간을 시작할 때 호출한다. */
    fun startNewSegment() {
        anchor = null
        pendingNewSegment = true
        consecutiveViolations = 0
    }

    fun process(sample: LocationSample): FilterResult {
        if (sample.isMock && !config.allowMock) return FilterResult.Rejected(RejectReason.MOCK_LOCATION)
        if (sample.accuracyMeters > config.maxAccuracyMeters) return FilterResult.Rejected(RejectReason.LOW_ACCURACY)

        val prev = anchor ?: return accept(sample, 0.0)

        val dtMillis = sample.timestampMillis - prev.timestampMillis
        if (dtMillis <= 0) return FilterResult.Rejected(RejectReason.OUT_OF_ORDER)

        val distance = GeoUtils.distanceMeters(prev.latitude, prev.longitude, sample.latitude, sample.longitude)
        val computedSpeed = distance / (dtMillis / 1000.0)
        val reportedSpeed = sample.speedMps?.toDouble() ?: 0.0

        if (computedSpeed > config.maxSpeedMps || reportedSpeed > config.maxSpeedMps) {
            consecutiveViolations++
            if (consecutiveViolations >= config.relocateAfterViolations) {
                // 지속적인 고속 이동 → 차량/자전거로 판단. 이 이동은 거리에서 제외하고 새 위치부터 다시 측정한다.
                anchor = sample
                pendingNewSegment = true
                consecutiveViolations = 0
                return FilterResult.Rejected(RejectReason.TOO_FAST, skippedMeters = distance)
            }
            return FilterResult.Rejected(RejectReason.TOO_FAST)
        }
        consecutiveViolations = 0

        if (distance < config.minMovementMeters) return FilterResult.Stationary

        // 비정상 구간 직후의 첫 좌표는 거리를 더하지 않고 새 선의 시작점으로만 쓴다(보수적으로 판정).
        return accept(sample, if (pendingNewSegment) 0.0 else distance)
    }

    private fun accept(sample: LocationSample, distance: Double): FilterResult.Accepted {
        val newSegment = pendingNewSegment
        anchor = sample
        pendingNewSegment = false
        consecutiveViolations = 0
        return FilterResult.Accepted(distanceMeters = distance, startsNewSegment = newSegment)
    }
}
