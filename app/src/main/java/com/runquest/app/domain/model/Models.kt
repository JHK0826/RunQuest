package com.runquest.app.domain.model

/** 위도/경도 좌표. 안드로이드/지도 라이브러리에 의존하지 않는 순수 도메인 모델. */
data class LatLng(val latitude: Double, val longitude: Double)

/**
 * GPS 로부터 받은 위치 샘플 1개.
 *
 * @param timestampMillis 단조 증가 시계 기준 시각(ms). 서비스에서는 Location.elapsedRealtimeNanos 를 사용한다.
 * @param accuracyMeters 수평 정확도(68% 신뢰 반경, m). 값이 작을수록 정확하다.
 * @param speedMps 기기가 보고한 속도(m/s). 없으면 null.
 * @param isMock 모의 위치(가짜 GPS 앱, 에뮬레이터) 여부.
 */
data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val accuracyMeters: Float,
    val speedMps: Float? = null,
    val isMock: Boolean = false,
) {
    val latLng: LatLng get() = LatLng(latitude, longitude)
}

/** 저장된 러닝 1회의 요약. */
data class RunSummary(
    val id: Long,
    /** 시작 시각 (epoch ms, 벽시계) */
    val startedAt: Long,
    /** 종료 시각 (epoch ms, 벽시계) */
    val endedAt: Long,
    val distanceMeters: Double,
    /** 일시정지 시간을 제외한 실제 운동 시간 */
    val activeMillis: Long,
    val xpEarned: Int,
    /** 소모 칼로리. 신체 정보 입력 전 기록은 0. */
    val caloriesKcal: Double = 0.0,
) {
    /** 평균 페이스 (초/km). 거리가 0이면 null. */
    val paceSecPerKm: Double? get() = Pace.secPerKm(distanceMeters, activeMillis)
}

object Pace {
    fun secPerKm(distanceMeters: Double, activeMillis: Long): Double? {
        if (distanceMeters <= 0.0 || activeMillis <= 0L) return null
        return (activeMillis / 1000.0) / (distanceMeters / 1000.0)
    }
}
