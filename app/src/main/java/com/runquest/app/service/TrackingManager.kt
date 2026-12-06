package com.runquest.app.service

import android.os.SystemClock
import android.util.Log
import com.runquest.app.data.tracking.CheckpointStore
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.FilterConfig
import com.runquest.app.domain.LootRoller
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.SessionCheckpoint
import com.runquest.app.domain.TrackingConfig
import com.runquest.app.domain.TrackingSession
import com.runquest.app.domain.RandomStopRewardRoller
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.StopRewardRoller
import com.runquest.app.domain.TrackingState
import com.runquest.app.domain.TrackingStatus
import com.runquest.app.domain.model.LocationSample
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/** 시간 출처 (테스트에서 바꿀 수 있게) */
interface TrackingClock {
    /** 단조 증가 시계 (SystemClock.elapsedRealtime) */
    fun elapsed(): Long

    /** 벽시계 (epoch ms) */
    fun wall(): Long
}

object SystemTrackingClock : TrackingClock {
    override fun elapsed(): Long = SystemClock.elapsedRealtime()
    override fun wall(): Long = System.currentTimeMillis()
}

/**
 * 앱 전체에서 하나만 존재하는 러닝 상태 보관소.
 * Foreground Service 가 위치·걸음을 넣고, ViewModel 은 [state] 를 구독해 화면을 그린다.
 *
 * [store] 가 있으면 진행 중 상태를 백그라운드에서 저장한다(좌표는 들어올 때마다, 상태는 5초마다,
 * 일시정지·드롭·구간은 즉시). 앱이 강제 종료되면 다음 실행 때 [restoreFromStore] 로 이어서 달릴 수 있다.
 *
 * 종료([finish])해도 체크포인트는 지우지 않는다. 기록 저장(RunRepository.saveRun)이 같은 트랜잭션에서 지우므로,
 * 저장에 실패하거나 저장 중 앱이 죽어도 러닝이 사라지지 않는다. 저장에 실패하면 [restoreUnsaved] 로 되돌린다.
 */
class TrackingManager(
    filterConfig: FilterConfig,
    lootRoller: LootRoller,
    private val store: CheckpointStore? = null,
    private val scope: CoroutineScope? = null,
    private val clock: TrackingClock = SystemTrackingClock,
    stopRewardRoller: StopRewardRoller = RandomStopRewardRoller(),
) {
    private val session = TrackingSession(filterConfig, lootRoller, stopRewardRoller = stopRewardRoller)
    private val _state = MutableStateFlow(session.snapshot())
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    private sealed interface Command {
        data object Save : Command
        /** 종료 직전 상태를 그대로 저장 (종료 후에는 세션이 비어 있으므로 미리 만든 체크포인트를 쓴다) */
        data class SaveFinal(val checkpoint: SessionCheckpoint) : Command
        data object Clear : Command
        data class Flush(val done: CompletableDeferred<Unit>) : Command
    }

    private val commands = Channel<Command>(Channel.UNLIMITED)
    private val saveQueued = AtomicBoolean(false)
    private var savedPoints = 0
    private var lastSaveElapsed = 0L

    init {
        if (store != null && scope != null) {
            scope.launch { for (command in commands) handle(command) }
        }
    }

    private inline fun mutate(block: TrackingSession.() -> Unit) {
        val (before, after) = synchronized(session) {
            val before = session.snapshot()
            session.block()
            before to session.snapshot()
        }
        _state.value = after
        maybePersist(before, after)
    }

    fun start(level: Int, goal: RunGoal? = null) = mutate { start(clock.elapsed(), clock.wall(), level, goal) }
    fun pause() = mutate { pause(clock.elapsed()) }
    fun resume() = mutate { resume(clock.elapsed()) }
    fun tick() = mutate { tick(clock.elapsed()) }
    fun onLocation(sample: LocationSample) = mutate { onLocation(sample) }
    fun onSteps(counter: Long) = mutate { onSteps(counter) }

    fun updateConfig(config: TrackingConfig) = synchronized(session) { session.config = config }

    /** 주변 거점과 오늘 방문 기록을 넘긴다 (거점을 불러오거나 방문 기록이 바뀔 때, 러닝 중에도) */
    fun updateStops(stops: List<StopPoint>, visitedToday: Set<String>) = mutate { setStops(stops, visitedToday) }

    /**
     * 러닝을 끝내고 결과를 돌려준다. 체크포인트는 종료 직전 상태로 남겨 두고, 기록 저장이 성공할 때 함께 지워진다.
     * 저장하지 않을 러닝이면 [discardFinished] 를 부른다.
     */
    fun finish(): CompletedRun? {
        val (result, finalCheckpoint) = synchronized(session) {
            val now = clock.elapsed()
            val cp = session.checkpoint(now)
            session.finish(now, clock.wall()) to cp
        }
        _state.value = session.snapshot()
        if (store != null && finalCheckpoint != null) commands.trySend(Command.SaveFinal(finalCheckpoint))
        return result
    }

    /** 종료한 러닝을 저장하지 않고 버린다 (너무 짧은 러닝). */
    fun discardFinished() {
        if (store != null) commands.trySend(Command.Clear)
    }

    /**
     * 종료한 러닝의 저장이 실패했을 때: 남아 있는 체크포인트로 일시정지 상태를 되돌린다.
     * 사용자는 재개하거나 다시 종료해 저장을 재시도할 수 있다.
     */
    suspend fun restoreUnsaved(): Boolean {
        awaitPersisted()
        return restoreFromStore(afterSaveFailure = true)
    }

    /** 저장된 체크포인트가 있으면 일시정지 상태로 복원한다. 앱 시작 시 한 번 호출한다. */
    suspend fun restoreFromStore(afterSaveFailure: Boolean = false): Boolean {
        val cp = runCatching { store?.load() }.onFailure { Log.w(TAG, "체크포인트 읽기 실패", it) }.getOrNull() ?: return false
        val restored = synchronized(session) {
            if (session.snapshot().status != TrackingStatus.IDLE) return@synchronized false
            session.restore(cp, afterSaveFailure)
            true
        }
        if (restored) {
            savedPoints = cp.segments.sumOf { it.size }
            _state.value = session.snapshot()
        }
        return restored
    }

    /** 대기 중인 저장 작업이 모두 끝날 때까지 기다린다 (테스트·로그아웃용). */
    suspend fun awaitPersisted() {
        if (store == null || scope == null) return
        val done = CompletableDeferred<Unit>()
        commands.send(Command.Flush(done))
        done.await()
    }

    private fun maybePersist(before: TrackingState, after: TrackingState) {
        if (store == null || !after.isActive) return
        // 새 러닝 시작: 이전 러닝이 남긴 체크포인트를 지우고 좌표 카운터를 0 으로 (Save 보다 먼저 처리된다)
        if (!before.isActive) commands.trySend(Command.Clear)
        val now = clock.elapsed()
        val important = before.status != after.status ||
            before.autoPaused != after.autoPaused ||
            before.drops.size != after.drops.size ||
            before.splits.size != after.splits.size ||
            before.segments.sumOf { it.size } != after.segments.sumOf { it.size }
        if (important || now - lastSaveElapsed >= SAVE_INTERVAL_MS) {
            lastSaveElapsed = now
            if (saveQueued.compareAndSet(false, true)) commands.trySend(Command.Save)
        }
    }

    private suspend fun handle(command: Command) {
        val s = store ?: return
        runCatching {
            when (command) {
                Command.Save -> {
                    saveQueued.set(false)
                    val cp = synchronized(session) { session.checkpoint(clock.elapsed()) } ?: return
                    savedPoints = s.save(cp, savedPoints)
                }
                is Command.SaveFinal -> savedPoints = s.save(command.checkpoint, savedPoints)
                Command.Clear -> {
                    s.clear()
                    savedPoints = 0
                }
                is Command.Flush -> command.done.complete(Unit)
            }
        }.onFailure {
            Log.w(TAG, "체크포인트 저장 실패", it)
            if (command is Command.Flush) command.done.complete(Unit)
        }
    }

    private companion object {
        const val TAG = "TrackingManager"
        const val SAVE_INTERVAL_MS = 5_000L
    }
}
