package com.runquest.app.ui.quest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.AchievementCatalog
import com.runquest.app.domain.AchievementDefinition
import com.runquest.app.domain.QuestEngine
import com.runquest.app.domain.QuestPeriod
import com.runquest.app.domain.QuestProgress
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId

data class QuestItem(val progress: QuestProgress, val rewarded: Boolean)
data class AchievementItem(val definition: AchievementDefinition, val unlockedAt: Long?)

data class QuestUiState(
    val daily: List<QuestItem> = emptyList(),
    val weekly: List<QuestItem> = emptyList(),
    val achievements: List<AchievementItem> = emptyList(),
)

class QuestViewModel(
    characterRepository: CharacterRepository,
    runRepository: RunRepository,
) : ViewModel() {

    val uiState: StateFlow<QuestUiState> = combine(
        runRepository.observeAllRuns(), // 퀘스트·업적은 계정 공통
        characterRepository.observeQuestCompletions(),
        characterRepository.observeAchievements(),
    ) { runs, completions, unlocked ->
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val rewardedKeys = completions.map { it.questId to it.periodKey }.toSet()
        val items = QuestEngine.allProgress(runs.map { it.toSummary() }, now, zone).map {
            QuestItem(it, (it.quest.id to QuestEngine.periodKey(it.quest.period, now, zone)) in rewardedKeys)
        }
        val unlockedMap = unlocked.associate { it.id to it.unlockedAt }
        QuestUiState(
            daily = items.filter { it.progress.quest.period == QuestPeriod.DAILY },
            weekly = items.filter { it.progress.quest.period == QuestPeriod.WEEKLY },
            achievements = AchievementCatalog.all.map { AchievementItem(it, unlockedMap[it.id]) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuestUiState())
}
