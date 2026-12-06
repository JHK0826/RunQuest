package com.runquest.app.ui.character

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.TrackingStatus
import com.runquest.app.service.TrackingController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HeroListState(
    val heroes: List<HeroEntity>,
    val activeId: Long?,
    val profile: BodyProfile?,
    /** 신체 정보 수집에 동의했는지 (동의하지 않았으면 캐릭터를 만들 때 신체 정보를 묻지 않는다) */
    val bodyConsent: Boolean = true,
)

/** 캐릭터 만들기·바꾸기·외형 바꾸기 */
class HeroViewModel(
    private val characterRepository: CharacterRepository,
    controller: TrackingController,
    appSettings: AppSettings? = null,
) : ViewModel() {

    /** 캐릭터 목록. 아직 읽기 전이면 null */
    val state: StateFlow<HeroListState?> = combine(
        characterRepository.observeHeroes(),
        characterRepository.observeActiveHero(),
        characterRepository.observeProfile(),
        appSettings?.settings ?: flowOf(null),
    ) { heroes, active, profile, settings -> HeroListState(heroes, active?.id, profile, settings?.consent?.bodyInfo ?: true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 러닝 중(일시정지 포함)에는 캐릭터를 바꿀 수 없다 */
    val runInProgress: StateFlow<Boolean> = controller.state.map { it.status != TrackingStatus.IDLE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun create(name: String, cls: CharacterClass, appearance: Appearance, profile: BodyProfile?, onDone: (Boolean) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val id = characterRepository.createHero(name, cls, appearance, profile)
            _busy.value = false
            onDone(id != null)
        }
    }

    /** 캐릭터 초기화: 캐릭터와 그 데이터를 모두 지운다 (러닝 중에는 안 됨) */
    fun deleteHero(id: Long, onDone: (Boolean) -> Unit = {}) {
        if (runInProgress.value || _busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val ok = characterRepository.deleteHero(id)
            _busy.value = false
            onDone(ok)
        }
    }

    fun switchTo(id: Long) {
        if (runInProgress.value) return
        viewModelScope.launch { characterRepository.switchHero(id) }
    }

    fun updateLook(appearance: Appearance, onDone: () -> Unit) {
        viewModelScope.launch {
            characterRepository.updateAppearance(appearance)
            onDone()
        }
    }
}
