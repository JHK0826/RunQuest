package com.runquest.app.ui.account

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.runquest.app.R
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.sync.DataSummary
import com.runquest.app.domain.sync.SyncAction
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.settings.SettingSwitch
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold

@Composable
fun LoginScreen(
    busy: Boolean,
    error: String?,
    onSignIn: (android.content.Context) -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(140.dp), tint = Gold)
        Text("RunQuest", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        Text(
            "달린 만큼 강해지는 러닝 RPG\n계정으로 로그인하면 기록이 클라우드에 저장되고\n친구·다른 러너와 랭킹을 겨룰 수 있어요.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = { onSignIn(context) }, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Google 계정으로 시작하기")
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Danger, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onOpenPrivacyPolicy) { Text("개인정보 처리방침") }
    }
}

@Composable
fun AccountSetupScreen(
    state: SessionState.Setup,
    onComplete: (nickname: String, choice: DataChoice, privacy: PrivacyChoice) -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit = {},
) {
    if (state.loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("계정 정보를 불러오는 중…")
            }
        }
        return
    }
    var nickname by rememberSaveable(state.suggestedNickname) { mutableStateOf(state.suggestedNickname) }
    var choice by rememberSaveable { mutableStateOf(DataChoice.USE_CLOUD) }
    var uploadRoutes by rememberSaveable(state.privacy) { mutableStateOf(state.privacy.uploadRoutes) }
    var uploadBody by rememberSaveable(state.privacy) { mutableStateOf(state.privacy.uploadBodyInfo) }
    var joinRanking by rememberSaveable(state.privacy) { mutableStateOf(state.privacy.joinLeaderboard) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("모험가 계정 설정", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(state.user.email ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)

        OutlinedTextField(
            value = nickname,
            onValueChange = { nickname = it.take(SessionViewModel.NICKNAME_MAX) },
            label = { Text("닉네임 (랭킹·친구에게 보이는 이름)") },
            singleLine = true,
            supportingText = { Text("${nickname.length} / ${SessionViewModel.NICKNAME_MAX}") },
            modifier = Modifier.fillMaxWidth(),
        )

        val message = when (state.action) {
            SyncAction.NOTHING -> "새 모험을 시작합니다."
            SyncAction.UPLOAD_LOCAL -> "이 기기의 기록을 계정에 저장합니다."
            SyncAction.DOWNLOAD_CLOUD -> "계정에 저장된 기록을 이 기기로 불러옵니다."
            SyncAction.ASK_USER -> "이 기기와 계정에 모두 기록이 있어요. 어느 쪽을 남길지 골라 주세요. 고르지 않은 쪽의 기록은 사라집니다."
        }
        Text(message)

        if (state.action == SyncAction.ASK_USER) {
            ChoiceCard("계정(클라우드) 기록 불러오기", state.cloud, choice == DataChoice.USE_CLOUD) { choice = DataChoice.USE_CLOUD }
            ChoiceCard("이 기기 기록으로 덮어쓰기", state.local, choice == DataChoice.USE_LOCAL) { choice = DataChoice.USE_LOCAL }
        } else if (state.action != SyncAction.NOTHING) {
            SummaryCard(if (state.action == SyncAction.UPLOAD_LOCAL) "이 기기" else "계정", if (state.action == SyncAction.UPLOAD_LOCAL) state.local else state.cloud)
        }

        SectionCard {
            Text("개인정보 (나중에 설정에서 바꿀 수 있어요)", fontWeight = FontWeight.Bold)
            SettingSwitch("경로를 클라우드에 저장", "끄면 러닝 경로(위치 좌표)는 이 기기에만 저장합니다.", uploadRoutes, { uploadRoutes = it })
            SettingSwitch("신체 정보를 클라우드에 저장", "끄면 키·몸무게·출생 연도·성별은 이 기기에만 둡니다.", uploadBody, { uploadBody = it })
            SettingSwitch("랭킹 참여", "닉네임·레벨·거리·전투력·월드보스 피해가 다른 사용자의 랭킹에 보입니다.", joinRanking, { joinRanking = it })
            TextButton(onClick = onOpenPrivacyPolicy) { Text("개인정보 처리방침 보기") }
        }

        state.error?.let { Text(it, color = Danger) }

        Button(
            onClick = { onComplete(nickname, choice, PrivacyChoice(uploadRoutes, uploadBody, joinRanking)) },
            enabled = !state.working && nickname.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (state.working) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("시작하기")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onCancel, enabled = !state.working) { Text("다른 계정으로 로그인") }
            if (state.error != null) TextButton(onClick = onRetry, enabled = !state.working) { Text("다시 불러오기") }
        }
    }
}

@Composable
private fun ChoiceCard(title: String, summary: DataSummary?, selected: Boolean, onSelect: () -> Unit) {
    SectionCard(Modifier.selectable(selected = selected, onClick = onSelect)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onSelect)
            Text(title, fontWeight = FontWeight.Bold)
        }
        SummaryText(summary)
    }
}

@Composable
private fun SummaryCard(title: String, summary: DataSummary?) {
    SectionCard {
        Text(title, fontWeight = FontWeight.Bold)
        SummaryText(summary)
    }
}

@Composable
private fun SummaryText(summary: DataSummary?) {
    val s = summary ?: DataSummary()
    Text(
        "Lv.${s.level} · 러닝 ${s.runCount}회 · ${Formatters.km(s.totalDistanceMeters)} km · 아이템 ${s.itemCount}개",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
