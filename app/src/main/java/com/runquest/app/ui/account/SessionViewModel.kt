package com.runquest.app.ui.account

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.FirebaseServices
import com.runquest.app.data.account.AccountUser
import com.runquest.app.data.account.AuthRepository
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.data.sync.LocalDataStore
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.sync.DataSummary
import com.runquest.app.domain.sync.SyncAction
import com.runquest.app.domain.sync.SyncDecision
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 첫 로그인 때 기기·클라우드 데이터가 모두 있으면 무엇을 남길지 */
enum class DataChoice { USE_CLOUD, USE_LOCAL }

/** 첫 설정 화면에서 고르는 개인정보 항목 */
data class PrivacyChoice(
    val uploadRoutes: Boolean = true,
    val uploadBodyInfo: Boolean = true,
    val joinLeaderboard: Boolean = true,
)

sealed interface SessionState {
    data object Loading : SessionState

    /** google-services.json 없이 빌드됨: 로그인 없이 기기 데이터만 사용 */
    data object LocalOnly : SessionState

    data object SignedOut : SessionState

    /** 이 기기에서 이 계정으로 처음 로그인: 닉네임과 데이터 선택 */
    data class Setup(
        val user: AccountUser,
        val loading: Boolean = true,
        val local: DataSummary = DataSummary(),
        val cloud: DataSummary? = null,
        val action: SyncAction = SyncAction.NOTHING,
        val suggestedNickname: String = "",
        /** 계정에 저장된(없으면 기기의) 개인정보 설정으로 미리 채운다 */
        val privacy: PrivacyChoice = PrivacyChoice(),
        val working: Boolean = false,
        val error: String? = null,
    ) : SessionState

    data object Ready : SessionState
}

/** 로그인 상태에 따라 로그인 화면 → 첫 설정 → 메인 화면으로 보낸다. */
class SessionViewModel(
    private val auth: AuthRepository,
    private val firebase: FirebaseServices?,
    private val local: LocalDataStore,
    private val appSettings: AppSettings,
) : ViewModel() {

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _signingIn = MutableStateFlow(false)
    val signingIn: StateFlow<Boolean> = _signingIn.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    init {
        if (firebase == null) {
            _state.value = SessionState.LocalOnly
        } else {
            viewModelScope.launch {
                auth.currentUser.collect { user ->
                    when {
                        user == null -> _state.value = SessionState.SignedOut
                        firebase.syncRepository.isSyncedWith(user.uid) -> _state.value = SessionState.Ready
                        _state.value !is SessionState.Setup -> prepareSetup(user)
                    }
                }
            }
        }
    }

    fun signIn(activityContext: Context) {
        if (_signingIn.value) return
        viewModelScope.launch {
            _signingIn.value = true
            _loginError.value = null
            runCatching { auth.signInWithGoogle(activityContext) }
                .onFailure { _loginError.value = it.message ?: "로그인에 실패했습니다." }
            _signingIn.value = false
        }
    }

    private fun prepareSetup(user: AccountUser) {
        val fb = firebase ?: return
        _state.value = SessionState.Setup(user = user, loading = true)
        viewModelScope.launch {
            runCatching {
                val localSummary = local.summary()
                val cloudSummary = fb.syncRepository.cloudSummary(user.uid)
                val (cloudNickname, _) = fb.socialRepository.loadProfile(user.uid)
                val p = fb.syncRepository.cloudPrivacy(user.uid) ?: appSettings.settings.value
                SessionState.Setup(
                    user = user,
                    loading = false,
                    local = localSummary,
                    cloud = cloudSummary,
                    action = SyncDecision.decide(localSummary, cloudSummary),
                    suggestedNickname = (cloudNickname ?: user.displayName ?: "러너").take(NICKNAME_MAX),
                    privacy = PrivacyChoice(p.uploadRoutes, p.uploadBodyInfo, p.joinLeaderboard),
                )
            }.onSuccess { _state.value = it }
                .onFailure { _state.value = SessionState.Setup(user = user, loading = false, error = it.message ?: "불러오기에 실패했습니다.") }
        }
    }

    fun retrySetup() {
        (_state.value as? SessionState.Setup)?.let { prepareSetup(it.user) }
    }

    /** 첫 설정 완료: 데이터 동기화 → 프로필·친구 코드 생성 → 메인 화면 */
    fun completeSetup(nickname: String, choice: DataChoice, privacy: PrivacyChoice) {
        val fb = firebase ?: return
        val setup = _state.value as? SessionState.Setup ?: return
        if (setup.working) return
        val name = nickname.trim().take(NICKNAME_MAX)
        if (name.isEmpty()) {
            _state.value = setup.copy(error = "닉네임을 입력해 주세요.")
            return
        }
        _state.value = setup.copy(working = true, error = null)
        viewModelScope.launch {
            runCatching {
                val uid = setup.user.uid
                val applyPrivacy = {
                    appSettings.update {
                        it.copy(uploadRoutes = privacy.uploadRoutes, uploadBodyInfo = privacy.uploadBodyInfo, joinLeaderboard = privacy.joinLeaderboard)
                    }
                }
                applyPrivacy() // 업로드 전에 적용해야 경로·신체 정보 제외가 반영된다
                when (setup.action) {
                    SyncAction.NOTHING -> Unit
                    SyncAction.UPLOAD_LOCAL -> fb.syncRepository.uploadAll(uid, replaceCloud = false)
                    SyncAction.DOWNLOAD_CLOUD -> fb.syncRepository.downloadAll(uid)
                    SyncAction.ASK_USER -> when (choice) {
                        DataChoice.USE_CLOUD -> fb.syncRepository.downloadAll(uid)
                        DataChoice.USE_LOCAL -> fb.syncRepository.uploadAll(uid, replaceCloud = true)
                    }
                }
                applyPrivacy() // 내려받은 계정 설정보다 지금 고른 값을 우선한다
                val level = LevelSystem.levelInfo(local.character()?.totalXp ?: 0).level
                fb.socialRepository.setupProfile(uid, name, level, LevelSystem.tierFor(level).title)
                fb.syncRepository.markSynced(uid)
                fb.cloudSync.privacyChanged() // 개인정보 설정 저장 + 캐릭터·랭킹 반영
            }.onSuccess { _state.value = SessionState.Ready }
                .onFailure { _state.value = setup.copy(working = false, error = it.message ?: "설정에 실패했습니다.") }
        }
    }

    /** 첫 설정을 그만두고 로그아웃 */
    fun cancelSetup() {
        viewModelScope.launch { auth.signOut() }
    }

    companion object {
        const val NICKNAME_MAX = 12
    }
}
