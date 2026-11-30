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
import com.runquest.app.domain.DungeonStatus
import com.runquest.app.domain.Dungeons
import com.runquest.app.domain.Equipment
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

data class DungeonUiState(
    val status: DungeonStatus,
    /** 지금 전투력 = 1km 달릴 때 주는 피해 */
    val combatPower: Int,
    val level: Int,
    val stones: Int,
) {
    /** 클리어하려면 더 달려야 하는 거리(km, 지금 전투력 기준) */
    val kmToClear: Double get() = if (combatPower <= 0) 0.0 else status.hpLeft / combatPower.toDouble()
}

class DungeonViewModel(
    characterRepository: CharacterRepository,
    runRepository: RunRepository,
    itemRepository: ItemRepository,
    private val clock: () -> Instant = { Instant.now() },
) : ViewModel() {
    /** 아직 캐릭터·기록을 읽기 전이면 null */
    val uiState: StateFlow<DungeonUiState?> = combine(
        characterRepository.observeActiveHero(),
        runRepository.observeRuns(), // 던전은 캐릭터마다 따로
        itemRepository.observeItems(),
    ) { hero, runs, items ->
        hero ?: return@combine null
        val level = hero.level
        val power = Combat.compute(hero.cls, level, ClassGrowth.baseStats(hero.cls, level) + Equipment.totalBonus(items)).combatPower
        DungeonUiState(Dungeons.status(runs.map { it.toDungeonInput() }, level, clock(), ZoneId.systemDefault()), power, level, hero.stones)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** 일일 던전: 매일 다른 던전, 캐릭터마다 하루 한 번 클리어하면 옵션 부여석 */
@Composable
fun DungeonScreen(viewModel: DungeonViewModel = viewModel(factory = AppViewModelFactory.instance)) {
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
                    Text("오늘의 던전", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${remaining(st.endsAt)} 뒤 바뀜", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(st.dungeon.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(st.dungeon.boss.emoji, fontSize = 64.sp, modifier = Modifier.semantics { contentDescription = st.dungeon.boss.name })
                    Text("보스 ${st.dungeon.boss.name}", fontWeight = FontWeight.Bold)
                    Text(st.dungeon.boss.description, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("체력", fontWeight = FontWeight.Bold)
                    Text("${"%,d".format(st.hpLeft)} / ${"%,d".format(st.maxHp)}", fontWeight = FontWeight.Bold, color = if (st.cleared) XpGreen else Danger)
                }
                LinearProgressIndicator(
                    progress = { 1f - st.progress },
                    modifier = Modifier.fillMaxWidth().height(14.dp),
                    color = Danger,
                    strokeCap = StrokeCap.Round,
                )
                if (st.cleared) {
                    Text("🎉 오늘 던전 클리어! 내일 0시에 새 던전이 열려요.", color = XpGreen, fontWeight = FontWeight.Bold)
                } else {
                    Text("지금 전투력이면 ${String.format(Locale.US, "%.1f", s.kmToClear)}km 더 달리면 클리어해요.", fontWeight = FontWeight.Medium)
                }
            }
        }
        item {
            SectionCard {
                Text("오늘 내 공격", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("%,d".format(st.damage), "오늘 피해")
                    Stat("${st.runCount}회", "공격한 러닝")
                    Stat("%,d".format(s.combatPower), "1km당 피해")
                }
                Text(
                    "피해 = 달린 거리(km) × 전투력. 같은 러닝이 월드보스도 함께 공격해요. 던전 체력은 오늘 첫 공격 때의 레벨로 정해지고(Lv.${s.level} 기준 " +
                        "${String.format(Locale.US, "%.1f", st.dungeon.hpKm)}km × ${"%,d".format(Dungeons.referencePower(s.level))}), 캐릭터마다 따로예요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard {
                Text("클리어 보상", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("🔮 옵션 부여석 ${st.dungeon.stones}개", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GoldIcon(20.dp)
                    Text(" ${"%,d".format(Dungeons.rewardGold(s.level))} 골드", color = Gold, fontWeight = FontWeight.Bold)
                }
                Text("보유 부여석 ${s.stones}개", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "옵션 부여석은 인벤토리의 장비 상세에서 써요. 부여석 1개와 골드로 장비에 추가 옵션(능력치 5종 중 하나)을 붙이고, " +
                        "붙은 옵션은 능력치나 수치를 다시 뽑을 수 있어요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard {
                Text("던전 순서", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Dungeons.all.forEach { d ->
                    val today = d == st.dungeon
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${d.boss.emoji} ${d.name}" + if (today) " (오늘)" else "", fontWeight = if (today) FontWeight.Bold else FontWeight.Normal)
                        Text("${String.format(Locale.US, "%.1f", d.hpKm)}km · 🔮${d.stones}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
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
    return "${d.toHours()}시간 ${d.toMinutesPart()}분"
}
