package com.runquest.app.ui.character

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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.ExperienceCalculator
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.LevelSystem
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.ProfileDialog
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.StatItem
import com.runquest.app.ui.components.XpBar
import com.runquest.app.ui.theme.Gold
import java.time.LocalDate
import java.util.Locale

@Composable
fun CharacterScreen(viewModel: CharacterViewModel = viewModel(factory = AppViewModelFactory.instance)) {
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
        // 캐릭터 카드
        SectionCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(120.dp).background(
                        Brush.radialGradient(listOf(MaterialTheme.colorScheme.primaryContainer, Color.Transparent)),
                        CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) { Text(s.tier.emoji, fontSize = 64.sp) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { editing = true }) { Icon(Icons.Default.Edit, "이름 변경", Modifier.size(18.dp)) }
                }
                Text("Lv.${s.levelInfo.level} · ${s.tier.title}", color = Gold, fontWeight = FontWeight.SemiBold)
                Text("누적 경험치 ${s.totalXp} XP", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            XpBar(s.levelInfo)
            nextTierHint(s.levelInfo.level)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        BodyCard(s.profile, onEdit = { editingProfile = true })

        // 능력치
        SectionCard {
            Text("능력치", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            val max = maxOf(50, s.stats.strength, s.stats.endurance, s.stats.agility, s.stats.willpower)
            StatBar("💪 힘", s.stats.strength, max, "누적 거리")
            StatBar("🫀 지구력", s.stats.endurance, max, "최장 거리")
            StatBar("⚡ 민첩", s.stats.agility, max, "최고 페이스")
            StatBar("🔥 의지", s.stats.willpower, max, "연속 일수·횟수")
        }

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

private fun nextTierHint(level: Int): String? {
    val next = LevelSystem.tiers.firstOrNull { it.minLevel > level } ?: return null
    return "Lv.${next.minLevel} 에 '${next.title}' ${next.emoji} 로 진화합니다"
}

@Composable
private fun StatBar(label: String, value: Int, max: Int, source: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(96.dp)) {
            Text(label, fontWeight = FontWeight.Medium)
            Text(source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { value.toFloat() / max },
            modifier = Modifier.weight(1f).height(8.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
        )
        Text("$value", Modifier.width(44.dp).padding(start = 8.dp), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BodyCard(profile: BodyProfile?, onEdit: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("신체 정보", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "신체 정보 수정", Modifier.size(18.dp)) }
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
