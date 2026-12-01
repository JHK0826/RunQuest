package com.runquest.app.ui.quest

import com.runquest.app.ui.components.PixelBitmap
import com.runquest.app.ui.components.GateBitmaps
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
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
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.GateState
import com.runquest.app.ui.components.color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
    /** 오늘 총 러닝 거리 (모든 캐릭터) */
    val todayMeters: Double,
    /** 지금 전투력 = 1km 달릴 때 주는 피해 */
    val combatPower: Int,
    val level: Int,
    val stones: Int,
) {
    /** 다음 관문을 돌파하려면 더 달려야 하는 거리(km, 지금 전투력 기준) */
    val kmToNext: Double? get() = status.current?.let { g -> if (combatPower <= 0) null else (g.hp - g.damage) / combatPower.toDouble() }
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
        runRepository.observeAllRuns(), // 오늘 모든 캐릭터의 기록
        itemRepository.observeItems(),
    ) { hero, runs, items ->
        hero ?: return@combine null
        val level = hero.level
        val power = Combat.compute(hero.cls, level, ClassGrowth.baseStats(hero.cls, level) + Equipment.totalBonus(items)).combatPower
        val now = clock()
        val zone = ZoneId.systemDefault()
        val today = Dungeons.day(now, zone)
        val meters = runs.filter { Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate() == today }.sumOf { it.distanceMeters }
        DungeonUiState(Dungeons.status(runs.map { it.toDungeonInput() }, level, now, zone), meters, power, level, hero.stones)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** 일일 던전: 오늘 기록(모든 캐릭터)의 피해로 1~6관문을 순서대로 돌파하고, 관문마다 보상을 하루 한 번씩 받는다 */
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
                    Text("${remaining(st.endsAt)} 뒤 초기화", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                GateTrack(st)
                Text("${st.gates.size}관문 중 ${st.clearedCount}관문 돌파", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Stat("${Formatters.km(s.todayMeters)} km", "오늘 거리")
                    Stat("%,d".format(st.totalDamage), "오늘 피해")
                    Stat("%,d".format(s.combatPower), "1km당 피해")
                }
                when {
                    st.allCleared -> Text("🎉 오늘 던전을 모두 돌파했어요! 내일 0시에 다시 1관문부터 시작해요.", color = XpGreen, fontWeight = FontWeight.Bold)
                    else -> s.kmToNext?.let { km ->
                        Text(
                            "지금 전투력이면 ${String.format(Locale.US, "%.1f", km)}km 더 달리면 ${st.current!!.gate.number}관문 ${st.current!!.gate.boss.name}을(를) 돌파해요.",
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Text(
                    "오늘 모든 캐릭터의 러닝 피해(거리 × 그때 전투력)를 더해 1관문부터 순서대로 깎아요. 앞 관문을 돌파해야 다음 관문에 피해가 들어가요. " +
                        "관문 보상은 하루 한 번씩, 그 관문을 돌파한 러닝의 캐릭터가 받아요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        st.gates.forEach { g -> item { GateCard(g, st.current?.gate == g.gate, s.level) } }
        item {
            SectionCard {
                Text("관문 체력", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "관문 체력 = 관문 길이(km) × 기준 전투력 ${"%,d".format(st.referencePower)}. 기준 전투력은 오늘 첫 러닝 때의 레벨로 정해져요(40 × 레벨 + 60). " +
                        "장비 없이 레벨만 올린 캐릭터는 2.5km 지점에서 1관문, 16km 지점에서 6관문을 돌파하고, 장비가 좋을수록 더 일찍 돌파해요. " +
                        "보유 부여석 ${s.stones}개 — 인벤토리의 장비 상세에서 추가 옵션에 써요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GateCard(g: GateState, current: Boolean, level: Int) {
    SectionCard(
        if (current) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f), RoundedCornerShape(16.dp)) else Modifier,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (g.cleared) "⭕" else "❌", fontSize = 22.sp, modifier = Modifier.width(36.dp))
            Text(g.gate.boss.emoji, fontSize = 28.sp, modifier = Modifier.semantics { contentDescription = g.gate.boss.name })
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("${g.gate.number}관문 · ${g.gate.boss.name}", fontWeight = FontWeight.Bold)
                Text(
                    "${String.format(Locale.US, "%.1f", Dungeons.cumulativeKm(g.gate.number))}km 지점 · 체력 ${"%,d".format(g.hp)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(if (g.cleared) "돌파" else if (current) "공격 중" else "", color = if (g.cleared) XpGreen else Danger, fontWeight = FontWeight.Bold)
        }
        if (!g.cleared) {
            LinearProgressIndicator(
                progress = { 1f - g.progress },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = Danger,
                strokeCap = StrokeCap.Round,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("보상  🔮${g.gate.stones}  ", fontWeight = FontWeight.Medium)
            GoldIcon(16.dp)
            Text(" ${"%,d".format(Dungeons.rewardGold(g.gate, level))}", color = Gold, fontWeight = FontWeight.Medium)
            g.gate.itemRarity?.let { Text("  + ${it.label} 이상 장비", color = it.color, fontWeight = FontWeight.Bold) }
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

/**
 * 관문 트랙: 긴 바 위에 o-o-o-x-x-x 노드(회색)와 그 위 관문 아이콘.
 * 바는 왼쪽 끝 → 1관문 → … → 6관문 순서로, 오늘 피해만큼 진하게 채운다 (지금 관문은 깎은 만큼 일부).
 */
@Composable
private fun GateTrack(st: DungeonStatus) {
    val n = st.gates.size
    val filledSegments = st.gates.sumOf { g -> g.progress.toDouble() }.toFloat() // 돌파한 관문 1씩 + 지금 관문 일부
    val base = MaterialTheme.colorScheme.outlineVariant
    val filled = MaterialTheme.colorScheme.onSurfaceVariant
    val nodeFill = MaterialTheme.colorScheme.onSurfaceVariant
    val nodeEmpty = MaterialTheme.colorScheme.surface
    val onNode = MaterialTheme.colorScheme.surface
    val current = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${n}관문 중 ${st.clearedCount}관문 돌파 " + st.gates.joinToString(" ") { if (it.cleared) "O" else "X" }
        },
    ) {
        Box(Modifier.fillMaxWidth()) {
            // 바: 노드 중심(칸 가운데)을 잇는다. 왼쪽 끝에서 1관문까지가 1관문 구간
            Canvas(Modifier.fillMaxWidth().height(76.dp)) {
                val cell = size.width / n
                val y = 58.dp.toPx()
                val stroke = 6.dp.toPx()
                val start = 0f
                val end = cell * (n - 0.5f)
                drawLine(base, Offset(start, y), Offset(end, y), strokeWidth = stroke, cap = StrokeCap.Round)
                // 구간 i: i=0 은 왼쪽 끝 → 1관문 중심(cell/2), 그 뒤로는 칸 하나씩
                fun xAt(segments: Float): Float = if (segments <= 1f) segments * (cell / 2) else cell / 2 + (segments - 1f) * cell
                if (filledSegments > 0f) drawLine(filled, Offset(start, y), Offset(xAt(filledSegments), y), strokeWidth = stroke, cap = StrokeCap.Round)
            }
            Row(Modifier.fillMaxWidth()) {
                st.gates.forEach { g ->
                    val isCurrent = st.current == g
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        PixelBitmap(GateBitmaps.get(g.cleared), contentDescription = null, size = 32.dp)
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier.size(26.dp)
                                .background(if (g.cleared) nodeFill else nodeEmpty, CircleShape)
                                .border(2.dp, if (isCurrent) current else nodeFill, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (g.cleared) "O" else "X",
                                color = if (g.cleared) onNode else nodeFill,
                                fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            st.gates.forEach { g ->
                Text(
                    "${g.gate.number}관문",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
