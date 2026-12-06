package com.runquest.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.Split
import com.runquest.app.domain.VoiceScript
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.AppTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 1km 구간 표 + 막대. 막대 길이는 속도(0에서 시작, 빠를수록 김)이고, 값은 행마다 글자로 보여 준다.
 * 가장 빠른 1km 구간만 강조색을 쓰고 "최고" 글자를 함께 붙인다(색만으로 구분하지 않음).
 */
@Composable
fun SplitsCard(splits: List<Split>, steps: Int?, activeMillis: Long) {
    SectionCard {
        Text("구간 기록", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (steps != null && steps > 0) {
            val cadence = if (activeMillis >= 60_000) steps / (activeMillis / 60_000.0) else null
            Text(
                buildString {
                    append("걸음 ${"%,d".format(steps)}")
                    cadence?.let { append(" · 평균 케이던스 ${it.roundToLong()} spm") }
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (splits.isEmpty()) {
            Text(
                "구간 기록이 없어요 (v0.2.0 이전 기록이거나 1km 미만 러닝).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@SectionCard
        }

        val speeds = splits.map { s -> if (s.durationMillis > 0) s.distanceMeters / s.durationMillis else 0.0 }
        // 막대 길이·최고 구간은 사람이 달릴 수 있는 구간으로만 정한다 (v0.6.1 까지 GPS 끊김으로 생긴 비현실적인 구간 제외)
        val maxSpeed = speeds.filterIndexed { i, _ -> splits[i].isPlausible }.maxOrNull()?.takeIf { it > 0 } ?: 1.0
        val full = splits.filter { it.distanceMeters >= 999.0 }
        val best = full.filter { it.isPlausible }.minByOrNull { it.paceSecPerKm ?: Double.MAX_VALUE }?.takeIf { full.size >= 2 }
        val chart = AppTheme.colors

        Row(Modifier.fillMaxWidth()) {
            Header("구간", Modifier.width(56.dp))
            Header("속도", Modifier.weight(1f))
            Header("페이스", Modifier.width(64.dp), TextAlign.End)
            Header("직전 대비", Modifier.width(72.dp), TextAlign.End)
        }
        splits.forEachIndexed { i, split ->
            val isBest = split == best
            val previous = splits.getOrNull(i - 1)?.takeIf { it.distanceMeters >= 999.0 && split.distanceMeters >= 999.0 }
            val label = if (split.distanceMeters >= 999.0) "${split.index + 1} km" else "+${Formatters.km(split.distanceMeters)}"
            Row(
                Modifier.fillMaxWidth().height(28.dp).clearAndSetSemantics {
                    contentDescription = buildString {
                        append(if (split.distanceMeters >= 999.0) "${split.index + 1}킬로미터 " else "마지막 ${Formatters.km(split.distanceMeters)}킬로미터 ")
                        append("페이스 ${VoiceScript.pace(split.paceSecPerKm) ?: "기록 없음"}")
                        if (isBest) append(", 최고 구간")
                        if (!split.isPlausible && split.durationMillis > 0) append(", GPS 오류로 보이는 구간")
                    }
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.weight(1f).height(12.dp).padding(end = 8.dp)) {
                    val fraction = (speeds[i] / maxSpeed).toFloat().coerceIn(0.02f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            // 기준선(왼쪽)은 각지게, 값 끝(오른쪽)만 4dp 둥글게
                            .background(if (isBest) chart.chartHighlight else chart.chartBar, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                    )
                }
                Text(
                    Formatters.pace(split.paceSecPerKm),
                    Modifier.width(64.dp),
                    textAlign = TextAlign.End,
                    fontWeight = if (isBest) FontWeight.Bold else FontWeight.Normal,
                )
                Text(
                    when {
                        isBest -> "★ 최고"
                        !split.isPlausible && split.durationMillis > 0 -> "GPS 오류"
                        previous != null -> paceDelta(split.paceSecPerKm, previous.paceSecPerKm)
                        else -> ""
                    },
                    Modifier.width(72.dp),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            "막대가 길수록 빨리 달린 구간입니다.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Header(text: String, modifier: Modifier, align: TextAlign = TextAlign.Start) {
    Text(text, modifier, textAlign = align, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** 직전 구간 대비 페이스 차이: 빨라지면 "−0:05", 느려지면 "+0:08" */
internal fun paceDelta(current: Double?, previous: Double?): String {
    if (current == null || previous == null) return ""
    val diff = (current - previous).roundToLong()
    if (diff == 0L) return "±0:00"
    val sign = if (diff < 0) "−" else "+"
    val a = abs(diff)
    return String.format(Locale.US, "%s%d:%02d", sign, a / 60, a % 60)
}
