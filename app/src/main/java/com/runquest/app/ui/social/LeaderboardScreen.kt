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
import com.runquest.app.domain.social.RankedEntry
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Gold

@Composable
fun LeaderboardScreen(viewModel: LeaderboardViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val s by viewModel.state.collectAsStateWithLifecycle()

    if (!s.available) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "랭킹은 계정 기능이 켜진 빌드에서 쓸 수 있어요.\n(Firebase 설정 필요 — README 참고)",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("🏁 ${s.cls.label} 주간 거리 랭킹", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${s.weekKey} · 매주 월요일 초기화", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = viewModel::refresh, enabled = !s.loading) { Icon(Icons.Default.Refresh, "새로고침") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LeaderboardMode.entries.forEach { mode ->
                    FilterChip(selected = s.mode == mode, onClick = { viewModel.setMode(mode) }, label = { Text(mode.label) })
                }
            }
        }
        item {
            // 직업별 랭킹: 그 직업 캐릭터로 달린 거리만 모은다
            Column {
                com.runquest.app.domain.CharacterClass.entries.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { c ->
                            FilterChip(selected = s.cls == c, onClick = { viewModel.setClass(c) }, label = { Text(c.label) }, modifier = Modifier.weight(1f))
                        }
                    }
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
                    Text("내 ${s.cls.label} 기록 (${rank}위)", style = MaterialTheme.typography.labelLarge, color = Gold)
                    Text("${Formatters.km(me.distanceMeters)} km · ${me.runCount}회", fontWeight = FontWeight.Bold)
                }
            }
        }
        when {
            s.loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            s.error != null -> item { Text(s.error ?: "", color = MaterialTheme.colorScheme.error) }
            s.entries.isEmpty() -> item {
                Text(
                    if (s.mode == LeaderboardMode.FRIENDS) "이번 주에 달린 친구가 없어요.\n계정 화면에서 친구 코드로 친구를 추가해 보세요." else "이번 주 기록이 아직 없어요. 첫 주자가 되어 보세요!",
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> items(s.entries, key = { it.entry.uid }) { RankRow(it, isMe = it.entry.uid == s.myUid) }
        }
    }
}

@Composable
private fun RankRow(r: RankedEntry, isMe: Boolean) {
    val medal = when (r.rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> null }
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
            Text("Lv.${r.entry.level} · ${r.entry.runCount}회", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("${Formatters.km(r.entry.distanceMeters)} km", fontWeight = FontWeight.Bold)
    }
}
