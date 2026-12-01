package com.runquest.app.ui.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.social.RankedRanking
import com.runquest.app.domain.social.RankingKind
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.LevelSystem
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Gold

@Composable
fun LeaderboardScreen(viewModel: LeaderboardViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val s by viewModel.state.collectAsStateWithLifecycle()

    if (!s.available) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "로그인하면 다른 모험가들과 거리·전투력·레벨 랭킹을 겨룰 수 있어요.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("🏁 ${s.cls?.label ?: "전체"} ${s.kind.label} 랭킹", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(periodText(s.kind, s.period), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = viewModel::refresh, enabled = !s.loading) { Icon(Icons.Default.Refresh, "새로고침") }
            }
        }
        // 랭킹 종류
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems(RankingKind.entries) { k ->
                    FilterChip(selected = s.kind == k, onClick = { viewModel.setKind(k) }, label = { Text(k.label) })
                }
            }
        }
        // 직업
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowItems(listOf<CharacterClass?>(null) + CharacterClass.entries) { c ->
                    FilterChip(selected = s.cls == c, onClick = { viewModel.setClass(c) }, label = { Text(c?.label ?: "전체") })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LeaderboardMode.entries.forEach { mode ->
                    FilterChip(selected = s.mode == mode, onClick = { viewModel.setMode(mode) }, label = { Text(mode.label) })
                }
            }
        }
        if (s.optedOut) {
            item {
                SectionCard {
                    Text("랭킹 비공개 중", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "설정 > 개인정보에서 랭킹 참여를 껐어요. 다른 사람의 순위는 볼 수 있지만 내 기록은 올라가지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        s.me?.let { (me, rank) ->
            item {
                SectionCard {
                    Text("내 순위 ${rank}위", style = MaterialTheme.typography.labelLarge, color = Gold)
                    Text(valueText(s.kind, me.value), fontWeight = FontWeight.Bold)
                }
            }
        }
        when {
            s.loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            s.error != null -> item { Text(s.error ?: "", color = MaterialTheme.colorScheme.error) }
            s.entries.isEmpty() -> item {
                Text(
                    if (s.mode == LeaderboardMode.FRIENDS) "아직 친구 기록이 없어요.\n소셜 탭에서 친구 코드로 친구를 추가해 보세요." else "아직 기록이 없어요. 첫 주자가 되어 보세요!",
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> items(s.entries, key = { it.entry.uid }) { RankRow(it, s.kind, showClass = s.cls == null, isMe = it.entry.uid == s.myUid) }
        }
    }
}

private fun periodText(kind: RankingKind, period: String?): String = when (kind) {
    RankingKind.DAILY_DISTANCE -> "${period?.removePrefix("D") ?: ""} · 매일 0시 초기화"
    RankingKind.WEEKLY_DISTANCE -> "${period ?: ""} · 매주 월요일 초기화"
    RankingKind.MONTHLY_DISTANCE -> "${period?.removePrefix("M") ?: ""} · 매월 1일 초기화"
    RankingKind.COMBAT_POWER -> "지금 장비 기준 가장 높은 캐릭터의 전투력"
    RankingKind.LEVEL -> "가장 높은 캐릭터의 레벨"
}

private fun valueText(kind: RankingKind, value: Double): String = when {
    kind.isDistance -> "${Formatters.km(value)} km"
    kind == RankingKind.COMBAT_POWER -> "⚔️ ${"%,d".format(value.toLong())}"
    else -> "Lv.${value.toInt()}"
}

@Composable
private fun RankRow(r: RankedRanking, kind: RankingKind, showClass: Boolean, isMe: Boolean) {
    val medal = when (r.rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> null }
    val cls = r.entry.characterClass?.let(CharacterClass::fromName)
    Row(
        Modifier.fillMaxWidth()
            .background(
                if (isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(medal ?: "${r.rank}", modifier = Modifier.width(40.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Column(Modifier.weight(1f)) {
            Text(r.entry.nickname + if (isMe) " (나)" else "", fontWeight = FontWeight.Bold)
            Text(
                "Lv.${r.entry.level}" + if (showClass && cls != null) " · ${cls.label}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(valueText(kind, r.entry.value), fontWeight = FontWeight.Bold)
    }
}
