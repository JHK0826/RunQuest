package com.runquest.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.runquest.app.MainActivity
import com.runquest.app.R
import com.runquest.app.RunQuestApplication
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.TrackingState
import com.runquest.app.domain.TrackingStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 러닝 중 위치를 추적하는 Foreground Service.
 * 화면이 꺼지거나 다른 앱을 사용해도 알림을 띄운 채 계속 GPS 를 수집한다.
 */
class RunTrackingService : LifecycleService() {

    companion object {
        const val ACTION_START = "com.runquest.action.START"
        const val ACTION_PAUSE = "com.runquest.action.PAUSE"
        const val ACTION_RESUME = "com.runquest.action.RESUME"
        const val EXTRA_LEVEL = "level"
        private const val CHANNEL_ID = "run_tracking"
        private const val NOTIFICATION_ID = 1001
        private const val LOCATION_INTERVAL_MS = 1_000L
    }

    private val container get() = (application as RunQuestApplication).container
    private val manager get() = container.trackingManager

    private var trackingJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startTracking(intent.getIntExtra(EXTRA_LEVEL, 1))
            ACTION_PAUSE -> manager.pause()
            ACTION_RESUME -> manager.resume()
            // 시스템이 서비스를 재시작한 경우(intent == null) 진행 중인 기록이 없으면 종료한다.
            else -> if (!manager.state.value.isActive) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startTracking(level: Int) {
        createChannel()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(manager.state.value), type)

        if (trackingJob?.isActive == true) return
        manager.start(level)

        trackingJob = lifecycleScope.launch {
            launch {
                container.locationClient.locationUpdates(LOCATION_INTERVAL_MS).collect { manager.onLocation(it) }
            }
            launch {
                while (isActive) {
                    manager.tick()
                    delay(1_000)
                }
            }
            launch {
                val nm = getSystemService(NotificationManager::class.java)
                manager.state
                    .distinctUntilChangedBy {
                        listOf(it.status, it.activeMillis / 1000, (it.distanceMeters / 10).toInt(), it.drops.size)
                    }
                    .collect { if (it.isActive) nm.notify(NOTIFICATION_ID, buildNotification(it)) }
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(CHANNEL_ID, "러닝 기록", NotificationManager.IMPORTANCE_LOW).apply {
            description = "러닝 중 거리와 시간을 표시합니다"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(state: TrackingState): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val paused = state.status == TrackingStatus.PAUSED
        val toggleAction = if (paused) {
            NotificationCompat.Action(0, "재개", serviceIntent(ACTION_RESUME, 2))
        } else {
            NotificationCompat.Action(0, "일시정지", serviceIntent(ACTION_PAUSE, 1))
        }
        val title = if (paused) "⏸ 일시정지됨" else "🏃 모험 진행 중"
        val text = "${Formatters.km(state.distanceMeters)} km · ${Formatters.duration(state.activeMillis)} · " +
            "페이스 ${Formatters.pace(state.paceSecPerKm)} · 🎁 ${state.drops.size}"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(toggleAction)
            .build()
    }

    private fun serviceIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this, requestCode,
            Intent(this, RunTrackingService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    override fun onDestroy() {
        trackingJob?.cancel()
        super.onDestroy()
    }
}

