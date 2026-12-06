package com.runquest.app.data.settings

import android.content.Context
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.TrackingConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 화면 테마 */
enum class ThemeMode(val label: String) {
    SYSTEM("시스템 설정"),
    LIGHT("라이트"),
    DARK("다크"),
}

/** 사용자 설정 (기기에 저장). 개인정보 항목은 계정에도 저장해 기기 간에 맞춘다. */
data class Settings(
    // 화면
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    // 러닝
    val autoPause: Boolean = true,
    val voiceGuidance: Boolean = true,
    val voiceItemDrops: Boolean = true,
    val cadenceCheck: Boolean = true,
    /** 마지막으로 고른 러닝 목표 (대기 화면에서 미리 선택) */
    val lastGoal: RunGoal? = null,
    // 개인정보 (클라우드)
    val uploadRoutes: Boolean = true,
    val uploadBodyInfo: Boolean = true,
    val joinLeaderboard: Boolean = true,
    /** 주변 거점(실제 장소)을 OpenStreetMap 에서 불러와 거점 보상을 받는다. 기기 설정이라 클라우드에 올리지 않는다. */
    val findStops: Boolean = true,
    /** 시작할 때 받은 동의 기록 (기기마다 받는다) */
    val consent: ConsentRecord = ConsentRecord(),
) {
    fun trackingConfig() = TrackingConfig(autoPause = autoPause, cadenceCheck = cadenceCheck)
}

class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    fun update(transform: (Settings) -> Settings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString(THEME, next.themeMode.name)
            .putBoolean(AUTO_PAUSE, next.autoPause)
            .putBoolean(VOICE, next.voiceGuidance)
            .putBoolean(VOICE_ITEMS, next.voiceItemDrops)
            .putBoolean(CADENCE, next.cadenceCheck)
            .putString(LAST_GOAL, RunGoal.encode(next.lastGoal))
            .putBoolean(UPLOAD_ROUTES, next.uploadRoutes)
            .putBoolean(UPLOAD_BODY, next.uploadBodyInfo)
            .putBoolean(LEADERBOARD, next.joinLeaderboard)
            .putBoolean(FIND_STOPS, next.findStops)
            .putInt(CONSENT_VERSION, next.consent.version)
            .putLong(CONSENT_AT, next.consent.agreedAt)
            .putBoolean(CONSENT_BODY, next.consent.bodyInfo)
            .apply()
        _settings.value = next
    }

    private fun read() = Settings(
        themeMode = prefs.getString(THEME, null)?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        autoPause = prefs.getBoolean(AUTO_PAUSE, true),
        voiceGuidance = prefs.getBoolean(VOICE, true),
        voiceItemDrops = prefs.getBoolean(VOICE_ITEMS, true),
        cadenceCheck = prefs.getBoolean(CADENCE, true),
        lastGoal = RunGoal.decode(prefs.getString(LAST_GOAL, null)),
        uploadRoutes = prefs.getBoolean(UPLOAD_ROUTES, true),
        uploadBodyInfo = prefs.getBoolean(UPLOAD_BODY, true),
        joinLeaderboard = prefs.getBoolean(LEADERBOARD, true),
        findStops = prefs.getBoolean(FIND_STOPS, true),
        consent = ConsentRecord(
            version = prefs.getInt(CONSENT_VERSION, 0),
            agreedAt = prefs.getLong(CONSENT_AT, 0),
            bodyInfo = prefs.getBoolean(CONSENT_BODY, false),
        ),
    )

    private companion object {
        const val THEME = "theme_mode"
        const val AUTO_PAUSE = "auto_pause"
        const val VOICE = "voice_guidance"
        const val VOICE_ITEMS = "voice_item_drops"
        const val CADENCE = "cadence_check"
        const val LAST_GOAL = "last_goal"
        const val UPLOAD_ROUTES = "upload_routes"
        const val UPLOAD_BODY = "upload_body_info"
        const val LEADERBOARD = "join_leaderboard"
        const val FIND_STOPS = "find_stops"
        const val CONSENT_VERSION = "consent_version"
        const val CONSENT_AT = "consent_at"
        const val CONSENT_BODY = "consent_body_info"
    }
}
