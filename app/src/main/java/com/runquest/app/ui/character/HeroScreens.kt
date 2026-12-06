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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.art.Palette
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.HeroSprite
import com.runquest.app.ui.components.ProfileDialog
import com.runquest.app.ui.components.RunningHero
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Gold

/**
 * 캐릭터 만들기 (처음 시작할 때, 또는 캐릭터 목록의 "새 캐릭터") / 외형 바꾸기([editing]).
 * 처음 시작이고 신체 정보가 없으면 만들기 전에 성별·키·몸무게·출생 연도 입력 창을 띄운다.
 */
@Composable
fun CharacterCreationScreen(
    first: Boolean,
    onDone: () -> Unit,
    onCancel: (() -> Unit)? = null,
    editing: HeroEntity? = null,
    viewModel: HeroViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val list by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val start = editing?.appearance ?: Appearance()
    var name by rememberSaveable { mutableStateOf("") }
    var cls by rememberSaveable { mutableStateOf(editing?.cls ?: CharacterClass.KNIGHT) }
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
                "함께 달릴 캐릭터를 만들어요. 직업은 바꿀 수 없지만, 다른 직업은 새 캐릭터로 1레벨부터 키울 수 있어요.",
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
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .border(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable { cls = c }
                                    .padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                HeroSprite(HeroLook(c, 0, appearance.copy(outfit = 0)), size = 48.dp)
                                Text(c.label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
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

        val full = (list?.heroes?.size ?: 0) >= HeroRules.MAX_HEROES && editing == null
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
            enabled = !busy && !full,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(if (editing != null) "저장" else if (first) "모험 시작" else "캐릭터 만들기") }
        if (full) Text("캐릭터는 최대 ${HeroRules.MAX_HEROES}명까지 만들 수 있어요.", color = MaterialTheme.colorScheme.error)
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

/** 캐릭터 목록: 바꾸기·새로 만들기 */
@Composable
fun HeroSelectScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    viewModel: HeroViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val list by viewModel.state.collectAsStateWithLifecycle()
    val running by viewModel.runInProgress.collectAsStateWithLifecycle()
    val s = list ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
            Text("캐릭터 바꾸기", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Text(
            "캐릭터마다 레벨·골드·아이템·러닝 기록이 따로 저장돼요. 퀘스트·업적·친구는 모든 캐릭터가 함께 씁니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (running) Text("달리는 중에는 캐릭터를 바꿀 수 없어요.", color = MaterialTheme.colorScheme.error)
        s.heroes.forEach { hero ->
            val active = hero.id == s.activeId
            SectionCard(
                Modifier.clip(RoundedCornerShape(16.dp))
                    .then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
                    .clickable(enabled = !active && !running) { viewModel.switchTo(hero.id) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeroSprite(hero.look, size = 64.dp, contentDescription = hero.title)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(hero.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text("Lv.${hero.level} · ${hero.title}", color = Gold, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GoldIcon(16.dp)
                            Text(" ${"%,d".format(hero.gold)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(
                        if (active) "사용 중" else "바꾸기",
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        Button(
            onClick = onCreate,
            enabled = s.heroes.size < HeroRules.MAX_HEROES && !running,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text("새 캐릭터 만들기 (${s.heroes.size}/${HeroRules.MAX_HEROES})") }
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
