package com.runquest.app.ui.account

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.social.FriendCode
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val syncFormat = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    viewModel: AccountViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(s.message) {
        s.message?.let { snackbar.showSnackbar(it); viewModel.dismissMessage() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("계정") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (s.localOnly) {
            LocalOnlyNotice(Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProfileCard(s, onRename = viewModel::updateNickname)
            FriendCodeCard(s.friendCode)
            FriendsCard(s, onAdd = viewModel::addFriend, onRemove = viewModel::removeFriend)
            SyncCard(s, onSync = viewModel::syncNow)
            SectionCard {
                Text(
                    "설정 · 개인정보 (경로·신체 정보 업로드, 랭킹 참여) ›",
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenSettings).padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "개인정보 처리방침 ›",
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPrivacyPolicy).padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            DangerZone(s, onSignOut = { viewModel.signOut() }, onDelete = viewModel::deleteAccount)
        }
    }

    if (s.confirmOfflineSignOut) {
        AlertDialog(
            onDismissRequest = viewModel::dismissOfflineSignOut,
            title = { Text("아직 저장되지 않은 기록이 있어요") },
            text = { Text("네트워크에 연결되지 않아 최근 기록을 클라우드에 올리지 못했습니다. 지금 로그아웃하면 이 기록은 사라집니다.") },
            confirmButton = { TextButton(onClick = { viewModel.signOut(force = true) }) { Text("그래도 로그아웃", color = Danger) } },
            dismissButton = { TextButton(onClick = viewModel::dismissOfflineSignOut) { Text("취소") } },
        )
    }
}

@Composable
private fun LocalOnlyNotice(modifier: Modifier) {
    Column(modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("로컬 전용 모드", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "이 빌드에는 Firebase 설정 파일(google-services.json)이 없어서 계정·클라우드 동기화·랭킹을 쓸 수 없습니다. " +
                "기록은 이 기기에만 저장됩니다.\n\nREADME 의 \"Firebase 설정\" 순서대로 설정 파일을 넣고 다시 빌드하면 Google 로그인이 켜집니다.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProfileCard(s: AccountUiState, onRename: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(s.nickname.ifEmpty { "-" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(s.email ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { editing = true }, enabled = !s.busy) { Icon(Icons.Default.Edit, "닉네임 변경") }
        }
    }
    if (editing) {
        var text by remember { mutableStateOf(s.nickname) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("닉네임 변경") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(SessionViewModel.NICKNAME_MAX) },
                    singleLine = true,
                    supportingText = { Text("랭킹과 친구 목록에 보이는 이름 (최대 ${SessionViewModel.NICKNAME_MAX}자)") },
                )
            },
            confirmButton = { TextButton(onClick = { onRename(text); editing = false }, enabled = text.isNotBlank()) { Text("저장") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun FriendCodeCard(code: String?) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    SectionCard {
        Text("내 친구 코드", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(code ?: "------", fontSize = 28.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace, color = Gold)
            Row {
                IconButton(onClick = { code?.let { clipboard.setText(AnnotatedString(it)) } }, enabled = code != null) {
                    Icon(Icons.Default.ContentCopy, "복사")
                }
                IconButton(
                    onClick = {
                        code ?: return@IconButton
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "RunQuest 에서 같이 달려요! 내 친구 코드: $code")
                        context.startActivity(Intent.createChooser(send, "친구 코드 공유"))
                    },
                    enabled = code != null,
                ) { Icon(Icons.Default.Share, "공유") }
            }
        }
        Text("친구에게 이 코드를 알려 주면 서로 주간 랭킹을 비교할 수 있어요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FriendsCard(s: AccountUiState, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<String?>(null) }
    SectionCard {
        Text("친구 (${s.friends.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = FriendCode.normalize(it).take(FriendCode.LENGTH) },
                label = { Text("친구 코드 입력") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { onAdd(input); input = "" }, enabled = !s.busy && input.length == FriendCode.LENGTH) { Text("추가") }
        }
        if (s.friendsLoading) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp)) }
        } else if (s.friends.isEmpty()) {
            Text("아직 친구가 없어요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        s.friends.forEach { f ->
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(f.nickname, fontWeight = FontWeight.Medium)
                    Text("Lv.${f.level} · ${f.title}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { removing = f.uid }, enabled = !s.busy) { Icon(Icons.Default.Delete, "친구 삭제") }
            }
        }
    }
    removing?.let { uid ->
        val name = s.friends.firstOrNull { it.uid == uid }?.nickname ?: ""
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("친구 삭제") },
            text = { Text("$name 님을 친구 목록에서 삭제할까요?") },
            confirmButton = { TextButton(onClick = { onRemove(uid); removing = null }) { Text("삭제", color = Danger) } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("취소") } },
        )
    }
}

@Composable
private fun SyncCard(s: AccountUiState, onSync: () -> Unit) {
    SectionCard {
        Text("클라우드 동기화", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "러닝·아이템·캐릭터 변경은 자동으로 클라우드에 저장됩니다. 오프라인일 때는 모아 두었다가 연결되면 보냅니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "마지막 전체 동기화: " + if (s.lastSyncAt > 0) Instant.ofEpochMilli(s.lastSyncAt).atZone(ZoneId.systemDefault()).format(syncFormat) else "-",
        )
        OutlinedButton(onClick = onSync, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) {
            if (s.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("지금 동기화")
        }
    }
}

@Composable
private fun DangerZone(s: AccountUiState, onSignOut: () -> Unit, onDelete: (android.content.Context) -> Unit) {
    val context = LocalContext.current
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    SectionCard {
        OutlinedButton(onClick = { confirmSignOut = true }, enabled = !s.busy, modifier = Modifier.fillMaxWidth()) { Text("로그아웃") }
        Button(
            onClick = { confirmDelete = true },
            enabled = !s.busy,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Danger),
        ) { Text("계정 삭제") }
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("로그아웃") },
            text = { Text("기록을 클라우드에 저장한 뒤 로그아웃하고, 이 기기에서는 기록을 지웁니다. 다시 로그인하면 불러올 수 있어요.") },
            confirmButton = { TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("로그아웃") } },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("취소") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("계정을 삭제할까요?") },
            text = { Text("클라우드의 모든 기록, 캐릭터, 아이템, 친구 목록과 랭킹 정보가 영구 삭제되고 되돌릴 수 없습니다. 본인 확인을 위해 Google 로그인을 한 번 더 합니다.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete(context) }) { Text("영구 삭제", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}
