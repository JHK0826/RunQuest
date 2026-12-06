package com.runquest.app.ui.quest

import kotlinx.coroutines.flow.flowOf
import com.runquest.app.data.repository.PetRepository
import com.runquest.app.domain.Loadout
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlendMode
import com.runquest.app.ui.components.BossSprite
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import com.runquest.app.data.repository.DungeonRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.Combat
import com.runquest.app.domain.DungeonBattle
import com.runquest.app.domain.Dungeons
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.GateState
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.GateBitmaps
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.PixelBitmap
import com.runquest.app.ui.components.RarityIcon
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.color
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold
import com.runquest.app.ui.theme.XpGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 던전 탭의 단계: 로비 → (입장) 준비 → (전투 시작) 전투 연출 → 결과 */
sealed interface DungeonPhase {
    data object Lobby : DungeonPhase
    data object Ready : DungeonPhase
    data class Fighting(val battle: DungeonBattle) : DungeonPhase
    data class Result(val battle: DungeonBattle) : DungeonPhase
}

data class DungeonUiState(
    /** 오늘 달린 거리 (모든 캐릭터) */
    val todayMeters: Double,
    /** 지금 캐릭터의 전투력 = 1km 달릴 때 주는 피해 */
    val combatPower: Int,
    val level: Int,
    val stones: Int,
    /** 오늘 입장했으면 돌파한 관문 수 */
    val enteredGates: Int?,
    /** 지금 들어가면 깎을 관문 (예상) */
    val preview: List<GateState>,
    val endsAt: Instant,
) {
    val damage: Int get() = Dungeons.damage(todayMeters, combatPower)
    val entered: Boolean get() = enteredGates != null
}

class DungeonViewModel(
    characterRepository: CharacterRepository,
    runRepository: RunRepository,
    itemRepository: ItemRepository,
    private val dungeons: DungeonRepository,
    private val clock: () -> Instant = { Instant.now() },
    petRepository: PetRepository? = null,
) : ViewModel() {
    private val _phase = MutableStateFlow<DungeonPhase>(DungeonPhase.Lobby)
    val phase: StateFlow<DungeonPhase> = _phase.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** 아직 캐릭터·기록을 읽기 전이면 null */
    val uiState: StateFlow<DungeonUiState?> = combine(
        characterRepository.observeActiveHero(),
        runRepository.observeAllRuns(), // 오늘 모든 캐릭터의 기록
        itemRepository.observeItems(),
        dungeons.observeToday(clock),
        petRepository?.observeCompanion() ?: flowOf(null),
    ) { hero, runs, items, entered, companion ->
        hero ?: return@combine null
        val level = hero.level
        val power = Loadout.combatPower(hero.cls, level, items, companion)
        val now = clock()
        val zone = ZoneId.systemDefault()
        val meters = Dungeons.todayMeters(runs.map { it.endedAt to it.distanceMeters }, now, zone)
        DungeonUiState(meters, power, level, hero.stones, entered, Dungeons.preview(meters, power, level), Dungeons.nextOpen(now, zone))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun enter() { if (uiState.value?.entered == false) _phase.value = DungeonPhase.Ready }
    fun leave() { _phase.value = DungeonPhase.Lobby }

    fun startBattle() {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            val battle = dungeons.enter(clock())
            _busy.value = false
            _phase.value = if (battle == null) DungeonPhase.Lobby else DungeonPhase.Fighting(battle)
        }
    }

    fun battleFinished() {
        (_phase.value as? DungeonPhase.Fighting)?.let { _phase.value = DungeonPhase.Result(it.battle) }
    }
}

/** 일일 던전: 하루 한 번 입장해 오늘 기록(거리 × 전투력)으로 1~6관문을 순서대로 돌파한다 */
@Composable
fun DungeonScreen(viewModel: DungeonViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    when (val p = phase) {
        DungeonPhase.Lobby -> Lobby(s, onEnter = viewModel::enter)
        DungeonPhase.Ready -> Ready(s, busy, onStart = viewModel::startBattle, onLeave = viewModel::leave)
        is DungeonPhase.Fighting -> BattleView(p.battle, onDone = viewModel::battleFinished)
        is DungeonPhase.Result -> ResultView(p.battle, s.level, onClose = viewModel::leave)
    }
}

@Composable
private fun Lobby(s: DungeonUiState, onEnter: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("오늘의 던전", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${remaining(s.endsAt)} 뒤 초기화", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val shown = if (s.entered) Dungeons.gates.mapIndexed { i, g -> GateState(g, 1, if (i < (s.enteredGates ?: 0)) 1 else 0) } else s.preview.map { it.copy(damage = 0) }
                GateTrack(shown, filled = if (s.entered) (s.enteredGates ?: 0).toFloat() else 0f)
                if (s.entered) {
                    Text("오늘 던전 도전 완료 · ${Dungeons.gates.size}관문 중 ${s.enteredGates}관문 돌파", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Text("내일 0시에 다시 입장할 수 있어요.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Stat("${Formatters.km(s.todayMeters)} km", "오늘 거리")
                        Stat("%,d".format(s.combatPower), "전투력")
                        Stat("%,d".format(s.damage), "오늘 피해")
                    }
                    Button(onClick = onEnter, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("입장하기") }
                    Text(
                        "하루 한 번 입장할 수 있어요. 입장해 전투를 시작하면 그때까지 오늘 달린 거리(모든 캐릭터) × 지금 전투력으로 1관문부터 순서대로 돌파해요. " +
                            "오늘 더 달릴 계획이면 달린 뒤에 입장하세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Dungeons.gates.forEachIndexed { i, g ->
            item {
                val cleared = s.enteredGates?.let { i < it } ?: false
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelBitmap(GateBitmaps.get(cleared), contentDescription = null, size = 32.dp)
                        BossSprite(g.boss, 48.dp, Modifier.padding(start = 4.dp))
                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                            Text("${g.number}관문 · ${g.boss.name}", fontWeight = FontWeight.Bold)
                            Text(
                                "${String.format(Locale.US, "%.1f", Dungeons.cumulativeKm(g.number))}km 지점 · 체력 ${"%,d".format(Dungeons.gateHp(g, Dungeons.referencePower(s.level)))}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("보상  🔮${g.stones}  ", fontWeight = FontWeight.Medium)
                        GoldIcon(16.dp)
                        Text(" ${"%,d".format(Dungeons.rewardGold(g, s.level))}", color = Gold, fontWeight = FontWeight.Medium)
                        g.itemRarity?.let { Text("  + ${it.label} 이상 장비", color = it.color, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        item {
            Text(
                "관문 체력 = 관문 길이(km) × 기준 전투력(40 × 레벨 + 60, 입장한 캐릭터 레벨). 장비 없이 레벨만 올린 캐릭터는 2.5km에서 1관문, 16km에서 6관문을 돌파해요. " +
                    "보상은 입장한 캐릭터가 받아요. 보유 부여석 ${s.stones}개.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Ready(s: DungeonUiState, busy: Boolean, onStart: () -> Unit, onLeave: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionCard {
            Text("던전 입구", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            GateTrack(s.preview.map { it.copy(damage = 0) }, filled = 0f, highlight = 0)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val first = Dungeons.gates.first()
                BossSprite(first.boss, 144.dp)
                Text("1관문 · ${first.boss.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(first.boss.description, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("오늘의 공격", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "${Formatters.km(s.todayMeters)} km × 전투력 ${"%,d".format(s.combatPower)} = ${"%,d".format(s.damage)} 피해",
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Button(onClick = onStart, enabled = !busy, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("⚔️ 전투 시작", style = MaterialTheme.typography.titleMedium) }
        OutlinedButton(onClick = onLeave, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("나가기") }
        Text(
            "전투를 시작하면 오늘은 다시 입장할 수 없어요. 보상은 전투를 시작하는 순간 저장돼요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

/** 떠오르는 피해 숫자 */
private data class FloatingHit(val id: Int, val text: String, val dx: Float)

/**
 * 전투 연출: 바가 관문을 하나씩 밀고 나가는 동안 보스가 흔들리고 피해 숫자가 떠오르며,
 * 관문을 돌파하면 화면이 번쩍이고 파편이 터지며 문이 열린다. 피해가 다하면 그 관문에서 멈춘다.
 */
@Composable
private fun BattleView(battle: DungeonBattle, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    val pop = remember { Animatable(1f) }
    val hitFlash = remember { Animatable(0f) }
    var current by remember { mutableIntStateOf(0) }
    var opened by remember { mutableIntStateOf(0) }
    var banner by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val hits = remember { mutableStateListOf<FloatingHit>() }
    var hitId by remember { mutableIntStateOf(0) }

    LaunchedEffect(battle) {
        delay(500)
        for ((i, g) in battle.gates.withIndex()) {
            current = i
            if (g.damage <= 0) break
            banner = null
            val duration = (1_100 * g.progress).toInt().coerceAtLeast(300)
            // 공격: 흔들림과 피해 숫자를 띄우며 바를 민다
            val attacks = launch {
                val per = (g.damage / 3).coerceAtLeast(1)
                repeat(3) { n ->
                    hits.add(FloatingHit(hitId++, "-${"%,d".format(if (n == 2) g.damage - per * 2 else per)}", listOf(-40f, 30f, -10f)[n]))
                    launch { hitFlash.snapTo(0.85f); hitFlash.animateTo(0f, tween(220)) }
                    shake.animateTo(1f, tween(60)); shake.animateTo(-1f, tween(80)); shake.animateTo(0f, tween(60))
                    delay((duration / 3L - 200).coerceAtLeast(60))
                }
            }
            progress.animateTo(i + g.progress, tween(duration, easing = LinearEasing))
            attacks.join()
            if (g.cleared) {
                opened = i + 1
                banner = "${g.gate.number}관문 돌파!"
                launch { flash.snapTo(0.7f); flash.animateTo(0f, tween(350)) }
                launch { burst.snapTo(0f); burst.animateTo(1f, tween(600)) }
                pop.snapTo(1.6f); pop.animateTo(1f, tween(300))
                delay(450)
            } else {
                banner = "${g.gate.number}관문에서 멈췄어요"
                delay(900)
                break
            }
        }
        if (battle.allCleared) { banner = "🎉 던전 정복!"; delay(800) }
        delay(400)
        onDone()
    }

    val g = battle.gates[current]
    val dealtInGate = ((progress.value - current).coerceIn(0f, 1f) * g.hp).toInt()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionCard {
                GateTrack(
                    battle.gates.mapIndexed { i, st -> st.copy(damage = if (i < opened) st.hp else 0) },
                    filled = progress.value,
                    highlight = current,
                    burstIndex = opened - 1,
                    burstProgress = burst.value,
                    popScale = pop.value,
                )
            }
            // 보스
            Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                BossSprite(
                    g.gate.boss,
                    192.dp,
                    modifier = Modifier.offset(x = (shake.value * 10).dp),
                    alpha = if (current < opened) 0.25f else 1f,
                    // 맞을 때 하얗게 번쩍
                    colorFilter = if (hitFlash.value > 0f) ColorFilter.tint(Color.White.copy(alpha = hitFlash.value), BlendMode.SrcAtop) else null,
                )
                hits.forEach { h -> FloatingDamage(h, onGone = { hits.remove(h) }) }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${g.gate.number}관문 · ${g.gate.boss.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("체력", fontWeight = FontWeight.Bold)
                    Text("${"%,d".format((g.hp - dealtInGate).coerceAtLeast(0))} / ${"%,d".format(g.hp)}", fontWeight = FontWeight.Bold, color = Danger)
                }
                LinearProgressIndicator(
                    progress = { 1f - dealtInGate / g.hp.toFloat().coerceAtLeast(1f) },
                    modifier = Modifier.fillMaxWidth().height(12.dp),
                    color = Danger,
                    strokeCap = StrokeCap.Round,
                )
            }
            banner?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = if (it.contains("멈췄")) MaterialTheme.colorScheme.onSurfaceVariant else Gold,
                    modifier = Modifier.fillMaxWidth().scale(pop.value.coerceAtMost(1.2f)),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDone, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("건너뛰기") }
        }
        // 돌파할 때 번쩍임
        if (flash.value > 0f) Box(Modifier.matchParentSize().background(Color.White.copy(alpha = flash.value)))
    }
}

@Composable
private fun FloatingDamage(h: FloatingHit, onGone: () -> Unit) {
    val rise = remember(h.id) { Animatable(0f) }
    LaunchedEffect(h.id) { rise.animateTo(1f, tween(700)); onGone() }
    Text(
        h.text,
        color = Danger,
        fontWeight = FontWeight.Black,
        fontSize = 26.sp,
        modifier = Modifier.offset(x = h.dx.dp, y = (-20 - 70 * rise.value).dp).alpha(1f - rise.value),
    )
}

@Composable
private fun ResultView(battle: DungeonBattle, level: Int, onClose: () -> Unit) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard {
                Text(if (battle.allCleared) "🎉 던전 정복!" else "전투 결과", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                GateTrack(battle.gates, filled = battle.filledSegments)
                Text(
                    "${battle.gates.size}관문 중 ${battle.clearedCount}관문 돌파",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Text(
                    "${Formatters.km(battle.distanceMeters)} km × 전투력 ${"%,d".format(battle.combatPower)} = ${"%,d".format(battle.damage)} 피해",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
        item {
            SectionCard {
                battle.gates.forEach { st ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${if (st.cleared) "⭕" else "❌"} ${st.gate.number}관문 ")
                        BossSprite(st.gate.boss, 24.dp, alpha = if (st.cleared) 1f else 0.5f, contentDescription = null)
                        Text(
                            " ${st.gate.boss.name}" + if (st.cleared) "  🔮${st.gate.stones} · ${"%,d".format(Dungeons.rewardGold(st.gate, level))}G" else "",
                            fontWeight = if (st.cleared) FontWeight.Medium else FontWeight.Normal,
                            color = if (st.cleared) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item {
            SectionCard {
                Text("받은 보상", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (battle.clearedCount == 0) {
                    Text("돌파한 관문이 없어 보상이 없어요. 내일은 더 달리고 입장해 보세요!", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🔮 옵션 부여석 ${battle.reward.stones}개 · ", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        GoldIcon(18.dp)
                        Text(" ${"%,d".format(battle.reward.gold)} 골드", color = Gold, fontWeight = FontWeight.Bold)
                    }
                    battle.reward.items.forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RarityIcon(d.template, d.rarity, d.level, 32.dp)
                            Text("  ${d.displayName}", color = d.rarity.color, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        item { Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("확인") } }
    }
}

/**
 * 관문 트랙: 긴 바 위에 o-o-o-x-x-x 노드(회색)와 그 위 관문 아이콘.
 * 바는 왼쪽 끝 → 1관문 → … → 6관문 순서로 [filled] 구간만큼 진하게 채운다.
 * @param highlight 테두리를 강조할 관문 (지금 싸우는 관문)
 * @param burstIndex 파편이 터지는 관문, [burstProgress] 0→1 로 퍼진다
 */
@Composable
private fun GateTrack(
    gates: List<GateState>,
    filled: Float,
    highlight: Int? = gates.indexOfFirst { !it.cleared }.takeIf { it >= 0 && filled > 0f },
    burstIndex: Int = -1,
    burstProgress: Float = 1f,
    popScale: Float = 1f,
) {
    val n = gates.size
    val base = MaterialTheme.colorScheme.outlineVariant
    val fill = MaterialTheme.colorScheme.onSurfaceVariant
    val nodeEmpty = MaterialTheme.colorScheme.surface
    val onNode = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${n}관문 중 ${gates.count { it.cleared }}관문 돌파 " + gates.joinToString(" ") { if (it.cleared) "O" else "X" }
        },
    ) {
        Box(Modifier.fillMaxWidth()) {
            Canvas(Modifier.fillMaxWidth().height(76.dp)) {
                val cell = size.width / n
                val y = 58.dp.toPx()
                val stroke = 6.dp.toPx()
                val end = cell * (n - 0.5f)
                drawLine(base, Offset(0f, y), Offset(end, y), strokeWidth = stroke, cap = StrokeCap.Round)
                fun xAt(seg: Float): Float = if (seg <= 1f) seg * (cell / 2) else cell / 2 + (seg - 1f) * cell
                if (filled > 0f) drawLine(fill, Offset(0f, y), Offset(xAt(filled.coerceAtMost(n.toFloat())), y), strokeWidth = stroke, cap = StrokeCap.Round)
                // 관문 돌파 파편
                if (burstIndex in 0 until n && burstProgress < 1f) {
                    val cx = cell * (burstIndex + 0.5f)
                    val cy = 18.dp.toPx()
                    val r = 40.dp.toPx() * burstProgress
                    repeat(12) { k ->
                        val a = 2 * PI * k / 12
                        drawCircle(
                            color = if (k % 2 == 0) Color(0xFFF2BC3A) else Color(0xFFE2CC9E),
                            radius = 3.dp.toPx() * (1 - burstProgress) + 1f,
                            center = Offset(cx + (cos(a) * r).toFloat(), cy + (sin(a) * r).toFloat()),
                            alpha = 1f - burstProgress,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth()) {
                gates.forEachIndexed { i, g ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        PixelBitmap(
                            GateBitmaps.get(g.cleared),
                            contentDescription = null,
                            size = 32.dp,
                            modifier = if (i == burstIndex) Modifier.scale(popScale) else Modifier,
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(
                            Modifier.size(26.dp)
                                .background(if (g.cleared) fill else nodeEmpty, CircleShape)
                                .border(2.dp, if (i == highlight) accent else fill, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (g.cleared) "O" else "X",
                                color = if (g.cleared) onNode else fill,
                                fontWeight = FontWeight.Black,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            gates.forEach { g ->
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
