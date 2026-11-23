package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import com.runquest.app.domain.model.Pace
import kotlin.math.floor

enum class TrackingStatus { IDLE, RUNNING, PAUSED }

/** 화면과 알림에 보여줄 현재 러닝 상태 스냅샷 (불변). */
data class TrackingState(
    val status: TrackingStatus = TrackingStatus.IDLE,
    /** 시작 시각 (epoch ms, 벽시계) */
    val startedAtWallClock: Long? = null,
    /** 경로. 일시정지·비정상 구간마다 끊어져 여러 구간으로 나뉜다. */
    val segments: List<List<LatLng>> = emptyList(),
    val distanceMeters: Double = 0.0,
    val activeMillis: Long = 0L,
    val lastLocation: LatLng? = null,
    val lastAccuracyMeters: Float? = null,
    /** 필터에 의해 버려진 좌표 수 */
    val rejectedPoints: Int = 0,
    /** 비정상 속도(차량·자전거 의심)로 판정되어 제외된 거리 */
    val flaggedDistanceMeters: Double = 0.0,
    /** 가장 최근 좌표가 정확도 문제로 거부되었는지 (GPS 신호 약함 표시용) */
    val weakSignal: Boolean = false,
    /** 이번 러닝에서 떨어진 골드·아이템 (순서대로) */
    val drops: List<Drop> = emptyList(),
) {
    val paceSecPerKm: Double? get() = Pace.secPerKm(distanceMeters, activeMillis)
    val goldCollected: Int get() = drops.filterIsInstance<Drop.Gold>().sumOf { it.amount }
    val itemsCollected: Int get() = drops.count { it is Drop.NewItem }
    val isActive: Boolean get() = status != TrackingStatus.IDLE
}

/** 종료된 러닝의 결과 — 저장소로 넘겨 DB 에 기록한다. */
data class CompletedRun(
    val startedAt: Long,
    val endedAt: Long,
    val distanceMeters: Double,
    val activeMillis: Long,
    val segments: List<List<LatLng>>,
    val rejectedPoints: Int,
    val flaggedDistanceMeters: Double,
    val drops: List<Drop> = emptyList(),
)

/**
 * 러닝 1회의 시작·일시정지·재개·종료와 거리/시간 누적을 담당하는 순수 상태 머신.
 *
 * 시간 인자는 모두 단조 증가 시계(SystemClock.elapsedRealtime)를 사용한다.
 * 스레드 안전하지 않으므로 호출 측(TrackingManager)에서 동기화한다.
 */
class TrackingSession(
    private val filterConfig: FilterConfig = FilterConfig(),
    private val lootRoller: LootRoller = LootRoller { null },
) {

    private var filter = LocationFilter(filterConfig)
    private var state = TrackingState()
    private var accumulatedMillis = 0L
    private var resumedAtElapsed = 0L
    private var playerLevel = 1

    fun snapshot(): TrackingState = state

    /** @param level 드롭 아이템·골드량 계산에 쓰는 현재 캐릭터 레벨 */
    fun start(nowElapsed: Long, nowWallClock: Long, level: Int = 1) {
        if (state.status != TrackingStatus.IDLE) return
        playerLevel = level
        filter = LocationFilter(filterConfig)
        accumulatedMillis = 0L
        resumedAtElapsed = nowElapsed
        state = TrackingState(status = TrackingStatus.RUNNING, startedAtWallClock = nowWallClock)
    }

    fun pause(nowElapsed: Long) {
        if (state.status != TrackingStatus.RUNNING) return
        accumulatedMillis += nowElapsed - resumedAtElapsed
        state = state.copy(status = TrackingStatus.PAUSED, activeMillis = accumulatedMillis)
    }

    fun resume(nowElapsed: Long) {
        if (state.status != TrackingStatus.PAUSED) return
        resumedAtElapsed = nowElapsed
        filter.startNewSegment() // 쉬는 동안 걸어간 거리는 인정하지 않는다
        state = state.copy(status = TrackingStatus.RUNNING)
    }

    /** 1초마다 호출하여 경과 시간을 갱신한다. */
    fun tick(nowElapsed: Long) {
        if (state.status != TrackingStatus.RUNNING) return
        state = state.copy(activeMillis = accumulatedMillis + (nowElapsed - resumedAtElapsed))
    }

    fun onLocation(sample: LocationSample) {
        // 대기·일시정지 중에도 현재 위치 표시는 갱신한다.
        if (state.status != TrackingStatus.RUNNING) {
            if (sample.accuracyMeters <= filterConfig.maxAccuracyMeters) {
                state = state.copy(lastLocation = sample.latLng, lastAccuracyMeters = sample.accuracyMeters)
            }
            return
        }

        state = when (val result = filter.process(sample)) {
            is FilterResult.Accepted -> {
                val segments = if (result.startsNewSegment || state.segments.isEmpty()) {
                    state.segments + listOf(listOf(sample.latLng))
                } else {
                    state.segments.dropLast(1) + listOf(state.segments.last() + sample.latLng)
                }
                val newDistance = state.distanceMeters + result.distanceMeters
                state.copy(
                    segments = segments,
                    distanceMeters = newDistance,
                    drops = state.drops + rollDrops(state.distanceMeters, newDistance),
                    lastLocation = sample.latLng,
                    lastAccuracyMeters = sample.accuracyMeters,
                    weakSignal = false,
                )
            }
            FilterResult.Stationary -> state.copy(
                lastAccuracyMeters = sample.accuracyMeters,
                weakSignal = false,
            )
            is FilterResult.Rejected -> state.copy(
                rejectedPoints = state.rejectedPoints + 1,
                flaggedDistanceMeters = state.flaggedDistanceMeters + result.skippedMeters,
                weakSignal = result.reason == RejectReason.LOW_ACCURACY,
                lastAccuracyMeters = sample.accuracyMeters,
            )
        }
    }

    /** 유효 거리가 500m 경계를 넘을 때마다 1회씩 추첨한다. */
    private fun rollDrops(before: Double, after: Double): List<Drop> {
        val crossed = floor(after / LootConfig.INTERVAL_METERS).toInt() - floor(before / LootConfig.INTERVAL_METERS).toInt()
        if (crossed <= 0) return emptyList()
        return (1..crossed).mapNotNull { lootRoller.roll(playerLevel) }
    }

    /** 러닝을 종료하고 결과를 반환한다. 진행 중인 러닝이 없으면 null. 호출 후 IDLE 상태로 돌아간다. */
    fun finish(nowElapsed: Long, nowWallClock: Long): CompletedRun? {
        if (state.status == TrackingStatus.IDLE) return null
        if (state.status == TrackingStatus.RUNNING) accumulatedMillis += nowElapsed - resumedAtElapsed
        val result = CompletedRun(
            startedAt = state.startedAtWallClock ?: nowWallClock,
            endedAt = nowWallClock,
            distanceMeters = state.distanceMeters,
            activeMillis = accumulatedMillis,
            segments = state.segments,
            rejectedPoints = state.rejectedPoints,
            flaggedDistanceMeters = state.flaggedDistanceMeters,
            drops = state.drops,
        )
        state = TrackingState(lastLocation = state.lastLocation, lastAccuracyMeters = state.lastAccuracyMeters)
        accumulatedMillis = 0L
        return result
    }
}
