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
import com.runquest.app.domain.Drop
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.GoalMilestone
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.VoiceScript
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
        const val EXTRA_GOAL = "goal"
        private const val CHANNEL_ID = "run_tracking"
        private const val RECOVERY_CHANNEL_ID = "run_recovery"
        private const val NOTIFICATION_ID = 1001
        private const val RECOVERY_NOTIFICATION_ID = 1002
        private const val LOCATION_INTERVAL_MS = 1_000L
    }

    private val container get() = (application as RunQuestApplication).container
    private val manager get() = container.trackingManager

    private var trackingJob: Job? = null
    private var voice: VoiceCoach? = null

    private fun voice(): VoiceCoach = voice ?: VoiceCoach(this).also { voice = it }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> {
                ensureTracking()
                manager.start(intent.getIntExtra(EXTRA_LEVEL, 1), RunGoal.decode(intent.getStringExtra(EXTRA_GOAL)))
                if (container.appSettings.settings.value.voiceGuidance) voice().speak(VoiceScript.STARTED)
            }
            ACTION_PAUSE -> manager.pause()
            ACTION_RESUME -> {
                // 앱에서 재개(복구된 러닝 포함)하거나 알림의 재개 버튼을 누른 경우
                if (manager.state.value.isActive) ensureTracking()
                manager.resume()
            }
            // 시스템이 강제 종료된 서비스를 다시 띄운 경우(intent == null)
            else -> handleSystemRestart()
        }
        return START_STICKY
    }

    /**
     * 앱이 강제 종료된 뒤 시스템이 서비스를 재시작했다.
     * Android 12+ 는 백그라운드에서 위치 추적을 다시 시작할 수 없으므로, 저장된 러닝을 일시정지 상태로
     * 복원해 두고 "탭해서 이어가기" 알림만 띄운 뒤 서비스를 끝낸다.
     */
    private fun handleSystemRestart() {
        lifecycleScope.launch {
            container.awaitRecovery()
            if (manager.state.value.isActive) showRecoveryNotification()
            stopSelf()
        }
    }

    private fun showRecoveryNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(RECOVERY_CHANNEL_ID, "러닝 복구", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "앱이 종료되어 멈춘 러닝을 알려 줍니다"
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val state = manager.state.value
        val notification = NotificationCompat.Builder(this, RECOVERY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_run)
            .setContentTitle("러닝이 일시정지되었어요")
            .setContentText("앱이 종료되어 ${Formatters.km(state.distanceMeters)} km 에서 멈췄습니다. 탭해서 이어 달리세요.")
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(RECOVERY_NOTIFICATION_ID, notification) }
    }

    /** 포그라운드로 전환하고, 아직이면 위치·타이머·알림 갱신을 시작한다. */
    private fun ensureTracking() {
        createChannel()
        getSystemService(NotificationManager::class.java).cancel(RECOVERY_NOTIFICATION_ID)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(manager.state.value), type)

        if (trackingJob?.isActive == true) return

        trackingJob = lifecycleScope.launch {
            launch {
                container.locationClient.locationUpdates(LOCATION_INTERVAL_MS).collect {
                    manager.onLocation(it)
                    container.stopRepository.onLocation(it) // 주변 거점 (멀리 벗어나면 다시 불러온다)
                }
            }
            launch {
                while (isActive) {
                    manager.tick()
                    delay(1_000)
                }
            }
            launch {
                // 걸음 센서 (없거나 권한이 없으면 바로 끝난다)
                container.stepCounter.steps().collect { manager.onSteps(it) }
            }
            launch { announce() }
            launch {
                val nm = getSystemService(NotificationManager::class.java)
                manager.state
                    .distinctUntilChangedBy {
                        listOf(it.status, it.autoPaused, it.activeMillis / 1000, (it.distanceMeters / 10).toInt(), it.drops.size, it.goal)
                    }
                    .collect { if (it.isActive) nm.notify(NOTIFICATION_ID, buildNotification(it)) }
            }
        }
    }

    /** 1km 구간, 목표 절반·달성, 자동 일시정지·재개, 희귀 이상 아이템, 거점 보상을 음성으로 알린다. */
    private suspend fun announce() {
        var prev = manager.state.value
        // 목표 안내는 러닝마다 지점별로 한 번만 (걸음 검사로 거리가 줄었다가 다시 넘어도 반복하지 않는다)
        var goalRun: Long? = null
        val announcedGoal = HashSet<GoalMilestone>()
        manager.state.collect { s ->
            if (s.isActive && s.startedAtWallClock != goalRun) {
                goalRun = s.startedAtWallClock
                announcedGoal.clear()
                // 복원된 러닝처럼 이미 넘은 지점은 안내하지 않는다
                announcedGoal += GoalMilestone.entries.filter { (s.goalProgress ?: 0.0) >= it.fraction }
            }
            val settings = container.appSettings.settings.value
            if (settings.voiceGuidance && s.isActive) {
                if (s.splits.size > prev.splits.size) {
                    s.splits.lastOrNull()?.let { voice().speak(VoiceScript.kilometer(it, s.activeMillis)) }
                }
                val goal = s.goal
                if (goal != null) {
                    GoalMilestone.crossed(prev.goalProgress ?: 0.0, s.goalProgress ?: 0.0)
                        .filter { announcedGoal.add(it) }
                        .forEach { voice().speak(VoiceScript.goal(goal, it)) }
                }
                if (s.autoPaused && !prev.autoPaused) voice().speak(VoiceScript.AUTO_PAUSED)
                if (prev.autoPaused && !s.autoPaused && s.status == TrackingStatus.RUNNING) voice().speak(VoiceScript.AUTO_RESUMED)
                if (settings.voiceItemDrops && s.drops.size > prev.drops.size) {
                    s.drops.drop(prev.drops.size).filterIsInstance<Drop.NewItem>().filter(VoiceScript::shouldAnnounce)
                        .forEach { voice().speak(VoiceScript.itemDrop(it)) }
                }
                if (settings.voiceItemDrops && s.stopVisits.size > prev.stopVisits.size) {
                    s.stopVisits.drop(prev.stopVisits.size).forEach { voice().speak(VoiceScript.stopVisit(it)) }
                }
            }
            prev = s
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

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildNotification(state: TrackingState): Notification {
        val openApp = openAppIntent()
        val paused = state.status == TrackingStatus.PAUSED
        val toggleAction = if (paused) {
            NotificationCompat.Action(0, "재개", serviceIntent(ACTION_RESUME, 2))
        } else {
            NotificationCompat.Action(0, "일시정지", serviceIntent(ACTION_PAUSE, 1))
        }
        val title = when {
            paused && state.autoPaused -> "⏸ 자동 일시정지 (움직이면 다시 시작)"
            paused -> "⏸ 일시정지됨"
            else -> "🏃 모험 진행 중"
        }
        val goalText = state.goal?.let { goal ->
            val p = state.goalProgress ?: 0.0
            if (p >= 1.0) " · 🎯 목표 달성" else " · 🎯 ${(p * 100).toInt()}%"
        }.orEmpty()
        val text = "${Formatters.km(state.distanceMeters)} km · ${Formatters.duration(state.activeMillis)} · " +
            "페이스 ${Formatters.pace(state.paceSecPerKm)} · 🎁 ${state.drops.size}$goalText"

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
        voice?.shutdown()
        voice = null
        super.onDestroy()
    }
}

