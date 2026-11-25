package com.runquest.app.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.PeriodTotal
import com.runquest.app.domain.PersonalRecord
import com.runquest.app.domain.RecordKind
import com.runquest.app.domain.StatsPeriod
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.AppTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 주간·월간 거리 막대 그래프 (한 계열이라 범례 없이 제목이 이름을 알린다).
 * 이번 기간 막대만 강조색이고 "이번 주/달" 글자를 함께 붙인다(색만으로 구분하지 않음).
 * 막대를 누르면 그 기간의 값이 위쪽 요약과 막대 위에 나온다. 값 글자는 선택한 막대 하나에만 붙인다.
 */
@Composable
fun PeriodStatsCard(period: StatsPeriod, totals: List<PeriodTotal>, onPeriod: (StatsPeriod) -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (period == StatsPeriod.WEEK) "주간 거리" else "월간 거리",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            SingleChoiceSegmentedButtonRow {
                StatsPeriod.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = p == period,
                        onClick = { onPeriod(p) },
                        shape = SegmentedButtonDefaults.itemShape(index = i, count = StatsPeriod.entries.size),
                    ) { Text(p.label) }
                }
            }
        }
        if (totals.isEmpty()) return@SectionCard

        // 기간을 바꾸면 선택을 이번 기간으로 되돌린다
        var selected by remember(period, totals.size) { mutableStateOf(totals.lastIndex) }
        val chosen = totals[selected.coerceIn(totals.indices)]
        val currentLabel = if (period == StatsPeriod.WEEK) "이번 주" else "이번 달"
        Text(
            buildString {
                append(if (selected == totals.lastIndex) currentLabel else periodName(chosen, period))
                append(" ${Formatters.km(chosen.distanceMeters)} km · ${chosen.runs}회")
                if (chosen.runs > 0) append(" · ${Formatters.duration(chosen.activeMillis)}")
            },
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )

        val maxDistance = totals.maxOf { it.distanceMeters }.takeIf { it > 0 } ?: 1.0
        val colors = AppTheme.colors
        Row(Modifier.fillMaxWidth().height(CHART_HEIGHT), verticalAlignment = Alignment.Bottom) {
            totals.forEachIndexed { i, total ->
                val isCurrent = i == totals.lastIndex
                val isSelected = i == selected
                // 누르는 영역은 막대보다 넓게: 기간 한 칸 전체(값 글자 + 막대 + 날짜)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { selected = i })
                        .clearAndSetSemantics {
                            contentDescription = "${periodName(total, period)}, ${Formatters.km(total.distanceMeters)}킬로미터, ${total.runs}회"
                            this.selected = isSelected
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Text(
                        if (isSelected && total.distanceMeters > 0) Formatters.km(total.distanceMeters) else "",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                    )
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        if (total.distanceMeters > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth(0.6f)
                                    .fillMaxHeight((total.distanceMeters / maxDistance).toFloat().coerceIn(0.02f, 1f))
                                    // 기준선은 각지게, 값 끝(위)만 4dp 둥글게
                                    .background(
                                        if (isCurrent) colors.chartHighlight else colors.chartBar,
                                        RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                    ),
                            )
                        }
                    }
                    Spacer(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    Text(
                        if (isCurrent) currentLabel else total.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

private val CHART_HEIGHT = 160.dp

private fun periodName(total: PeriodTotal, period: StatsPeriod): String = when (period) {
    StatsPeriod.WEEK -> "${total.start.monthValue}월 ${total.start.dayOfMonth}일 주"
    StatsPeriod.MONTH -> "${total.start.year}년 ${total.start.monthValue}월"
}

private val recordDate = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.KOREAN)

/** 최고 기록: 최장 거리, 가장 빠른 1km·5km·10km (구간 기록이 있는 러닝으로 계산) */
@Composable
fun PersonalBestsCard(bests: Map<RecordKind, PersonalRecord>) {
    SectionCard {
        Text("최고 기록", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        RecordKind.entries.forEachIndexed { i, kind ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val record = bests[kind]
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(kind.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        record?.display ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (record != null) AppTheme.colors.reward else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    record?.let {
                        Text(
                            Instant.ofEpochMilli(it.achievedAt).atZone(ZoneId.systemDefault()).format(recordDate),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Text(
            "1km·5km·10km 기록은 1km 구간 기록으로 계산합니다(v0.2.0 이후 러닝).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
