package com.runquest.app.ui.character

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.CharacterTier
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
)

class CharacterViewModel(
    private val characterRepository: CharacterRepository,
    runRepository: RunRepository,
) : ViewModel() {

    val uiState: StateFlow<CharacterUiState?> = combine(
        characterRepository.observeCharacter(),
        runRepository.observeRuns(),
    ) { character, runs ->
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
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun rename(name: String) {
        viewModelScope.launch { characterRepository.rename(name) }
    }

    fun updateProfile(profile: BodyProfile) {
        viewModelScope.launch { characterRepository.updateProfile(profile) }
    }
}
