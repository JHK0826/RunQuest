package com.runquest.app.ui.settings

import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.data.settings.ThemeMode
import com.runquest.app.service.VoiceCoach
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Danger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: (() -> Unit)? = null,
    onOpenPrivacyPolicy: () -> Unit = {},
    onOpenAccount: (() -> Unit)? = null,
    viewModel: SettingsViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val message by viewModel.message.collectAsStateWithLifecycle()
    val working by viewModel.working.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.dismissMessage() } }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val stepPermission by viewModel.stepPermission.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.refreshPermission() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshPermission()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("설정") },
                navigationIcon = { onBack?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") } } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            onOpenAccount?.let { open ->
                SectionCard {
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.AccountCircle, null)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text("계정", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("닉네임, 동기화, 로그아웃, 계정 삭제", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            SectionCard {
                Text("화면", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("테마", fontWeight = FontWeight.Medium)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { i, mode ->
                        SegmentedButton(
                            selected = settings.themeMode == mode,
                            onClick = { viewModel.update { it.copy(themeMode = mode) } },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = ThemeMode.entries.size),
                        ) { Text(mode.label) }
                    }
                }
                Note("시스템 설정을 고르면 기기의 다크 모드 설정을 따릅니다. 다크 모드에서는 지도도 어둡게 표시합니다.")
            }

            SectionCard {
                Text("러닝", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                SettingSwitch(
                    title = "자동 일시정지",
                    description = "10초 동안 움직이지 않으면 멈추고, 다시 달리면 이어서 기록합니다. 신호 대기 시간이 페이스에 들어가지 않아요.",
                    checked = settings.autoPause,
                    onChange = { v -> viewModel.update { it.copy(autoPause = v) } },
                )
                HorizontalDivider()
                SettingSwitch(
                    title = "음성 안내",
                    description = "1km마다 거리·시간·구간 페이스를 알려 주고, 자동 일시정지·재개도 알려 줍니다.",
                    checked = settings.voiceGuidance,
                    onChange = { v -> viewModel.update { it.copy(voiceGuidance = v) } },
                )
                SettingSwitch(
                    title = "아이템 획득 안내",
                    description = "희귀 등급 이상의 아이템이나 거점 보상을 받으면 알려 줍니다.",
                    checked = settings.voiceItemDrops,
                    enabled = settings.voiceGuidance,
                    onChange = { v -> viewModel.update { it.copy(voiceItemDrops = v) } },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = viewModel::testVoice) { Text("음성 미리 듣기") }
                    val msg = when (voiceStatus) {
                        VoiceCoach.Status.UNSUPPORTED -> "한국어 음성을 쓸 수 없어요. 기기 설정 > 텍스트 음성 변환에서 한국어 음성 데이터를 설치해 주세요."
                        VoiceCoach.Status.INITIALIZING -> "음성 엔진 준비 중…"
                        else -> null
                    }
                    msg?.let {
                        Text(
                            it,
                            modifier = Modifier.padding(start = 12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (voiceStatus == VoiceCoach.Status.UNSUPPORTED) Danger else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider()
                SettingSwitch(
                    title = "걸음 수 검사",
                    description = "걸음 없이 빠르게 이동한 구간(자전거·킥보드 등)을 거리에서 뺍니다. 걸음 수와 케이던스도 기록합니다.",
                    checked = settings.cadenceCheck,
                    onChange = { v -> viewModel.update { it.copy(cadenceCheck = v) } },
                )
                when {
                    !viewModel.stepSensorAvailable -> Note("이 기기에는 걸음 센서가 없어 걸음 수 검사를 하지 않습니다.")
                    !stepPermission -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Note("신체 활동 권한이 없어 걸음 수를 읽지 못합니다.", Modifier.weight(1f))
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            OutlinedButton(onClick = { permissionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION) }) { Text("권한 허용") }
                        }
                    }
                    else -> Note("걸음 센서 사용 중 ✅")
                }
            }

            SectionCard {
                Text("개인정보", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val cloud = viewModel.cloudEnabled
                var confirmWithdraw by remember { mutableStateOf(false) }
                SettingSwitch(
                    title = "신체 정보 수집·이용 동의 (선택)",
                    description = "키·몸무게·출생 연도·성별로 소모 칼로리·BMI·기초대사량을 계산합니다. 끄면 입력한 신체 정보를 기기와 클라우드에서 지웁니다.",
                    checked = settings.consent.bodyInfo,
                    onChange = { v -> if (v) viewModel.setBodyInfoConsent(true) else confirmWithdraw = true },
                )
                if (settings.consent.agreedAt > 0) {
                    Note("필수 항목(처리방침·위치정보·만 14세 이상) 동의: ${consentDate(settings.consent.agreedAt)}. 필수 동의를 철회하려면 앱을 삭제하고, 로그인했다면 먼저 계정 화면에서 계정을 삭제하세요.")
                }
                if (confirmWithdraw) {
                    AlertDialog(
                        onDismissRequest = { confirmWithdraw = false },
                        title = { Text("신체 정보 동의 철회") },
                        text = { Text("입력한 키·몸무게·출생 연도·성별을 지우고, 앞으로 칼로리·BMI·기초대사량을 계산하지 않습니다. 이미 저장된 러닝의 칼로리 기록은 남습니다.") },
                        confirmButton = { TextButton(onClick = { confirmWithdraw = false; viewModel.setBodyInfoConsent(false) }) { Text("철회") } },
                        dismissButton = { TextButton(onClick = { confirmWithdraw = false }) { Text("취소") } },
                    )
                }
                HorizontalDivider()
                SettingSwitch(
                    title = "주변 거점 찾기",
                    description = "러닝 중·대기 화면에서 내 위치 주변 약 2 km의 공원·조형물·도서관 등을 앱에 든 OpenStreetMap 데이터(한국)에서 찾습니다. " +
                        "기기 안에서만 찾고 위치를 보내지 않습니다. 끄면 거점 보상을 받을 수 없고, 기기에 저장된 주변 거점 목록을 지웁니다.",
                    checked = settings.findStops,
                    onChange = { v -> viewModel.update { it.copy(findStops = v) } },
                )
                HorizontalDivider()
                if (!cloud) Note("로컬 전용 모드이거나 로그인하지 않아 클라우드에 아무것도 올리지 않습니다.")
                SettingSwitch(
                    title = "경로를 클라우드에 저장",
                    description = "끄면 러닝 경로(위치 좌표)는 이 기기에만 저장합니다. 거리·시간 등 기록은 계속 저장됩니다.",
                    checked = settings.uploadRoutes,
                    enabled = cloud,
                    onChange = { v -> viewModel.updatePrivacy { it.copy(uploadRoutes = v) } },
                )
                if (cloud && !settings.uploadRoutes) {
                    OutlinedButton(onClick = viewModel::deleteCloudRoutes, enabled = !working) { Text("이미 올린 경로 삭제") }
                }
                HorizontalDivider()
                SettingSwitch(
                    title = "신체 정보를 클라우드에 저장",
                    description = "끄면 키·몸무게·출생 연도·성별을 클라우드에서 지우고 이 기기에만 둡니다.",
                    checked = settings.uploadBodyInfo,
                    enabled = cloud && settings.consent.bodyInfo,
                    onChange = { v -> viewModel.updatePrivacy { it.copy(uploadBodyInfo = v) } },
                )
                HorizontalDivider()
                SettingSwitch(
                    title = "랭킹 참여",
                    description = "끄면 랭킹(거리·전투력·레벨)과 월드보스에서 빠지고 기록을 올리지 않습니다. 친구 목록에는 계속 보입니다.",
                    checked = settings.joinLeaderboard,
                    enabled = cloud,
                    onChange = { v -> viewModel.updatePrivacy { it.copy(joinLeaderboard = v) } },
                )
                HorizontalDivider()
                Text(
                    "개인정보 처리방침 보기 ›",
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenPrivacyPolicy).padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun consentDate(millis: Long): String =
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
