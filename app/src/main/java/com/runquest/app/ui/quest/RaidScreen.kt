package com.runquest.app.ui.quest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.Combat
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.Raid
import com.runquest.app.domain.RaidStatus
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold
import com.runquest.app.ui.theme.XpGreen
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

data class RaidUiState(
    val status: RaidStatus,
    /** 지금 전투력 = 1km 달릴 때 주는 피해 */
    val combatPower: Int,
    val level: Int,
    val heroTitle: String,
) {
    /** 쓰러뜨리려면 더 달려야 하는 거리(km, 지금 전투력 기준) */
    val kmToKill: Double get() = if (combatPower <= 0) 0.0 else status.hpLeft / combatPower.toDouble()
}

class RaidViewModel(
    characterRepository: CharacterRepository,
    runRepository: RunRepository,
    itemRepository: ItemRepository,
) : ViewModel() {
    /** 아직 캐릭터·기록을 읽기 전이면 null */
    val uiState: StateFlow<RaidUiState?> = combine(
        characterRepository.observeActiveHero(),
        runRepository.observeRuns(), // 지금 캐릭터의 러닝
        itemRepository.observeItems(),
    ) { hero, runs, items ->
        hero ?: return@combine null
        val level = hero.level
        val power = Combat.compute(hero.cls, level, ClassGrowth.baseStats(hero.cls, level) + Equipment.totalBonus(items)).combatPower
        RaidUiState(Raid.status(runs.map { it.toRaidInput() }, level, Instant.now(), ZoneId.systemDefault()), power, level, hero.title)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun RaidScreen(viewModel: RaidViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val st = s.status
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("이번 주 보스", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${remaining(st.endsAt)} 뒤 교체", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(st.boss.emoji, fontSize = 72.sp, modifier = Modifier.semantics { contentDescription = st.boss.name })
                    Text(st.boss.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(st.boss.description, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("체력", fontWeight = FontWeight.Bold)
                    Text("${"%,d".format(st.hpLeft)} / ${"%,d".format(st.maxHp)}", fontWeight = FontWeight.Bold, color = if (st.defeated) XpGreen else Danger)
                }
                LinearProgressIndicator(
                    progress = { 1f - st.progress },
                    modifier = Modifier.fillMaxWidth().height(14.dp),
                    color = Danger,
                    strokeCap = StrokeCap.Round,
                )
                if (st.defeated) {
                    Text("🎉 처치 완료! 보상을 받았어요. 다음 주 새 보스를 기다려 주세요.", color = XpGreen, fontWeight = FontWeight.Bold)
                } else {
                    Text(
                        "지금 전투력이면 ${String.format(Locale.US, "%.1f", s.kmToKill)}km 더 달리면 쓰러뜨려요.",
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        item {
            SectionCard {
                Text("내 공격", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("%,d".format(st.damage), "이번 주 피해")
                    Stat("${st.runCount}회", "공격한 러닝")
                    Stat("%,d".format(s.combatPower), "1km당 피해")
                }
                Text(
                    "피해 = 달린 거리(km) × 전투력. 러닝을 저장할 때의 전투력으로 계산하니, 좋은 장비를 끼고 달리세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard {
                Text("처치 보상", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldIcon(20.dp)
                    Text(" ${"%,d".format(Raid.rewardGold(s.level))} 골드", color = Gold, fontWeight = FontWeight.Bold)
                }
                Text("🎁 희귀 이상 장비 1개 (희귀 67% · 영웅 27% · 전설 7%)", fontWeight = FontWeight.Medium)
                Text(
                    "보스 체력은 이번 주 첫 공격 때의 레벨(Lv.${s.level} 기준 ${st.boss.hpKm.toInt()}km × ${"%,d".format(Raid.referencePower(s.level))})로 정해지고, " +
                        "캐릭터마다 따로 싸워요. 매주 월요일 0시에 새 보스가 나타나요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun remaining(end: Instant): String {
    val d = Duration.between(Instant.now(), end).coerceAtLeast(Duration.ZERO)
    val days = d.toDays()
    val hours = d.minusDays(days).toHours()
    return if (days > 0) "${days}일 ${hours}시간" else "${hours}시간 ${d.toMinutesPart()}분"
}
