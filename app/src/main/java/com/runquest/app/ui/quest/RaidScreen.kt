package com.runquest.app.ui.quest

import com.runquest.app.ui.components.BossSprite
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.Raid
import com.runquest.app.domain.RaidTier
import com.runquest.app.domain.WorldBossEntry
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.RarityIcon
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.color
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold
import com.runquest.app.ui.theme.XpGreen
import java.time.Duration
import java.time.Instant

/** 주간 월드보스: 체력 무한대, 이번 주 피해 순위와 지난주 순위 보상 */
@Composable
fun RaidScreen(viewModel: RaidViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reward by viewModel.reward.collectAsStateWithLifecycle()
    val s = state ?: run {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { BossCard(s) }
        item { MyAttackCard(s) }
        s.lastWeek?.let { last -> item { LastWeekCard(last, onClaim = viewModel::claimLastWeek) } }
        if (s.online) item { TopCard(s, onRefresh = viewModel::refresh) }
        item { RewardTable(s) }
    }

    reward?.let { r ->
        AlertDialog(
            onDismissRequest = viewModel::dismissReward,
            title = { Text("🎁 지난주 ${r.tier.label} 보상") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GoldIcon(20.dp)
                        Text(" ${"%,d".format(r.gold)} 골드", color = Gold, fontWeight = FontWeight.Bold)
                    }
                    r.item?.let { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RarityIcon(d.template, d.rarity, d.level, 36.dp)
                            Text("  ${d.displayName}", color = d.rarity.color, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("지금 캐릭터에게 들어갔어요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = viewModel::dismissReward) { Text("확인") } },
        )
    }
}

@Composable
private fun BossCard(s: RaidUiState) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("이번 주 월드보스", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${remaining(s.endsAt)} 뒤 교체", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BossSprite(s.boss, 144.dp)
            Text(s.boss.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(s.boss.description, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Text("이번 주 총 피해", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            Text(
                "%,d".format(if (s.online) s.board.totalDamage else s.myDamage),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Black,
                color = Danger,
            )
            Text(
                if (s.online) "모험가 ${s.board.participants}명이 함께 준 피해" else "내 피해 (로그인하면 모두의 피해를 함께 봐요)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "쓰러지지 않는 보스예요. 이번 주에 준 피해로 순위를 매기고, 다음 주에 순위대로 보상을 받아요. 매주 월요일 0시에 새 보스가 나타나요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MyAttackCard(s: RaidUiState) {
    SectionCard {
        Text("내 공격", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("%,d".format(s.myDamage), "이번 주 피해")
            Stat(s.myRank?.let { "${it}위" } ?: "-", if (s.online) "순위" else "순위 (로그인 필요)")
        }
        Text(
            "${Formatters.km(s.weekDistanceMeters)} km × 전투력 ${"%,d".format(s.combatPower)} = ${"%,d".format(s.myDamage)}",
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        s.expectedTier?.let { t ->
            Text("지금 순위대로면 「${t.label}」 보상을 받아요.", color = XpGreen, fontWeight = FontWeight.Bold)
        }
        Text(
            "피해 = 이번 주 총 러닝 거리(km, 모든 캐릭터) × 지금 캐릭터의 전투력. 장비를 바꾸면 이번 주 피해도 바로 바뀌어요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when {
            !s.online -> Note("로그인하면 다른 모험가들과 피해 순위를 겨루고 순위 보상을 받을 수 있어요.")
            s.optedOut -> Note("설정 > 개인정보에서 랭킹 참여를 꺼서 순위에 오르지 않아요.")
            s.error != null -> Note("순위를 불러오지 못했어요: ${s.error}")
        }
    }
}

@Composable
private fun LastWeekCard(last: LastWeek, onClaim: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BossSprite(last.boss, 32.dp, contentDescription = null)
            Text("  지난주 결과 · ${last.boss.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (last.rank == null || last.tier == null) {
            Text("지난주에는 참여하지 않았어요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SectionCard
        }
        Text("${last.participants}명 중 ${last.rank}위 · 피해 ${"%,d".format(last.damage)}", fontWeight = FontWeight.Medium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("「${last.tier.label}」 보상", color = Gold, fontWeight = FontWeight.Bold)
            Button(onClick = onClaim, enabled = !last.claimed) { Text(if (last.claimed) "받음" else "보상 받기") }
        }
    }
}

@Composable
private fun TopCard(s: RaidUiState, onRefresh: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("피해 순위", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            TextButton(onClick = onRefresh, enabled = !s.loading) { Text(if (s.loading) "불러오는 중…" else "새로고침") }
        }
        if (s.board.top.isEmpty()) {
            Text("아직 이번 주에 공격한 모험가가 없어요. 첫 공격을 해 보세요!", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val myUid = s.board.me?.first?.uid
        s.board.top.forEachIndexed { i, e -> RankRow(i + 1, e, mine = e.uid == myUid) }
        s.board.me?.let { (me, rank) ->
            if (rank > s.board.top.size) {
                HorizontalDivider()
                RankRow(rank, me, mine = true)
            }
        }
    }
}

@Composable
private fun RankRow(rank: Int, e: WorldBossEntry, mine: Boolean) {
    val medal = when (rank) { 1 -> "🥇"; 2 -> "🥈"; 3 -> "🥉"; else -> "$rank" }
    Row(
        Modifier.fillMaxWidth()
            .then(if (mine) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(8.dp)) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(medal, modifier = Modifier.width(36.dp), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Column(Modifier.weight(1f)) {
            Text(e.nickname + if (mine) " (나)" else "", fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium)
            Text("Lv.${e.level} · ${e.runCount}회", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("%,d".format(e.damage), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RewardTable(s: RaidUiState) {
    SectionCard {
        Text("순위 보상", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        RaidTier.entries.forEach { t ->
            val mine = s.expectedTier == t
            Row(
                Modifier.fillMaxWidth()
                    .then(if (mine) Modifier.background(XpGreen.copy(alpha = 0.12f), RoundedCornerShape(8.dp)) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t.label, modifier = Modifier.width(80.dp), fontWeight = FontWeight.Bold)
                GoldIcon(16.dp)
                Text(" ${"%,d".format(Raid.rewardGold(t, s.level))}", color = Gold, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                t.rarity?.let { Text("${it.label} 장비", color = it.color, fontWeight = FontWeight.Bold) }
            }
        }
        Text(
            "상위 50%는 참여자 수의 절반(올림) 안의 순위예요. 골드는 받는 캐릭터의 레벨에 따라 늘고(Lv.${s.level} 기준), " +
                "보상은 다음 주에 이 화면에서 한 번 받을 수 있어요. 매주 월요일 0시에 새 보스가 나타나요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
}

private fun remaining(end: Instant): String {
    val d = Duration.between(Instant.now(), end).coerceAtLeast(Duration.ZERO)
    val days = d.toDays()
    val hours = d.minusDays(days).toHours()
    return if (days > 0) "${days}일 ${hours}시간" else "${hours}시간 ${d.toMinutesPart()}분"
}
