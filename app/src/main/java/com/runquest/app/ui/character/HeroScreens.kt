package com.runquest.app.ui.character

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.AppearanceOptions
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.HeroLook
import com.runquest.app.domain.HeroRules
import com.runquest.app.domain.LevelSystem
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.art.Palette
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.HeroSprite
import com.runquest.app.ui.components.ProfileDialog
import com.runquest.app.ui.components.RunningHero
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Gold

/**
 * 캐릭터 만들기 (처음 시작할 때, 또는 캐릭터 목록의 빈 직업 칸) / 외형 바꾸기([editing]).
 * 직업마다 캐릭터는 1명이라, 이미 키우는 직업은 고를 수 없다. [initialClass] 는 캐릭터 목록에서 누른 직업.
 * 처음 시작이고 신체 정보가 없으면 만들기 전에 성별·키·몸무게·출생 연도 입력 창을 띄운다.
 */
@Composable
fun CharacterCreationScreen(
    first: Boolean,
    onDone: () -> Unit,
    onCancel: (() -> Unit)? = null,
    editing: HeroEntity? = null,
    initialClass: CharacterClass? = null,
    viewModel: HeroViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val list by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val start = editing?.appearance ?: Appearance()
    var name by rememberSaveable { mutableStateOf("") }
    var cls by rememberSaveable { mutableStateOf(editing?.cls ?: initialClass ?: CharacterClass.KNIGHT) }
    // 이미 키우는 직업 (만들기에서만). 고른 직업이 이미 있으면 남은 직업 중 첫 번째로 바꾼다.
    val taken = if (editing == null) list?.heroes?.map { it.cls }?.toSet().orEmpty() else emptySet()
    val available = CharacterClass.entries.filter { it !in taken }
    LaunchedEffect(taken) {
        if (editing == null && cls in taken) available.firstOrNull()?.let { cls = it }
    }
    var skin by rememberSaveable { mutableStateOf(start.skin) }
    var face by rememberSaveable { mutableStateOf(start.face) }
    var hairStyle by rememberSaveable { mutableStateOf(start.hairStyle) }
    var hairColor by rememberSaveable { mutableStateOf(start.hairColor) }
    var outfit by rememberSaveable { mutableStateOf(start.outfit) }
    var askProfile by rememberSaveable { mutableStateOf(false) }
    val appearance = Appearance(skin, face, hairStyle, hairColor, outfit)
    val tier = editing?.look?.tier ?: 0

    fun create(profile: com.runquest.app.domain.BodyProfile?) =
        viewModel.create(name, cls, appearance, profile) { ok -> if (ok) onDone() }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            onCancel?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") } }
            Text(
                if (editing != null) "외형 바꾸기" else "캐릭터 만들기",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        if (first) {
            Text(
                "함께 달릴 캐릭터를 만들어요. 직업은 바꿀 수 없지만, 다른 직업도 직업마다 1명씩 새 캐릭터로 1레벨부터 키울 수 있어요.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // 미리보기: 달리는 모습 + 칭호 단계별 복장
        SectionCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
                RunningHero(HeroLook(cls, tier, appearance), running = true, size = 128.dp, contentDescription = "캐릭터 미리보기")
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0 to "견습", 2 to "숙련", 4 to "영웅").forEach { (t, label) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                HeroSprite(HeroLook(cls, t, appearance), size = 40.dp)
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Text("칭호가 오르면 복장이 바뀌어요", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (editing == null) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(HeroRules.NAME_MAX) },
                label = { Text("캐릭터 이름 (최대 ${HeroRules.NAME_MAX}자)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SectionCard {
                Text("직업", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                CharacterClass.entries.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { c ->
                            val selected = c == cls
                            val owned = c in taken
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable(enabled = !owned) { cls = c }
                                    .alpha(if (owned) 0.4f else 1f)
                                    .padding(6.dp)
                                    .semantics { if (owned) contentDescription = "${c.label} (이미 있음)" },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                HeroSprite(HeroLook(c, 0, appearance.copy(outfit = 0)), size = 48.dp)
                                Text(c.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                if (owned) Text("이미 있음", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Text("직업마다 캐릭터는 1명만 키울 수 있어요.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(cls.description, fontWeight = FontWeight.SemiBold)
                Text("주 스탯 ${cls.primary.label} · 부 스탯 ${cls.secondary.label}", style = MaterialTheme.typography.bodySmall)
                Text("패시브 「${cls.passive.name}」 ${cls.passive.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        SectionCard {
            Text("외형", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OptionLabel("피부")
            Swatches(AppearanceOptions.skins.indices.map { Palette.skins[it].base }, AppearanceOptions.skins, skin) { skin = it }
            OptionLabel("얼굴")
            Chips(AppearanceOptions.faces, face) { face = it }
            OptionLabel("머리 모양")
            Chips(AppearanceOptions.hairStyles, hairStyle) { hairStyle = it }
            OptionLabel("머리 색")
            Swatches(AppearanceOptions.hairColors.indices.map { Palette.hairs[it].base }, AppearanceOptions.hairColors, hairColor) { hairColor = it }
            OptionLabel("${cls.label} 복장 색")
            val outfitNames = AppearanceOptions.outfits(cls)
            Swatches(outfitNames.indices.map { Palette.outfit(cls, it).base }, outfitNames, outfit) { outfit = it }
        }

        // 남은 직업이 없거나(모든 직업에 캐릭터가 있음) 최대 인원이면 더 만들 수 없다
        val full = editing == null && list != null && (available.isEmpty() || list!!.heroes.size >= HeroRules.MAX_HEROES)
        Button(
            onClick = {
                val loaded = list
                when {
                    editing != null -> viewModel.updateLook(appearance, onDone)
                    // 아직 불러오는 중: 신체 정보가 있는지, 수집에 동의했는지 모르니 누름을 무시한다
                    // (동의하지 않은 사용자에게 신체 정보 입력 창을 띄우지 않도록)
                    loaded == null -> Unit
                    loaded.profile == null && loaded.bodyConsent -> askProfile = true
                    else -> create(null)
                }
            },
            enabled = !busy && !full && cls !in taken,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(if (editing != null) "저장" else if (first) "모험 시작" else "캐릭터 만들기") }
        if (full) Text("모든 직업의 캐릭터가 있어요. 직업마다 캐릭터는 1명만 키울 수 있어요.", color = MaterialTheme.colorScheme.error)
        onCancel?.let { OutlinedButton(onClick = it, modifier = Modifier.fillMaxWidth()) { Text("취소") } }
    }

    if (askProfile) {
        ProfileDialog(
            initial = null,
            title = "모험가 등록",
            message = "소모 칼로리와 기초대사량 계산에 쓰여요. 처음 한 번만 입력하면 모든 캐릭터가 함께 씁니다.",
            confirmLabel = "모험 시작",
            onSave = { askProfile = false; create(it) },
            onDismiss = { askProfile = false },
        )
    }
}

@Composable
private fun OptionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Swatches(colors: List<Int>, names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        colors.forEachIndexed { i, c ->
            val on = i == selected
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Color(c))
                    .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { onSelect(i) }
                    .semantics { contentDescription = names[i] + if (on) " (선택됨)" else "" },
            )
        }
    }
}

@Composable
private fun Chips(names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    names.withIndex().chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (i, label) ->
                FilterChip(selected = i == selected, onClick = { onSelect(i) }, label = { Text(label) }, modifier = Modifier.weight(1f))
            }
        }
    }
}

/**
 * 캐릭터 목록: 직업마다 한 칸. 키우는 직업은 캐릭터 상태(레벨·칭호·경험치·골드)와 바꾸기·초기화,
 * 키우지 않은 직업은 "캐릭터를 만들어주세요!" (누르면 그 직업으로 만들기).
 * 예전 버전에서 같은 직업 캐릭터를 여러 명 만들었으면 그 칸에 모두 보이고, 하나만 남기도록 안내한다.
 */
@Composable
fun HeroSelectScreen(
    onBack: () -> Unit,
    onCreate: (CharacterClass) -> Unit,
    viewModel: HeroViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val list by viewModel.state.collectAsStateWithLifecycle()
    val running by viewModel.runInProgress.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var confirmId by rememberSaveable { mutableStateOf<Long?>(null) }
    val s = list ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val byClass = s.heroes.groupBy { it.cls }
    val duplicates = CharacterClass.entries.filter { (byClass[it]?.size ?: 0) > 1 }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
            Text("캐릭터 목록", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${byClass.size}/${CharacterClass.entries.size} 직업", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "직업마다 캐릭터 1명을 키울 수 있어요. 캐릭터마다 레벨·골드·아이템·펫·러닝 기록이 따로 저장되고, 퀘스트·업적·친구는 모든 캐릭터가 함께 씁니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (running) Text("달리는 중에는 캐릭터를 바꾸거나 초기화할 수 없어요.", color = MaterialTheme.colorScheme.error)
        if (duplicates.isNotEmpty()) {
            SectionCard {
                Text("⚠️ 같은 직업 캐릭터가 여러 명 있어요", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                Text(
                    duplicates.joinToString { "${it.label} ${byClass.getValue(it).size}명" } +
                        ". 이제 직업마다 1명만 키울 수 있어요. 남길 캐릭터를 정하고 나머지는 초기화해 주세요. " +
                        "정리하기 전에도 모든 캐릭터로 달릴 수 있어요.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        CharacterClass.entries.forEach { cls ->
            val heroes = byClass[cls].orEmpty()
            if (heroes.isEmpty()) {
                EmptyClassCard(cls, enabled = !running) { onCreate(cls) }
            } else {
                heroes.forEach { hero ->
                    HeroCard(
                        hero = hero,
                        active = hero.id == s.activeId,
                        duplicate = heroes.size > 1,
                        enabled = !running && !busy,
                        onSwitch = { viewModel.switchTo(hero.id) },
                        onReset = { confirmId = hero.id },
                    )
                }
            }
        }
    }

    val target = s.heroes.firstOrNull { it.id == confirmId }
    if (target != null) {
        val last = s.heroes.size == 1
        AlertDialog(
            onDismissRequest = { confirmId = null },
            title = { Text("캐릭터 초기화") },
            text = {
                Text(
                    "「${target.name}」(${target.cls.label} Lv.${target.level})을(를) 초기화할까요?\n\n" +
                        "이 캐릭터의 레벨·골드·장비 아이템·펫·알·러닝 기록이 모두 지워지고 되돌릴 수 없어요. " +
                        "클라우드에 저장된 이 캐릭터의 데이터와 랭킹 기록도 함께 지워져요. 퀘스트·업적·친구는 그대로예요.\n\n" +
                        if (last) "남은 캐릭터가 없으니, 초기화한 뒤 새 캐릭터를 만들어요." else "초기화하면 ${target.cls.label} 칸이 비고, 다시 1레벨부터 만들 수 있어요.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { confirmId = null; viewModel.deleteHero(target.id) },
                    enabled = !running && !busy,
                ) { Text("초기화", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmId = null }) { Text("취소") } },
        )
    }
}

/** 키우는 직업 칸: 캐릭터 상태와 바꾸기·초기화 */
@Composable
private fun HeroCard(
    hero: HeroEntity,
    active: Boolean,
    duplicate: Boolean,
    enabled: Boolean,
    onSwitch: () -> Unit,
    onReset: () -> Unit,
) {
    val info = LevelSystem.levelInfo(hero.totalXp)
    SectionCard(
        Modifier.clip(RoundedCornerShape(16.dp))
            .then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(enabled = !active && enabled, onClick = onSwitch),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroSprite(hero.look, size = 64.dp, contentDescription = hero.title)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(hero.cls.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(hero.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("Lv.${info.level} · ${hero.title}", color = Gold, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(progress = { info.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (info.isMaxLevel) "최대 레벨" else "다음 레벨까지 ${"%,d".format(info.xpForNextLevel - info.xpIntoLevel)} XP · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    GoldIcon(14.dp)
                    Text(" ${"%,d".format(hero.gold)}", style = MaterialTheme.typography.bodySmall)
                }
                if (duplicate) Text("같은 직업 캐릭터가 또 있어요", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (active) "사용 중" else "바꾸기",
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = onReset, enabled = enabled) {
                    Text("초기화", color = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** 키우지 않은 직업 칸: 누르면 그 직업으로 캐릭터 만들기 */
@Composable
private fun EmptyClassCard(cls: CharacterClass, enabled: Boolean, onCreate: () -> Unit) {
    SectionCard(
        Modifier.clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onCreate),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.alpha(0.35f)) { HeroSprite(HeroLook(cls, 0, Appearance()), size = 64.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(cls.label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text("캐릭터를 만들어주세요!", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                Text(cls.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("만들기", color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
        }
    }
}

/** 외형 바꾸기: 지금 캐릭터를 불러와 만들기 화면을 수정 모드로 연다 */
@Composable
fun EditLookScreen(onDone: () -> Unit, viewModel: HeroViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val list by viewModel.state.collectAsStateWithLifecycle()
    val hero = list?.let { s -> s.heroes.firstOrNull { it.id == s.activeId } } ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    CharacterCreationScreen(first = false, onDone = onDone, onCancel = onDone, editing = hero, viewModel = viewModel)
}
