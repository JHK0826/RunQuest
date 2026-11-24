package com.runquest.app.ui.run

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.location.LocationClient
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.LevelInfo
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.RewardOutcome
import com.runquest.app.domain.TrackingState
import com.runquest.app.domain.model.LocationSample
import com.runquest.app.service.TrackingController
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
)

class RunViewModel(
    private val controller: TrackingController,
    private val locationClient: LocationClient,
    private val runRepository: RunRepository,
    private val characterRepository: CharacterRepository,
) : ViewModel() {

    private val preview = MutableStateFlow<LocationSample?>(null)
    private val saving = MutableStateFlow(false)
    private var previewJob: Job? = null

    private val _result = MutableStateFlow<RewardOutcome?>(null)
    /** 러닝 종료 후 보상 결과 (다이얼로그 표시용) */
    val result: StateFlow<RewardOutcome?> = _result.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<RunUiState> = combine(
        controller.state,
        preview,
        characterRepository.observeCharacter(),
        saving,
    ) { tracking, p, character, s ->
        RunUiState(tracking, p, LevelSystem.levelInfo(character.totalXp), character.toProfile(), s)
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
        controller.start(uiState.value.levelInfo.level)
    }

    /** 첫 러닝 전 입력한 신체 정보를 저장하고 바로 러닝을 시작한다. */
    fun saveProfileAndStart(profile: BodyProfile) {
        viewModelScope.launch {
            characterRepository.updateProfile(profile)
            start()
        }
    }

    fun pause() = controller.pause()

    fun resume() = controller.resume()

    fun stop() {
        val completed = controller.stop() ?: return
        if (completed.distanceMeters < MIN_DISTANCE_TO_SAVE) {
            _message.value = "이동 거리가 너무 짧아 기록을 저장하지 않았습니다."
            return
        }
        viewModelScope.launch {
            saving.value = true
            try {
                _result.value = runRepository.saveRun(completed)
            } catch (e: Exception) {
                _message.value = "기록 저장 실패: ${e.message}"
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
