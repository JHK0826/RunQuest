package com.runquest.app.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.RunGoal

/** ViewModel 이 Context 에 직접 의존하지 않도록 서비스 제어를 감싼다. */
class TrackingController(
    private val context: Context,
    private val manager: TrackingManager,
) {
    val state get() = manager.state

    /**
     * @param level 현재 캐릭터 레벨 (드롭 아이템·골드량 계산용)
     * @param goal 이번 러닝의 목표 (없으면 null)
     */
    fun start(level: Int, goal: RunGoal? = null) {
        val intent = Intent(context, RunTrackingService::class.java)
            .setAction(RunTrackingService.ACTION_START)
            .putExtra(RunTrackingService.EXTRA_LEVEL, level)
            .putExtra(RunTrackingService.EXTRA_GOAL, RunGoal.encode(goal))
        ContextCompat.startForegroundService(context, intent)
    }

    fun pause() = manager.pause()

    /** 재개. 복구된 러닝처럼 서비스가 꺼져 있을 수 있으므로 서비스를 통해 위치 추적부터 다시 켠다. */
    fun resume() {
        val intent = Intent(context, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_RESUME)
        ContextCompat.startForegroundService(context, intent)
    }

    /** 러닝을 끝내고 서비스를 정지한다. 체크포인트는 기록을 저장할 때 함께 지워진다. */
    fun stop(): CompletedRun? {
        val result = manager.finish()
        context.stopService(Intent(context, RunTrackingService::class.java))
        return result
    }

    /** 종료한 러닝을 저장하지 않을 때 (너무 짧은 러닝) */
    fun discardFinished() = manager.discardFinished()

    /** 종료 직전 상태가 체크포인트에 기록될 때까지 기다린다. 기록 저장 전에 부른다. */
    suspend fun awaitPersisted() = manager.awaitPersisted()

    /** 기록 저장에 실패했을 때 러닝을 일시정지 상태로 되돌린다. */
    suspend fun restoreUnsaved(): Boolean = manager.restoreUnsaved()
}
