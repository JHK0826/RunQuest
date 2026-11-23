package com.runquest.app.ui.character

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.CharacterTier
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import com.runquest.app.domain.LevelInfo
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.PlayerRecords
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class CharacterUiState(
    val name: String,
    val totalXp: Long,
    val levelInfo: LevelInfo,
    val tier: CharacterTier,
    val stats: CharacterStats,
    val records: PlayerRecords,
    val profile: BodyProfile?,
    /** 장착 장비 능력치 합계 */
    val equipmentBonus: CharacterStats,
    val equipped: Map<EquipmentSlot, Item>,
    val gold: Long,
) {
    /** 최종 능력치 = 기록 기반 기본 능력치 + 장비 */
    val totalStats: CharacterStats get() = stats + equipmentBonus
}

class CharacterViewModel(
    private val characterRepository: CharacterRepository,
    runRepository: RunRepository,
    itemRepository: ItemRepository,
) : ViewModel() {

    val uiState: StateFlow<CharacterUiState?> = combine(
        characterRepository.observeCharacter(),
        runRepository.observeRuns(),
        itemRepository.observeItems(),
    ) { character, runs, items ->
        val level = LevelSystem.levelInfo(character.totalXp)
        val records = PlayerRecords.from(runs.map { it.toSummary() }, level.level, ZoneId.systemDefault())
        CharacterUiState(
            name = character.name,
            totalXp = character.totalXp,
            levelInfo = level,
            tier = LevelSystem.tierFor(level.level),
            stats = CharacterStats.from(records),
            records = records,
            profile = character.toProfile(),
            equipmentBonus = Equipment.totalBonus(items),
            equipped = Equipment.bySlot(items),
            gold = character.gold,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun rename(name: String) {
        viewModelScope.launch { characterRepository.rename(name) }
    }

    fun updateProfile(profile: BodyProfile) {
        viewModelScope.launch { characterRepository.updateProfile(profile) }
    }
}
