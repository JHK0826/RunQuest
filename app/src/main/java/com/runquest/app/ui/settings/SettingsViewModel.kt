package com.runquest.app.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.sensor.StepCounterClient
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.data.settings.Settings
import com.runquest.app.domain.Split
import com.runquest.app.domain.VoiceScript
import com.runquest.app.service.VoiceCoach
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val appContext: Context,
    private val appSettings: AppSettings,
    private val stepCounter: StepCounterClient,
) : ViewModel() {

    val settings: StateFlow<Settings> = appSettings.settings

    val stepSensorAvailable: Boolean get() = stepCounter.isAvailable

    private val _stepPermission = MutableStateFlow(stepCounter.hasPermission())
    val stepPermission: StateFlow<Boolean> = _stepPermission.asStateFlow()

    private var coach: VoiceCoach? = null
    private val _voiceStatus = MutableStateFlow<VoiceCoach.Status?>(null)
    val voiceStatus: StateFlow<VoiceCoach.Status?> = _voiceStatus.asStateFlow()

    fun update(transform: (Settings) -> Settings) = appSettings.update(transform)

    /** 권한 창에서 돌아왔거나 화면이 다시 보일 때 권한 상태를 다시 읽는다. */
    fun refreshPermission() {
        _stepPermission.value = stepCounter.hasPermission()
    }

    /** 음성 안내 미리 듣기 (한국어 음성이 없으면 상태로 알린다) */
    fun testVoice() {
        val c = coach ?: VoiceCoach(appContext).also { coach = it }
        c.speak(VoiceScript.kilometer(Split(0, 1000.0, 362_000), 362_000))
        // 엔진 초기화가 끝날 때까지 상태를 따라간다
        viewModelScope.launch { c.status.collect { _voiceStatus.value = it } }
    }

    override fun onCleared() {
        coach?.shutdown()
        coach = null
    }
}
