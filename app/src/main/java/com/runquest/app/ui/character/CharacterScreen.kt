package com.runquest.app.ui.character

import androidx.compose.ui.text.style.TextAlign
import com.runquest.app.BuildConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterTier
import com.runquest.app.domain.StatType
import com.runquest.app.data.db.HeroEntity
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import com.runquest.app.domain.ExperienceCalculator
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.LevelSystem
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.ui.components.HeroSprite
import com.runquest.app.ui.components.EmptySlotIcon
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.ItemIcon
import com.runquest.app.ui.components.PetIcon
import com.runquest.app.domain.Pet
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.runquest.app.ui.components.ProfileDialog
import com.runquest.app.ui.components.color
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.StatItem
import com.runquest.app.ui.components.XpBar
import com.runquest.app.ui.theme.Gold
import com.runquest.app.ui.theme.XpGreen
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import java.time.LocalDate
import java.util.Locale

@Composable
fun CharacterScreen(
    onOpenInventory: () -> Unit = {},
    /** 동행 펫 카드: 인벤토리의 펫 칸으로 간다 */
    onOpenPets: () -> Unit = {},
    onOpenHeroes: () -> Unit = {},
    onEditLook: () -> Unit = {},
    viewModel: CharacterViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var editing by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onOpenHeroes) {
                Icon(Icons.Default.People, null, Modifier.size(20.dp))
                Text("  캐릭터 (${s.heroCount})")
            }
        }
        if (s.duplicateClasses.isNotEmpty()) {
            SectionCard(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenHeroes)) {
                Text("⚠️ 같은 직업 캐릭터가 여러 명 있어요 (${s.duplicateClasses.joinToString()})", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                Text("이제 직업마다 1명만 키울 수 있어요. 캐릭터 목록에서 남길 캐릭터를 정하고 나머지는 초기화해 주세요.", style = MaterialTheme.typography.bodySmall)
            }
        }
        // 캐릭터 카드
        SectionCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(144.dp).background(
                        Brush.radialGradient(listOf(MaterialTheme.colorScheme.primaryContainer, Color.Transparent)),
                        CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) { HeroSprite(s.hero.look, size = 128.dp, contentDescription = "${s.hero.title} 캐릭터") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "이름 변경", Modifier.size(18.dp)) }
                }
                Text("Lv.${s.levelInfo.level} · ${s.hero.title}", color = Gold, fontWeight = FontWeight.SemiBold)
                Text(
                    "${s.hero.cls.label} · 주 스탯 ${s.hero.cls.primary.label} · 부 스탯 ${s.hero.cls.secondary.label}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("누적 경험치 ${s.totalXp} XP", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            XpBar(s.levelInfo)
            LevelSystem.nextTier(s.levelInfo.level)?.let { NextTierHint(s.hero, it) }
            OutlinedButton(onClick = onEditLook, modifier = Modifier.fillMaxWidth()) { Text("외형 바꾸기") }
        }

        StatusCard(s)
        DetailCard(s)
        EquipmentCard(s, onOpenInventory)
        CompanionCard(s.companion, onOpenPets)
        BodyCard(s.profile, s.bodyConsent, onEdit = { editingProfile = true }, onConsent = { viewModel.consentBodyInfo(); editingProfile = true })

        // 개인 기록
        SectionCard {
            Text("모험 기록", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatItem(Formatters.km(s.records.totalDistanceMeters), "누적 km", valueSize = 20)
                StatItem("${s.records.runCount}", "러닝 횟수", valueSize = 20)
                StatItem("${s.records.longestStreakDays}일", "최장 연속", valueSize = 20)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatItem(Formatters.km(s.records.longestRunMeters), "최장 km", valueSize = 20)
                StatItem(Formatters.pace(s.records.bestPaceSecPerKm), "최고 페이스", valueSize = 20)
                StatItem(Formatters.duration(s.records.totalActiveMillis), "총 시간", valueSize = 20)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatItem(Formatters.kcal(s.records.totalCaloriesKcal), "누적 kcal", valueSize = 20)
                StatItem(Formatters.kcal(s.records.maxRunCaloriesKcal), "최대 kcal (1회)", valueSize = 20)
            }
        }

        // 경험치 규칙 안내
        SectionCard {
            Text("경험치 규칙", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "1km 당 ${ExperienceCalculator.XP_PER_KM} XP × 평균 페이스 배율",
                style = MaterialTheme.typography.bodyMedium,
            )
            var lower = 0.0
            ExperienceCalculator.paceBands.forEach { band ->
                val range = if (band.maxPaceSecPerKm.isInfinite()) "${Formatters.pace(lower)} 이상"
                else if (lower == 0.0) "${Formatters.pace(band.maxPaceSecPerKm)} 미만"
                else "${Formatters.pace(lower)} ~ ${Formatters.pace(band.maxPaceSecPerKm)}"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${band.label}  ($range)")
                    Text("×${band.multiplier}", fontWeight = FontWeight.Bold)
                }
                lower = band.maxPaceSecPerKm
            }
            Text(
                "※ GPS 정확도가 낮은 좌표와 시속 23km 를 넘는 구간(자전거·차량 의심)은 거리에서 제외됩니다.\n" +
                    "※ 소모 칼로리 = MET(평균 속도) × 몸무게(kg) × 운동 시간(h). MET 은 운동 강도 지표로, 빠를수록 큽니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(
            "RunQuest v${BuildConfig.VERSION_NAME}",
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (editingProfile) {
        ProfileDialog(
            initial = s.profile,
            onSave = { viewModel.updateProfile(it); editingProfile = false },
            onDismiss = { editingProfile = false },
        )
    }

    if (editing) {
        var text by remember { mutableStateOf(s.name) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("캐릭터 이름") },
            text = {
                OutlinedTextField(value = text, onValueChange = { text = it.take(12) }, singleLine = true)
            },
            confirmButton = { TextButton(onClick = { viewModel.rename(text); editing = false }) { Text("저장") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("취소") } },
        )
    }
}

/** 다음 칭호와 그때의 모습 미리보기 */
@Composable
private fun NextTierHint(hero: HeroEntity, next: CharacterTier) {
    val title = next.title(hero.cls)
    Row(verticalAlignment = Alignment.CenterVertically) {
        HeroSprite(hero.look.copy(tier = LevelSystem.tiers.indexOf(next)), size = 32.dp)
        Text(
            "  Lv.${next.minLevel}에 '$title'${withRo(title)} 진화합니다",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 조사 '(으)로': 받침이 없거나 ㄹ 받침이면 "로", 그 밖의 받침이면 "으로" */
internal fun withRo(word: String): String {
    val last = word.lastOrNull() ?: return "로"
    if (last !in '가'..'힣') return "로"
    val final = (last - '가') % 28
    return if (final == 0 || final == 8) "로" else "으로"
}

@Composable
private fun StatusCard(s: CharacterUiState) {
    val cls = s.hero.cls
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("스테이터스", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoldIcon()
                Text(" ${"%,d".format(s.gold)}", fontWeight = FontWeight.Bold, color = Gold)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            Text("⚔️ 전투력 ", style = MaterialTheme.typography.titleMedium)
            Text("%,d".format(s.combat.combatPower), fontSize = 32.sp, fontWeight = FontWeight.Black)
        }
        val total = s.totalStats
        val max = maxOf(50, StatType.entries.maxOf { total[it] })
        StatType.entries.forEach { type ->
            val role = when (type) {
                cls.primary -> "주 스탯"
                cls.secondary -> "부 스탯"
                else -> null
            }
            StatBar(type.label, s.stats[type], s.equipmentBonus[type], s.petBonus[type], max, role)
        }
        Text(
            "막대: 기본 능력치(보라) + 장비 보너스(초록) + 동행 펫 보너스(금색). 레벨마다 주 스탯 +3, 부 스탯 +1, 지구력 +1.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 세부 스테이터스와 패시브 스킬 */
@Composable
private fun DetailCard(s: CharacterUiState) {
    val c = s.combat
    val passive = s.hero.cls.passive
    SectionCard {
        Text("세부 스테이터스", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val rows = listOf(
            "공격력" to "%,d".format(c.attack),
            "방어력" to "%,d".format(c.defense),
            "체력" to "%,d".format(c.health),
            "치명타 확률" to percent(c.critRate),
            "치명타 피해" to percent(c.critDamage),
            "회피율" to percent(c.evasion),
        )
        rows.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                pair.forEach { (label, value) -> StatItem(value, label, Modifier.weight(1f), valueSize = 20) }
            }
        }
        HorizontalDivider()
        Text("패시브 「${passive.name}」 ${passive.description}", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text(
            "공격력 = ${s.hero.cls.primary.label}×4 + ${s.hero.cls.secondary.label}, 방어력 = 지구력×2 + 힘, 체력 = 100 + 지구력×10 + 레벨×20, " +
                "치명타 확률 = 민첩×0.2%(최대 50%), 치명타 피해 = 150% + 힘×0.5%, 회피율 = 민첩×0.1%(최대 30%).\n" +
                "전투력 = 공격력 × 치명타 기대 배율 + 방어력×2 + 체력÷10",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun percent(v: Double) = String.format(Locale.US, "%.1f%%", v * 100)

/** 능력치 막대: 기본(보라) + 장비(초록) + 동행 펫(금색) */
@Composable
private fun StatBar(label: String, base: Int, equipment: Int, pet: Int, max: Int, role: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(96.dp)) {
            Text(label, fontWeight = if (role != null) FontWeight.Bold else FontWeight.Medium)
            role?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
        }
        Box(
            Modifier.weight(1f).height(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Row(Modifier.fillMaxSize()) {
                val baseFrac = (base.toFloat() / max).coerceIn(0f, 1f)
                val equipFrac = (equipment.toFloat() / max).coerceIn(0f, 1f - baseFrac)
                val petFrac = (pet.toFloat() / max).coerceIn(0f, 1f - baseFrac - equipFrac)
                if (baseFrac > 0f) Box(Modifier.fillMaxHeight().weight(baseFrac).background(MaterialTheme.colorScheme.primary))
                if (equipFrac > 0f) Box(Modifier.fillMaxHeight().weight(equipFrac).background(XpGreen))
                if (petFrac > 0f) Box(Modifier.fillMaxHeight().weight(petFrac).background(Gold))
                val rest = 1f - baseFrac - equipFrac - petFrac
                if (rest > 0f) Spacer(Modifier.weight(rest))
            }
        }
        Column(Modifier.width(72.dp).padding(start = 8.dp)) {
            Text("${base + equipment + pet}", fontWeight = FontWeight.Bold)
            if (equipment > 0 || pet > 0) {
                Text(
                    buildAnnotatedString {
                        append("(")
                        if (equipment > 0) withStyle(SpanStyle(color = XpGreen)) { append("+$equipment") }
                        if (equipment > 0 && pet > 0) append(" ")
                        if (pet > 0) withStyle(SpanStyle(color = Gold)) { append("+$pet") }
                        append(")")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 동행 펫: 누르면 인벤토리의 펫 칸으로 간다 */
@Composable
private fun CompanionCard(companion: Pet?, onOpenPets: () -> Unit) {
    SectionCard(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenPets)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("동행 펫", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("펫 ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        if (companion == null) {
            Text(
                "동행 중인 펫이 없어요. 러닝 중 거점(📍)에서 얻은 알을 달려서 부화시키고, 인벤토리 > 펫에서 동행시켜 보세요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PetIcon(companion, 56.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(companion.displayName, fontWeight = FontWeight.Bold, color = companion.rarity.color)
                    Text(
                        "Lv.${companion.level} · 주 능력치 ${companion.species.mainLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        companion.stats.nonZero().joinToString(" · ") { (label, v) -> "$label +$v" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Gold,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun EquipmentCard(s: CharacterUiState, onOpenInventory: () -> Unit) {
    SectionCard(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpenInventory)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("장착 장비", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("인벤토리 ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
        EquipmentSlot.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { slot ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        val item = s.equipped[slot]
                        if (item != null) ItemIcon(item, 56.dp) else EmptySlotIcon(slot, 56.dp)
                        Text(
                            item?.name ?: slot.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = item?.rarity?.color ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BodyCard(profile: BodyProfile?, consent: Boolean, onEdit: () -> Unit, onConsent: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("신체 정보", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (consent) IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "신체 정보 수정", Modifier.size(18.dp)) }
        }
        if (!consent) {
            Text(
                "신체 정보 수집에 동의하지 않아 소모 칼로리·BMI·기초대사량을 계산하지 않아요. " +
                    "동의하면 키·몸무게·출생 연도·성별을 이 계산에만 쓰고, 설정 > 개인정보에서 언제든 철회할 수 있어요.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onConsent, modifier = Modifier.fillMaxWidth()) { Text("동의하고 입력하기") }
            return@SectionCard
        }
        if (profile == null) {
            Text(
                "아직 입력하지 않았어요. 첫 모험을 시작할 때 입력하거나 ✏️ 를 눌러 지금 입력하세요.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }
        val today = LocalDate.now()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatItem(String.format(Locale.US, "%.1f", profile.heightCm), "키 (cm)", valueSize = 20)
            StatItem(String.format(Locale.US, "%.1f", profile.weightKg), "몸무게 (kg)", valueSize = 20)
            StatItem("${profile.age(today)}세", profile.sex.label, valueSize = 20)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatItem(String.format(Locale.US, "%.1f", profile.bmi), "BMI · ${profile.bmiCategory.label}", valueSize = 20)
            StatItem(Formatters.kcal(profile.bmrKcalPerDay(today)), "기초대사량 (kcal/일)", valueSize = 20)
        }
        Text(
            "BMI 분류는 대한비만학회 기준, 기초대사량은 Mifflin-St Jeor 공식입니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
