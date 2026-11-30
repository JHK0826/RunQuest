package com.runquest.app.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.FirebaseServices
import com.runquest.app.data.account.AuthRepository
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.sensor.StepCounterClient
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.data.settings.Settings
import com.runquest.app.domain.ConsentRecord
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
    private val firebase: FirebaseServices? = null,
    private val auth: AuthRepository? = null,
    private val characterRepository: CharacterRepository? = null,
) : ViewModel() {

    /** 계정·클라우드 기능이 켜진 빌드이고 로그인한 상태인지 */
    val cloudEnabled: Boolean get() = firebase != null && auth?.currentUser?.value != null

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working.asStateFlow()

    fun dismissMessage() { _message.value = null }

    /** 개인정보 설정을 바꾸고 클라우드(계정 설정·캐릭터·랭킹)에 바로 반영한다. */
    fun updatePrivacy(transform: (Settings) -> Settings) {
        appSettings.update(transform)
        firebase?.cloudSync?.privacyChanged()
    }

    /** 시작 동의 화면에서 동의한 내용을 저장한다 */
    fun agree(record: ConsentRecord) {
        appSettings.update { it.copy(consent = record) }
        viewModelScope.launch {
            // v0.4 이하에서 입력한 신체 정보가 있어도 동의하지 않았으면 지운다
            if (!record.bodyInfo) characterRepository?.clearProfile()
            firebase?.cloudSync?.privacyChanged()
        }
    }

    /** 신체 정보 수집 동의를 바꾼다. 철회하면 입력한 신체 정보를 기기와 클라우드에서 지운다. */
    fun setBodyInfoConsent(agree: Boolean) {
        appSettings.update { it.copy(consent = it.consent.copy(bodyInfo = agree)) }
        viewModelScope.launch {
            if (!agree) {
                characterRepository?.clearProfile()
                _message.value = "신체 정보 수집 동의를 철회하고 입력한 신체 정보를 지웠습니다."
            }
            firebase?.cloudSync?.privacyChanged()
        }
    }

    fun deleteCloudRoutes() {
        val fb = firebase ?: return
        val uid = auth?.currentUser?.value?.uid ?: return
        if (_working.value) return
        viewModelScope.launch {
            _working.value = true
            _message.value = runCatching { fb.syncRepository.deleteCloudRoutes(uid) }
                .fold({ "클라우드에서 러닝 ${it}개의 경로를 지웠습니다." }, { "경로 삭제 실패: ${it.message}" })
            _working.value = false
        }
    }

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
