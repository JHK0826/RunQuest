package com.runquest.app.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.runquest.app.domain.CompletedRun

/** ViewModel 이 Context 에 직접 의존하지 않도록 서비스 제어를 감싼다. */
class TrackingController(
    private val context: Context,
    private val manager: TrackingManager,
) {
    val state get() = manager.state

    /** @param level 현재 캐릭터 레벨 (드롭 아이템·골드량 계산용) */
    fun start(level: Int) {
        val intent = Intent(context, RunTrackingService::class.java)
            .setAction(RunTrackingService.ACTION_START)
            .putExtra(RunTrackingService.EXTRA_LEVEL, level)
        ContextCompat.startForegroundService(context, intent)
    }

    fun pause() = manager.pause()

    /** 재개. 복구된 러닝처럼 서비스가 꺼져 있을 수 있으므로 서비스를 통해 위치 추적부터 다시 켠다. */
    fun resume() {
        val intent = Intent(context, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_RESUME)
        ContextCompat.startForegroundService(context, intent)
    }

    /** 러닝을 끝내고 서비스를 정지한다. */
    fun stop(): CompletedRun? {
        val result = manager.finish()
        context.stopService(Intent(context, RunTrackingService::class.java))
        return result
    }
}
