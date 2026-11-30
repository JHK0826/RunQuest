package com.runquest.app.ui.run

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.location.LocationClient
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.HeroLook
import com.runquest.app.domain.LevelInfo
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.RewardOutcome
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.TrackingState
import com.runquest.app.domain.model.LocationSample
import com.runquest.app.service.TrackingController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RunUiState(
    val tracking: TrackingState = TrackingState(),
    /** 러닝 전 대기 화면에서 보여줄 현재 좌표 */
    val preview: LocationSample? = null,
    val levelInfo: LevelInfo = LevelSystem.levelInfo(0),
    /** 신체 정보. 없으면 러닝 시작 전에 입력받는다. */
    val profile: BodyProfile? = null,
    val saving: Boolean = false,
    /** 다음 러닝의 목표 (대기 화면에서 고른 값) */
    val goal: RunGoal? = null,
    /** 지금 캐릭터의 그림 정보 (지도 위 달리기 캐릭터) */
    val look: HeroLook? = null,
    /** 신체 정보 수집에 동의했는지. 동의하지 않았으면 신체 정보를 묻지 않고 칼로리 없이 달린다. */
    val bodyConsent: Boolean = false,
)

/** 러닝 종료 결과: 보상과 목표 달성 정도 */
data class RunResult(
    val outcome: RewardOutcome,
    val goal: RunGoal? = null,
    val goalProgress: Double? = null,
) {
    val goalReached: Boolean get() = (goalProgress ?: 0.0) >= 1.0
}

class RunViewModel(
    private val controller: TrackingController,
    private val locationClient: LocationClient,
    private val runRepository: RunRepository,
    private val characterRepository: CharacterRepository,
    private val settings: AppSettings,
    /** 기록 저장용. 화면이 닫혀도(ViewModel 이 정리되어도) 저장을 끝까지 하도록 앱 범위 스코프를 쓴다. */
    private val saveScope: CoroutineScope,
) : ViewModel() {

    private val preview = MutableStateFlow<LocationSample?>(null)
    private val saving = MutableStateFlow(false)
    private var previewJob: Job? = null

    private val _result = MutableStateFlow<RunResult?>(null)
    /** 러닝 종료 후 보상 결과 (다이얼로그 표시용) */
    val result: StateFlow<RunResult?> = _result.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<RunUiState> = combine(
        controller.state,
        preview,
        combine(characterRepository.observeCharacter(), characterRepository.observeActiveHero(), ::Pair),
        saving,
        settings.settings,
    ) { tracking, p, (character, hero), s, prefs ->
        RunUiState(tracking, p, LevelSystem.levelInfo(hero?.totalXp ?: 0), character.toProfile(), s, prefs.lastGoal, hero?.look, prefs.consent.bodyInfo)
    }
        // 처음부터 현재 러닝 상태로 시작한다. 빈 상태로 시작하면 러닝 중에 탭을 다시 열 때
        // 드롭 개수가 0 → N 으로 늘어난 것처럼 보여 마지막 획득 배너가 다시 뜬다.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RunUiState(tracking = controller.state.value))

    /** 위치 권한을 얻은 뒤 호출: 대기 화면에서 현재 좌표를 표시한다 (1단계 기능). */
    fun startPreview() {
        if (previewJob?.isActive == true) return
        previewJob = viewModelScope.launch {
            locationClient.locationUpdates(intervalMillis = 3_000).collect { preview.value = it }
        }
    }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
    }

    fun start() {
        stopPreview() // 러닝 중에는 서비스가 위치를 수집한다
        controller.start(uiState.value.levelInfo.level, settings.settings.value.lastGoal)
    }

    /** 다음 러닝의 목표를 고른다 (다음에 앱을 열어도 기억한다). */
    fun selectGoal(goal: RunGoal?) = settings.update { it.copy(lastGoal = goal) }

    /** 첫 러닝 전 입력한 신체 정보를 저장하고 바로 러닝을 시작한다. */
    fun saveProfileAndStart(profile: BodyProfile) {
        viewModelScope.launch {
            characterRepository.updateProfile(profile)
            start()
        }
    }

    fun pause() = controller.pause()

    fun resume() = controller.resume()

    /**
     * 러닝을 끝내고 기록을 저장한다. 체크포인트는 저장 트랜잭션에서 함께 지워지므로,
     * 저장에 실패하면 러닝을 일시정지 상태로 되돌려 다시 종료(재시도)하거나 이어 달릴 수 있다.
     */
    fun stop() {
        val completed = controller.stop() ?: return
        if (completed.distanceMeters < MIN_DISTANCE_TO_SAVE) {
            controller.discardFinished()
            _message.value = "이동 거리가 너무 짧아 기록을 저장하지 않았습니다."
            return
        }
        saving.value = true
        saveScope.launch {
            try {
                controller.awaitPersisted()
                _result.value = RunResult(runRepository.saveRun(completed), completed.goal, completed.goalProgress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val restored = controller.restoreUnsaved()
                _message.value = if (restored) {
                    "기록을 저장하지 못했어요. 러닝을 일시정지 상태로 되돌렸으니 종료를 다시 눌러 주세요.\n(${e.message})"
                } else {
                    "기록 저장 실패: ${e.message}"
                }
            } finally {
                saving.value = false
            }
        }
    }

    fun dismissResult() { _result.value = null }
    fun dismissMessage() { _message.value = null }

    override fun onCleared() {
        stopPreview()
    }

    companion object {
        const val MIN_DISTANCE_TO_SAVE = 10.0
    }
}
