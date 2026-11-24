package com.runquest.app.ui.settings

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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.runquest.app.service.VoiceCoach
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.theme.Danger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    privacySection: @Composable () -> Unit = {},
    viewModel: SettingsViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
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
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                    description = "희귀 등급 이상의 아이템을 얻으면 알려 줍니다.",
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

            privacySection()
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
