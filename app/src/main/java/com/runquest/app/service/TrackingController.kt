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

    fun start() {
        val intent = Intent(context, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun pause() = manager.pause()

    fun resume() = manager.resume()

    /** 러닝을 끝내고 서비스를 정지한다. */
    fun stop(): CompletedRun? {
        val result = manager.finish()
        context.stopService(Intent(context, RunTrackingService::class.java))
        return result
    }
}
