package com.runquest.app.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.data.db.RunEntity
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.Split
import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.Pace
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.ItemIcon
import com.runquest.app.ui.components.MapCamera
import com.runquest.app.ui.components.RouteMap
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.StatItem
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormat = DateTimeFormatter.ofPattern("yyyy.MM.dd (E) HH:mm", Locale.KOREAN)
private fun formatDate(epochMillis: Long) = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(dateFormat)
private val RunEntity.pace get() = Pace.secPerKm(distanceMeters, activeMillis)

@Composable
fun HistoryScreen(
    onOpenRun: (Long) -> Unit,
    viewModel: HistoryViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val runs by viewModel.runs.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val list = runs
    when {
        list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        list.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("아직 기록이 없어요.\n첫 모험을 떠나 보세요! 🏃", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        else -> LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                val totalKm = list.sumOf { it.distanceMeters }
                SectionCard {
                    Text("누적 기록", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        StatItem(Formatters.km(totalKm), "총 km")
                        StatItem("${list.size}", "러닝 횟수")
                        StatItem(Formatters.duration(list.sumOf { it.activeMillis }), "총 시간")
                        StatItem(Formatters.kcal(list.sumOf { it.caloriesKcal ?: 0.0 }), "총 kcal")
                    }
                }
            }
            stats?.let { st ->
                item(key = "period_stats") { PeriodStatsCard(st.period, st.totals, onPeriod = viewModel::selectPeriod) }
                item(key = "bests") { PersonalBestsCard(st.bests) }
            }
            item(key = "list_header") {
                Text("러닝 기록", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            }
            items(list, key = { it.id }) { run -> RunRow(run, onClick = { onOpenRun(run.id) }) }
        }
    }
}

@Composable
private fun RunRow(run: RunEntity, onClick: () -> Unit) {
    SectionCard(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDate(run.startedAt), style = MaterialTheme.typography.labelLarge)
            Text(
                buildString {
                    append("+${run.xpEarned} XP")
                    if (run.goldEarned > 0) append(" · ${run.goldEarned}G")
                    if (run.itemsFound > 0) append(" · 🎁${run.itemsFound}")
                },
                color = Gold,
                fontWeight = FontWeight.Bold,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${Formatters.km(run.distanceMeters)} km", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Column(horizontalAlignment = Alignment.End) {
                Text(Formatters.duration(run.activeMillis))
                Text(
                    "${Formatters.pace(run.pace)} /km · ${Formatters.kcal(run.caloriesKcal)} kcal",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunDetailScreen(
    runId: Long,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val run by remember(runId) { viewModel.observeRun(runId) }.collectAsState(initial = null)
    val runItems by remember(runId) { viewModel.itemsFromRun(runId) }.collectAsState(initial = emptyList())
    val splits by produceState<List<Split>>(emptyList(), runId) { value = viewModel.splits(runId) }
    val route by produceState<List<List<LatLng>>?>(null, runId) { value = viewModel.route(runId) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("기록 상세") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") } },
                actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "삭제") } },
            )
        },
    ) { padding ->
        val r = run
        if (r == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(formatDate(r.startedAt), style = MaterialTheme.typography.titleMedium)
            val segments = route
            Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(16.dp))) {
                if (segments == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                } else {
                    RouteMap(segments, currentLocation = null, modifier = Modifier.fillMaxSize(), camera = MapCamera.FIT_ROUTE)
                }
            }
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StatItem(Formatters.km(r.distanceMeters), "km")
                    StatItem(Formatters.duration(r.activeMillis), "시간")
                    StatItem(Formatters.pace(r.pace), "페이스")
                    StatItem(Formatters.kcal(r.caloriesKcal), "kcal")
                }
            }
            SectionCard {
                Text("보상", style = MaterialTheme.typography.labelLarge)
                Text("+${r.xpEarned} XP (페이스 배율 ×${r.paceMultiplier})", color = Gold, fontWeight = FontWeight.Bold)
            }
            SplitsCard(splits, r.steps, r.activeMillis)
            if (r.goldEarned > 0 || r.itemsFound > 0) {
                SectionCard {
                    Text("전리품", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GoldIcon()
                        Text(" ${r.goldEarned} 골드 · 🎁 아이템 ${r.itemsFound}개")
                    }
                    if (runItems.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            runItems.forEach { ItemIcon(it, 44.dp) }
                        }
                    }
                    if (runItems.size < r.itemsFound) {
                        Text(
                            "판매한 아이템 ${r.itemsFound - runItems.size}개는 표시되지 않습니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            SectionCard {
                Text("부정 사용 방지 필터", style = MaterialTheme.typography.labelLarge)
                Text("제외된 좌표: ${r.rejectedPoints}개 (정확도 낮음·튀는 좌표·비정상 속도)")
                if (r.flaggedDistanceMeters > 0) {
                    Text("비정상 구간(차량 속도·걸음 없는 이동) ${r.flaggedDistanceMeters.toInt()}m 가 거리에서 제외되었습니다.", color = Danger)
                } else {
                    Text("비정상 구간 없음 ✅", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("기록을 삭제할까요?") },
            text = { Text("이미 받은 경험치는 유지됩니다.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; viewModel.delete(runId); onBack() }) { Text("삭제", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}
