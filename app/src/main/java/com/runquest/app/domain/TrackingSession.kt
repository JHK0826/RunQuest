package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import com.runquest.app.domain.model.Pace
import kotlin.math.floor
import kotlin.math.max

enum class TrackingStatus { IDLE, RUNNING, PAUSED }

/** 1km 구간 기록. 마지막(부분) 구간은 1km 보다 짧을 수 있다. [index] 는 0 부터. */
data class Split(val index: Int, val distanceMeters: Double, val durationMillis: Long) {
    val paceSecPerKm: Double? get() = Pace.secPerKm(distanceMeters, durationMillis)

    /**
     * 사람이 달릴 수 있는 빠르기인지 (속도 필터 한계 [FilterConfig.MAX_RUN_SPEED_MPS] 이하, 1km 기준 2'34" 이상).
     * v0.6.1 까지는 GPS 신호가 끊긴 동안 운동 시간만 빠져 이보다 빠른 구간이 생길 수 있었다. 그런 구간은 최고 기록에서 뺀다.
     */
    val isPlausible: Boolean get() = durationMillis > 0 && distanceMeters * 1000.0 / durationMillis <= FilterConfig.MAX_RUN_SPEED_MPS
}

/** 러닝 중 바꿀 수 있는 추적 설정 (설정 화면) */
data class TrackingConfig(
    /** 멈추면 자동으로 일시정지하고, 다시 움직이면 재개한다. */
    val autoPause: Boolean = true,
    /** 이만큼 움직임이 없으면 자동 일시정지 */
    val autoPauseAfterMillis: Long = 10_000,
    /** 기기 보고 속도가 이 이상이면 움직이는 중으로 본다 */
    val movingSpeedMps: Double = 0.8,
    /** 자동 일시정지 중 이 거리 이상 움직이면 재개 (GPS 흔들림으로 재개되지 않게) */
    val resumeDistanceMeters: Double = 8.0,
    /** 자동 일시정지 중 기기 보고 속도가 이 이상이면 재개 */
    val resumeSpeedMps: Double = 1.0,
    /** 걸음 센서로 걸음 없는 이동(자전거 등)을 걸러낸다 */
    val cadenceCheck: Boolean = true,
)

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
    /** 이번 러닝에서 떨어진 골드·아이템·알 (순서대로, 거점 보상 포함) */
    val drops: List<Drop> = emptyList(),
    /** [drops] 중 거점 보상을 뺀 것 (달리면서 주운 골드·상자). 드롭 배너용 */
    val nonStopDrops: List<Drop> = emptyList(),
    /** 이번 러닝에 방문한 거점 (순서대로) */
    val stopVisits: List<StopVisit> = emptyList(),
    /** 완료된 1km 구간 */
    val splits: List<Split> = emptyList(),
    /** PAUSED 가 자동 일시정지인지 */
    val autoPaused: Boolean = false,
    /** 앱이 강제 종료된 뒤(또는 저장 실패 후) 복원된 러닝 (재개하기 전까지 true) */
    val recovered: Boolean = false,
    /** [recovered] 가 종료 후 기록 저장에 실패해 되돌린 것인지 (false 면 앱 강제 종료) */
    val saveFailed: Boolean = false,
    /** 이번 러닝 걸음 수. 걸음 센서가 없으면 null. */
    val steps: Int? = null,
    /** 걸음 없이 이동한 것으로 판정되어 제외된 거리 */
    val noStepFlaggedMeters: Double = 0.0,
    /** 시작할 때 고른 목표 (없으면 null) */
    val goal: RunGoal? = null,
) {
    val paceSecPerKm: Double? get() = Pace.secPerKm(distanceMeters, activeMillis)

    /** 목표 진행률 (1.0 = 달성). 목표가 없으면 null. */
    val goalProgress: Double? get() = goal?.progress(distanceMeters, activeMillis)
    val goldCollected: Int get() = drops.filterIsInstance<Drop.Gold>().sumOf { it.amount }
    val itemsCollected: Int get() = drops.count { it is Drop.NewItem }
    val eggsCollected: Int get() = drops.count { it is Drop.Egg }
    val isActive: Boolean get() = status != TrackingStatus.IDLE

    /** 평균 케이던스(걸음/분). 1분 이상 달린 뒤부터 계산한다. */
    val cadenceSpm: Double? get() = steps?.takeIf { activeMillis >= 60_000 }?.let { it / (activeMillis / 60_000.0) }
}

/** 종료된 러닝의 결과 — 저장소로 넘겨 DB 에 기록한다. */
data class CompletedRun(
    val startedAt: Long,
    val endedAt: Long,
    val distanceMeters: Double,
    val activeMillis: Long,
    val segments: List<List<LatLng>>,
    val rejectedPoints: Int,
    /** 비정상 속도 구간 + 걸음 없는 이동으로 제외된 거리 */
    val flaggedDistanceMeters: Double,
    val drops: List<Drop> = emptyList(),
    /** 1km 구간 (마지막 부분 구간 포함) */
    val splits: List<Split> = emptyList(),
    val steps: Int? = null,
    val goal: RunGoal? = null,
    /** 방문한 거점 (거점 보상도 [drops] 에 들어 있다) */
    val stopVisits: List<StopVisit> = emptyList(),
) {
    val goalProgress: Double? get() = goal?.progress(distanceMeters, activeMillis)
}

/**
 * 드롭과, 그 드롭이 나온 거리 지점. 거리가 차감되면 그 지점 이후의 드롭도 취소한다.
 * 거점 보상이면 [stopId] 가 있다 (이번 러닝에 방문한 거점은 이 기록으로 판단하므로, 취소되면 다시 방문할 수 있다).
 */
data class LootRecord(val drop: Drop, val atDistanceMeters: Double, val stopId: String? = null)

/** 강제 종료에 대비해 저장하는 진행 중 러닝 상태. 복원하면 항상 일시정지 상태가 된다. */
data class SessionCheckpoint(
    val startedAtWallClock: Long,
    val activeMillis: Long,
    val distanceMeters: Double,
    val segments: List<List<LatLng>>,
    val rejectedPoints: Int,
    val flaggedDistanceMeters: Double,
    val noStepFlaggedMeters: Double,
    val loot: List<LootRecord>,
    val splits: List<Split>,
    val playerLevel: Int,
    val steps: Int?,
    val goal: RunGoal? = null,
)

/**
 * 러닝 1회의 시작·일시정지·재개·종료와 거리/시간·구간·전리품 누적을 담당하는 순수 상태 머신.
 *
 * 시간 인자와 좌표 시각은 모두 단조 증가 시계(SystemClock.elapsedRealtime)를 사용한다.
 * 스레드 안전하지 않으므로 호출 측(TrackingManager)에서 동기화한다.
 */
class TrackingSession(
    private val filterConfig: FilterConfig = FilterConfig(),
    private val lootRoller: LootRoller = LootRoller { null },
    config: TrackingConfig = TrackingConfig(),
    private val stopRewardRoller: StopRewardRoller = RandomStopRewardRoller(),
) {
    /** 러닝 중에도 바꿀 수 있다 (설정 화면). */
    var config: TrackingConfig = config

    private var filter = LocationFilter(filterConfig)
    private var state = TrackingState()
    private var accumulatedMillis = 0L
    private var resumedAtElapsed = 0L
    private var playerLevel = 1
    private val loot = ArrayList<LootRecord>()
    private val splits = ArrayList<Split>()

    /** 주변 거점과, 오늘 이미 보상을 받은 거점 ID ([setStops]) */
    private var stops: List<StopPoint> = emptyList()
    private var visitedToday: Set<String> = emptySet()

    /** 거점 정보 (방문 기록에 이름을 붙이는 데 쓴다). 지금 주변 거점 + 이번 러닝에 방문한 거점만 남긴다. */
    private val stopInfo = HashMap<String, StopPoint>()

    /** 직전에 통과한 좌표 시점의 운동 시간 (구간 시간 보간용) */
    private var lastPointActive = 0L

    /** 마지막으로 움직인 시각 (자동 일시정지 판단용) */
    private var lastMovementElapsed = 0L

    /** 마지막으로 받은 정확한 좌표 (정확도 기준 통과). 신호가 약하거나 끊기면 갱신되지 않는다. */
    private var lastGoodFix: LocationSample? = null

    private val cadence = CadenceGuard()
    private var stepCounterLast: Long? = null
    private var steps: Int? = null

    fun snapshot(): TrackingState = state

    /**
     * 주변 거점 목록을 바꾼다 (거점을 불러오거나 오늘 방문 기록이 바뀔 때). 러닝 중에도 바꿀 수 있다.
     * @param visitedToday 오늘 이미 보상을 받은 거점 ID (이번 러닝에 받은 거점은 따로 기억한다)
     */
    fun setStops(stops: List<StopPoint>, visitedToday: Set<String>) {
        this.stops = stops
        this.visitedToday = visitedToday
        val visitedNow = loot.mapNotNullTo(HashSet()) { it.stopId }
        stopInfo.keys.retainAll(visitedNow)
        stops.forEach { stopInfo[it.id] = it }
        if (visitedNow.isNotEmpty()) state = state.copy(stopVisits = stopVisits()) // 복원 직후라면 이름이 붙는다
    }

    /**
     * @param level 드롭 아이템·골드량 계산에 쓰는 현재 캐릭터 레벨
     * @param goal 이번 러닝의 목표 (없으면 null)
     */
    fun start(nowElapsed: Long, nowWallClock: Long, level: Int = 1, goal: RunGoal? = null) {
        if (state.status != TrackingStatus.IDLE) return
        playerLevel = level
        filter = LocationFilter(filterConfig)
        accumulatedMillis = 0L
        resumedAtElapsed = nowElapsed
        lastMovementElapsed = nowElapsed
        lastPointActive = 0L
        loot.clear()
        splits.clear()
        steps = null
        stepCounterLast = null
        cadence.reset(0L)
        state = TrackingState(
            status = TrackingStatus.RUNNING,
            startedAtWallClock = nowWallClock,
            lastLocation = state.lastLocation,
            lastAccuracyMeters = state.lastAccuracyMeters,
            goal = goal,
        )
    }

    /** 수동 일시정지. 자동 일시정지 중이면 수동으로 바꾼다(자동 재개하지 않음). */
    fun pause(nowElapsed: Long) {
        when {
            state.status == TrackingStatus.RUNNING -> {
                accumulatedMillis += (nowElapsed - resumedAtElapsed).coerceAtLeast(0)
                state = state.copy(status = TrackingStatus.PAUSED, activeMillis = accumulatedMillis, autoPaused = false)
            }
            state.status == TrackingStatus.PAUSED && state.autoPaused -> state = state.copy(autoPaused = false)
        }
    }

    fun resume(nowElapsed: Long) {
        if (state.status != TrackingStatus.PAUSED) return
        // 수동 일시정지 동안 이동한 거리는 인정하지 않는다. 자동 일시정지는 멈춰 있던 것이므로 경로를 잇는다.
        if (!state.autoPaused) filter.startNewSegment()
        beginRunning(nowElapsed)
        state = state.copy(status = TrackingStatus.RUNNING, autoPaused = false, recovered = false, saveFailed = false)
    }

    private fun beginRunning(fromElapsed: Long) {
        resumedAtElapsed = fromElapsed
        lastMovementElapsed = fromElapsed
        lastPointActive = accumulatedMillis
        cadence.reset(accumulatedMillis)
    }

    private fun activeAt(elapsed: Long): Long = accumulatedMillis + (elapsed - resumedAtElapsed).coerceAtLeast(0)

    /** 1초마다 호출하여 경과 시간을 갱신하고 자동 일시정지·걸음 검사를 한다. */
    fun tick(nowElapsed: Long) {
        if (state.status != TrackingStatus.RUNNING) return
        // 멈췄는지는 정확한 좌표가 들어와야 알 수 있다. 신호가 약하거나 끊긴 동안은 계속 달리는 것으로 보고 시간을 센다.
        // 그사이 멈춰 있었던 것은 신호가 돌아온 뒤(이 자동 일시정지, excludeIdleGap)나 종료할 때(activeUntil) 거슬러 올라가 뺀다.
        // (v0.6.1 까지는 끊긴 동안 일시정지되어 시간만 빠지고, 신호가 돌아오면 그사이 거리는 더해져 구간이 비현실적으로 빨라졌다)
        if (config.autoPause && nowElapsed - lastMovementElapsed >= config.autoPauseAfterMillis && hasFreshFix(nowElapsed)) {
            autoPause()
            return
        }
        val active = activeAt(nowElapsed)
        state = state.copy(activeMillis = active)
        val flagged = cadence.evaluate(active, enabled = config.cadenceCheck && steps != null)
        if (flagged > 0) subtractDistance(flagged)
    }

    /** 마지막으로 움직인 시각으로 거슬러 올라가 일시정지한다 (멈춰 기다린 시간은 운동 시간에서 뺀다). */
    private fun autoPause() {
        val pausedAt = lastMovementElapsed.coerceAtLeast(resumedAtElapsed)
        accumulatedMillis += pausedAt - resumedAtElapsed
        state = state.copy(status = TrackingStatus.PAUSED, autoPaused = true, activeMillis = accumulatedMillis)
    }

    /**
     * [nowElapsed] 까지의 운동 시간. 자동 일시정지가 켜져 있고 움직임이 확인되지 않은 채 [TrackingConfig.autoPauseAfterMillis] 이상 지났으면
     * (정확한 좌표가 없어 자동 일시정지하지 못한 채 멈춰 있었음, 예: 신호가 안 잡히는 건물 안에서 종료) 마지막으로 움직인 시각까지만 센다.
     */
    private fun activeUntil(nowElapsed: Long): Long {
        val since = lastMovementElapsed.coerceAtLeast(resumedAtElapsed)
        return if (config.autoPause && nowElapsed - since >= config.autoPauseAfterMillis) activeAt(since) else activeAt(nowElapsed)
    }

    /**
     * 움직임이 확인되지 않은 채 [TrackingConfig.autoPauseAfterMillis] 이상 지난 뒤(정확한 좌표가 없어 자동 일시정지하지 못한 동안)
     * 움직인 좌표가 들어오면, 그사이 움직인 거리로 보아 대부분 멈춰 있었을 때(예: 신호가 안 잡히는 건물 안에 머물다 나옴)
     * 멈춰 있던 시간을 거슬러 올라가 운동 시간에서 뺀다. 계속 움직였다면(신호가 약한 곳을 달림) 그대로 둔다.
     */
    private fun excludeIdleGap(nowElapsed: Long, movedMeters: Double) {
        if (!config.autoPause) return
        val since = lastMovementElapsed.coerceAtLeast(resumedAtElapsed)
        val gap = nowElapsed - since
        if (gap < config.autoPauseAfterMillis) return
        val idle = gap - movingMillisDuringGap(movedMeters, gap, activeAt(since))
        if (idle < config.autoPauseAfterMillis) return
        accumulatedMillis = activeAt(since)
        resumedAtElapsed = since + idle
        cadence.reset(accumulatedMillis) // 운동 시간이 줄었으므로 걸음 검사 창도 새로 연다
    }

    /**
     * 신호가 끊긴 [gapMillis] 동안 [meters] 를 움직였을 때 운동 시간으로 인정할 시간.
     * 끊긴 동안의 평균 속도가 움직이는 중으로 볼 만하면([TrackingConfig.movingSpeedMps] 이상) 끊긴 시간 전체를,
     * 아니면 대부분 멈춰 있었던 것으로 보고 그 거리를 이번 러닝 평균 속도로 간 시간만 인정한다.
     * @param activeMillis 끊기기 전까지의 운동 시간 (평균 속도 계산용)
     */
    private fun movingMillisDuringGap(meters: Double, gapMillis: Long, activeMillis: Long): Long {
        if (gapMillis <= 0 || meters <= 0) return 0
        if (meters / (gapMillis / 1000.0) >= config.movingSpeedMps) return gapMillis
        val average = if (activeMillis >= 60_000 && state.distanceMeters >= 200) state.distanceMeters / (activeMillis / 1000.0) else DEFAULT_SPEED_MPS
        val speed = average.coerceIn(config.movingSpeedMps, filterConfig.maxSpeedMps)
        return (meters / speed * 1000).toLong().coerceIn(0, gapMillis)
    }

    private fun hasFreshFix(nowElapsed: Long): Boolean =
        lastGoodFix?.let { nowElapsed - it.timestampMillis <= FRESH_FIX_MILLIS } ?: false

    private fun isGoodFix(sample: LocationSample): Boolean =
        sample.accuracyMeters <= filterConfig.maxAccuracyMeters && (!sample.isMock || filterConfig.allowMock)

    fun onLocation(sample: LocationSample) {
        val previousGoodFix = lastGoodFix
        if (isGoodFix(sample) && sample.timestampMillis >= (previousGoodFix?.timestampMillis ?: Long.MIN_VALUE)) lastGoodFix = sample
        when {
            state.status == TrackingStatus.RUNNING -> processRunning(sample)
            state.status == TrackingStatus.PAUSED && state.autoPaused -> processAutoPaused(sample, previousGoodFix)
            // 대기·수동 일시정지 중에도 현재 위치 표시는 갱신한다.
            sample.accuracyMeters <= filterConfig.maxAccuracyMeters ->
                state = state.copy(lastLocation = sample.latLng, lastAccuracyMeters = sample.accuracyMeters)
        }
    }

    private fun processRunning(sample: LocationSample) {
        when (val result = filter.process(sample)) {
            is FilterResult.Accepted -> {
                excludeIdleGap(sample.timestampMillis, result.distanceMeters)
                lastMovementElapsed = sample.timestampMillis
                applyAccepted(sample, result)
            }
            FilterResult.Stationary -> {
                if ((sample.speedMps ?: 0f) >= config.movingSpeedMps) lastMovementElapsed = sample.timestampMillis
                state = state.copy(lastAccuracyMeters = sample.accuracyMeters, weakSignal = false)
            }
            is FilterResult.Rejected -> applyRejected(sample, result)
        }
    }

    private fun processAutoPaused(sample: LocationSample, previousGoodFix: LocationSample?) {
        val result = filter.process(sample)
        val movedFar = result is FilterResult.Accepted &&
            result.distanceMeters >= max(config.resumeDistanceMeters, sample.accuracyMeters.toDouble())
        val movingFast = result !is FilterResult.Rejected && (sample.speedMps ?: 0f) >= config.resumeSpeedMps
        if (!movedFar && !movingFast) {
            if (result is FilterResult.Rejected) applyRejected(sample, result)
            else state = state.copy(lastAccuracyMeters = sample.accuracyMeters, weakSignal = false)
            return
        }
        val accepted = result as? FilterResult.Accepted
        if (accepted != null && accepted.distanceMeters > 0 && previousGoodFix != null) {
            val gapMillis = sample.timestampMillis - previousGoodFix.timestampMillis
            val jump = GeoUtils.distanceMeters(previousGoodFix.latitude, previousGoodFix.longitude, sample.latitude, sample.longitude)
            if (gapMillis > 0 && jump / (gapMillis / 1000.0) > filterConfig.maxSpeedMps) {
                // 직전 좌표에서 사람이 달릴 수 없는 빠르기로 튀었다(좌표 튐). 재개하지 않고 그 이동은 거리에서 뺀다.
                // 튄 좌표는 다음 재개 판단의 기준으로도 쓰지 않는다.
                lastGoodFix = previousGoodFix
                filter.startNewSegment()
                state = state.copy(
                    rejectedPoints = state.rejectedPoints + 1,
                    flaggedDistanceMeters = state.flaggedDistanceMeters + accepted.distanceMeters,
                    lastAccuracyMeters = sample.accuracyMeters,
                    weakSignal = false,
                )
                return
            }
        }
        // 자동 재개: 움직이기 시작한 시각부터 다시 운동 시간으로 센다. 보통은 멈춰 있던 것이 마지막으로 확인된
        // 직전의 정확한 좌표 시각이고, 그사이 신호가 끊겼다면 끊긴 동안 움직인 거리로 어림한다.
        val stillAt = if (previousGoodFix != null && lastMovementElapsed <= sample.timestampMillis) {
            previousGoodFix.timestampMillis.coerceIn(lastMovementElapsed, sample.timestampMillis)
        } else {
            sample.timestampMillis
        }
        val gap = sample.timestampMillis - stillAt
        val moving = if (gap <= FRESH_FIX_MILLIS) gap else movingMillisDuringGap(accepted?.distanceMeters ?: 0.0, gap, accumulatedMillis)
        resumeRunning(sample, sample.timestampMillis - moving, accepted)
    }

    private fun resumeRunning(sample: LocationSample, resumeAt: Long, accepted: FilterResult.Accepted?) {
        beginRunning(resumeAt)
        lastMovementElapsed = sample.timestampMillis
        state = state.copy(status = TrackingStatus.RUNNING, autoPaused = false)
        if (accepted != null) applyAccepted(sample, accepted)
        else state = state.copy(lastAccuracyMeters = sample.accuracyMeters, weakSignal = false)
    }

    private fun applyAccepted(sample: LocationSample, result: FilterResult.Accepted) {
        // 경로에는 필터가 다듬은 좌표를 넣는다 (GPS 흔들림으로 지그재그가 되지 않게)
        val segments = if (result.startsNewSegment || state.segments.isEmpty()) {
            state.segments + listOf(listOf(result.position))
        } else {
            state.segments.dropLast(1) + listOf(state.segments.last() + result.position)
        }
        val before = state.distanceMeters
        val after = before + result.distanceMeters
        val activeNow = activeAt(sample.timestampMillis)
        recordSplits(before, after, lastPointActive, activeNow)
        lastPointActive = activeNow
        rollDrops(before, after)
        visitStops(result.position, after)
        cadence.onDistance(result.distanceMeters)
        state = state.copy(
            segments = segments,
            distanceMeters = after,
            drops = loot.map { it.drop },
            nonStopDrops = nonStopDrops(),
            stopVisits = stopVisits(),
            splits = splits.toList(),
            lastLocation = result.position,
            lastAccuracyMeters = sample.accuracyMeters,
            weakSignal = false,
        )
    }

    private fun applyRejected(sample: LocationSample, result: FilterResult.Rejected) {
        state = state.copy(
            rejectedPoints = state.rejectedPoints + 1,
            flaggedDistanceMeters = state.flaggedDistanceMeters + result.skippedMeters,
            weakSignal = result.reason == RejectReason.LOW_ACCURACY,
            lastAccuracyMeters = sample.accuracyMeters,
        )
    }

    /** 거리가 1km 경계를 넘으면, 직전·현재 좌표 사이를 선형 보간해 경계를 지난 시각으로 구간 시간을 정한다. */
    private fun recordSplits(before: Double, after: Double, activeBefore: Long, activeAfter: Long) {
        if (after <= before) return
        var km = splits.size + 1
        while (km * SPLIT_METERS <= after) {
            val fraction = ((km * SPLIT_METERS - before) / (after - before)).coerceIn(0.0, 1.0)
            val crossedAt = activeBefore + ((activeAfter - activeBefore) * fraction).toLong()
            val markAt = splits.sumOf { it.durationMillis }
            splits += Split(km - 1, SPLIT_METERS, (crossedAt - markAt).coerceAtLeast(0))
            km++
        }
    }

    /** 유효 거리가 500m 경계를 넘을 때마다 1회씩 추첨한다. */
    private fun rollDrops(before: Double, after: Double) {
        val first = floor(before / LootConfig.INTERVAL_METERS).toInt() + 1
        val last = floor(after / LootConfig.INTERVAL_METERS).toInt()
        for (mark in first..last) {
            lootRoller.roll(playerLevel)?.let { loot += LootRecord(it, mark * LootConfig.INTERVAL_METERS) }
        }
    }

    /**
     * [position] 이 반경 안에 든 거점의 보상을 받는다: 골드(확정)와 알(확률)을 그 거리 지점의 전리품으로 넣는다.
     * 오늘 이미 받은 거점과 이번 러닝에 받은 거점은 건너뛴다.
     */
    private fun visitStops(position: LatLng, atDistance: Double) {
        if (stops.isEmpty()) return
        val visited = loot.mapNotNullTo(HashSet()) { it.stopId }
        for (stop in stops) {
            if (stop.id in visitedToday || stop.id in visited || !stop.contains(position)) continue
            val reward = stopRewardRoller.roll(playerLevel)
            loot += LootRecord(Drop.Gold(reward.gold), atDistance, stop.id)
            reward.egg?.let { loot += LootRecord(Drop.Egg(it), atDistance, stop.id) }
            visited += stop.id
        }
    }

    /** 전리품에서 거점 방문 기록을 만든다 (거점마다 한 줄, 방문 순서대로) */
    private fun stopVisits(): List<StopVisit> =
        loot.filter { it.stopId != null }.groupBy { it.stopId!! }.map { (id, records) ->
            val info = stopInfo[id]
            StopVisit(
                stopId = id,
                name = info?.name ?: "거점",
                kind = info?.kind,
                gold = records.sumOf { (it.drop as? Drop.Gold)?.amount ?: 0 },
                egg = records.firstNotNullOfOrNull { (it.drop as? Drop.Egg)?.rarity },
                atDistanceMeters = records.first().atDistanceMeters,
            )
        }

    private fun nonStopDrops(): List<Drop> = loot.filter { it.stopId == null }.map { it.drop }

    /** 걸음 없는 이동으로 판정된 거리를 빼고, 그 지점 이후의 구간·드롭을 취소한다. */
    private fun subtractDistance(meters: Double) {
        val newDistance = (state.distanceMeters - meters).coerceAtLeast(0.0)
        splits.removeAll { (it.index + 1) * SPLIT_METERS > newDistance }
        loot.removeAll { it.atDistanceMeters > newDistance }
        state = state.copy(
            distanceMeters = newDistance,
            noStepFlaggedMeters = state.noStepFlaggedMeters + (state.distanceMeters - newDistance),
            splits = splits.toList(),
            drops = loot.map { it.drop },
            nonStopDrops = nonStopDrops(),
            stopVisits = stopVisits(),
        )
    }

    /**
     * 걸음 센서의 누적 값(부팅 이후 걸음 수)을 받는다.
     * 첫 값은 기준점으로만 쓰고, 이후 늘어난 만큼을 달리는 중에만 더한다.
     */
    fun onSteps(counter: Long) {
        if (state.status == TrackingStatus.IDLE) return
        val last = stepCounterLast
        stepCounterLast = counter
        if (steps == null) steps = 0
        if (last == null || counter < last) {
            state = state.copy(steps = steps) // 기준점 (또는 재부팅으로 초기화된 경우)
            return
        }
        val delta = (counter - last).toInt()
        if (state.status == TrackingStatus.RUNNING && delta > 0) {
            steps = (steps ?: 0) + delta
            cadence.onSteps(delta)
            state = state.copy(steps = steps)
        }
    }

    fun checkpoint(nowElapsed: Long): SessionCheckpoint? {
        if (state.status == TrackingStatus.IDLE) return null
        val active = if (state.status == TrackingStatus.RUNNING) activeUntil(nowElapsed) else accumulatedMillis
        return SessionCheckpoint(
            startedAtWallClock = state.startedAtWallClock ?: 0L,
            activeMillis = active,
            distanceMeters = state.distanceMeters,
            segments = state.segments,
            rejectedPoints = state.rejectedPoints,
            flaggedDistanceMeters = state.flaggedDistanceMeters,
            noStepFlaggedMeters = state.noStepFlaggedMeters,
            loot = loot.toList(),
            splits = splits.toList(),
            playerLevel = playerLevel,
            steps = steps,
            goal = state.goal,
        )
    }

    /**
     * 체크포인트로 복원한다. 항상 일시정지 상태가 되고, 재개하면 새 경로 구간으로 시작한다.
     * @param afterSaveFailure 종료했지만 기록 저장에 실패해 되돌리는 경우
     */
    fun restore(cp: SessionCheckpoint, afterSaveFailure: Boolean = false) {
        if (state.status != TrackingStatus.IDLE) return
        filter = LocationFilter(filterConfig)
        accumulatedMillis = cp.activeMillis
        playerLevel = cp.playerLevel
        loot.clear(); loot += cp.loot
        splits.clear(); splits += cp.splits
        steps = cp.steps
        stepCounterLast = null
        lastPointActive = cp.activeMillis
        cadence.reset(cp.activeMillis)
        state = TrackingState(
            status = TrackingStatus.PAUSED,
            startedAtWallClock = cp.startedAtWallClock,
            segments = cp.segments,
            distanceMeters = cp.distanceMeters,
            activeMillis = cp.activeMillis,
            lastLocation = cp.segments.lastOrNull()?.lastOrNull(),
            rejectedPoints = cp.rejectedPoints,
            flaggedDistanceMeters = cp.flaggedDistanceMeters,
            drops = cp.loot.map { it.drop },
            nonStopDrops = nonStopDrops(),
            stopVisits = stopVisits(),
            splits = cp.splits,
            recovered = true,
            saveFailed = afterSaveFailure,
            steps = cp.steps,
            noStepFlaggedMeters = cp.noStepFlaggedMeters,
            goal = cp.goal,
        )
    }

    /** 러닝을 종료하고 결과를 반환한다. 진행 중인 러닝이 없으면 null. 호출 후 IDLE 상태로 돌아간다. */
    fun finish(nowElapsed: Long, nowWallClock: Long): CompletedRun? {
        if (state.status == TrackingStatus.IDLE) return null
        if (state.status == TrackingStatus.RUNNING) accumulatedMillis = activeUntil(nowElapsed)
        val remainder = state.distanceMeters - splits.size * SPLIT_METERS
        val finalSplits = if (remainder >= 1.0) {
            splits + Split(splits.size, remainder, (accumulatedMillis - splits.sumOf { it.durationMillis }).coerceAtLeast(0))
        } else {
            splits.toList()
        }
        val result = CompletedRun(
            startedAt = state.startedAtWallClock ?: nowWallClock,
            endedAt = nowWallClock,
            distanceMeters = state.distanceMeters,
            activeMillis = accumulatedMillis,
            segments = state.segments,
            rejectedPoints = state.rejectedPoints,
            flaggedDistanceMeters = state.flaggedDistanceMeters + state.noStepFlaggedMeters,
            drops = loot.map { it.drop },
            splits = finalSplits,
            steps = steps,
            goal = state.goal,
            stopVisits = stopVisits(),
        )
        state = TrackingState(lastLocation = state.lastLocation, lastAccuracyMeters = state.lastAccuracyMeters)
        accumulatedMillis = 0L
        loot.clear()
        splits.clear()
        return result
    }

    companion object {
        const val SPLIT_METERS = 1_000.0

        /** 마지막 정확한 좌표가 이보다 오래되면 신호가 약하거나 끊긴 것으로 본다 (좌표는 러닝 중 1초마다 들어온다) */
        const val FRESH_FIX_MILLIS = 5_000L

        /** 기록이 짧아 이번 러닝 평균 속도를 믿기 어려울 때 쓰는 속도 (2.5 m/s ≈ 6'40"/km, 가벼운 달리기) */
        private const val DEFAULT_SPEED_MPS = 2.5
    }
}
