package com.runquest.app.ui.quest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import com.runquest.app.ui.social.LeaderboardScreen
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.QuestGoal
import com.runquest.app.domain.QuestProgress
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Gold
import com.runquest.app.ui.theme.XpGreen
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 퀘스트 탭: 퀘스트·업적 | 주간 랭킹 */
@Composable
fun QuestScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("퀘스트") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("던전") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("월드보스") })
            Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("랭킹") })
        }
        when (tab) {
            0 -> QuestList()
            1 -> DungeonScreen()
            2 -> RaidScreen()
            else -> LeaderboardScreen()
        }
    }
}

@Composable
private fun QuestList(viewModel: QuestViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Header("📜 일일 퀘스트", "매일 0시 초기화") }
        items(state.daily, key = { it.progress.quest.id }) { QuestCard(it) }
        item { Header("🗓️ 주간 퀘스트", "매주 월요일 초기화") }
        items(state.weekly, key = { it.progress.quest.id }) { QuestCard(it) }
        item {
            val count = state.achievements.count { it.unlockedAt != null }
            Header("🏆 업적", "$count / ${state.achievements.size} 달성")
        }
        items(state.achievements, key = { it.definition.id }) { AchievementRow(it) }
    }
}

@Composable
private fun Header(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun progressText(p: QuestProgress): String = when (val g = p.quest.goal) {
    is QuestGoal.TotalDistance -> "${Formatters.km(p.current)} / ${Formatters.km(g.meters)} km"
    is QuestGoal.RunCount -> "${p.current.toInt()} / ${g.count} 회"
    is QuestGoal.TotalDuration -> "${(p.current / 60_000).toInt()} / ${g.millis / 60_000} 분"
    is QuestGoal.PacedRun -> if (p.completed) "달성" else "미달성"
    is QuestGoal.TotalCalories -> "${Formatters.kcal(p.current)} / ${Formatters.kcal(g.kcal)} kcal"
}

@Composable
private fun QuestCard(item: QuestItem) {
    val p = item.progress
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.quest.title, fontWeight = FontWeight.Bold)
                Text(p.quest.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                if (item.rewarded) "✅ 수령" else "+${p.quest.rewardXp} XP",
                color = if (item.rewarded) XpGreen else Gold,
                fontWeight = FontWeight.Bold,
            )
        }
        LinearProgressIndicator(
            progress = { p.fraction },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = if (p.completed) XpGreen else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
        )
        Text(progressText(p), style = MaterialTheme.typography.labelMedium)
        if (p.completed && !item.rewarded) {
            Text("다음 러닝 종료 시 보상이 지급됩니다", style = MaterialTheme.typography.labelSmall, color = Gold)
        }
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("yyyy.MM.dd")

@Composable
private fun AchievementRow(item: AchievementItem) {
    val unlocked = item.unlockedAt != null
    SectionCard(Modifier.alpha(if (unlocked) 1f else 0.5f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (unlocked) item.definition.emoji else "🔒", fontSize = 32.sp, modifier = Modifier.width(52.dp))
            Column(Modifier.weight(1f)) {
                Text(item.definition.title, fontWeight = FontWeight.Bold)
                Text(item.definition.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item.unlockedAt?.let {
                Text(
                    Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(dateFormat),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}
