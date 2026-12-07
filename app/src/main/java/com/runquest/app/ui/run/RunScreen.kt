package com.runquest.app.ui.run

import com.runquest.app.ui.components.BossSprite
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import kotlinx.coroutines.delay
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import com.runquest.app.data.places.NearbyStops
import com.runquest.app.domain.CalorieCalculator
import com.runquest.app.domain.Drop
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.StopVisit
import androidx.compose.ui.text.style.TextOverflow
import com.runquest.app.domain.ExperienceCalculator
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.RunGoal
import com.runquest.app.domain.TrackingStatus
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.PixelImage
import com.runquest.app.ui.components.PixelSprites
import com.runquest.app.ui.components.ProfileDialog
import com.runquest.app.ui.components.RarityIcon
import com.runquest.app.ui.components.RunningHero
import com.runquest.app.ui.components.RunningPet
import com.runquest.app.ui.components.PetSprite
import com.runquest.app.ui.components.color
import com.runquest.app.ui.components.MapCamera
import com.runquest.app.ui.components.RouteMap
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.StatItem
import com.runquest.app.ui.components.XpBar
import com.runquest.app.ui.theme.AppTheme
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.OnDarkOverlay
import com.runquest.app.ui.theme.Gold
import java.util.Locale

/** 러닝을 시작할 때 요청하는 실행 중 권한 (Android 버전마다 다름) */
internal fun runtimePermissions(sdk: Int = Build.VERSION.SDK_INT): List<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (sdk >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    // 선택 권한: 걸음 수 검사·케이던스 (거부해도 러닝 가능)
    if (sdk >= Build.VERSION_CODES.Q) add(Manifest.permission.ACTIVITY_RECOGNITION)
}

private val requiredPermissions: Array<String> = runtimePermissions().toTypedArray()

private fun Context.hasFineLocation() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@Composable
fun RunScreen(viewModel: RunViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    var hasPermission by remember { mutableStateOf(context.hasFineLocation()) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    var askProfile by remember { mutableStateOf(false) }
    // 지도를 끌어 둘러보면 따라가기를 끄고, 내 위치 버튼으로 다시 켠다
    var followMap by rememberSaveable { mutableStateOf(true) }
    // 지도에서 누른 거점 (잠깐 이름을 보여 준다)과 거점 안내 창
    var selectedStop by remember { mutableStateOf<StopPoint?>(null) }
    var explainStops by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        askedOnce = true
        hasPermission = context.hasFineLocation()
    }

    val tracking = state.tracking
    val idle = tracking.status == TrackingStatus.IDLE

    // 대기 화면에서는 현재 좌표를 미리 보여준다.
    DisposableEffect(hasPermission, idle) {
        if (hasPermission && idle) viewModel.startPreview()
        onDispose { viewModel.stopPreview() }
    }

    if (!hasPermission) {
        PermissionRequest(denied = askedOnce, onRequest = { launcher.launch(requiredPermissions) })
        return
    }

    val currentLocation = tracking.lastLocation ?: state.preview?.latLng
    val accuracy = tracking.lastAccuracyMeters ?: state.preview?.accuracyMeters

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            val stopsOn = state.stops.status != NearbyStops.Status.OFF
            RouteMap(
                segments = tracking.segments,
                currentLocation = currentLocation,
                modifier = Modifier.fillMaxSize(),
                camera = if (followMap) MapCamera.FOLLOW else MapCamera.FREE,
                onUserPan = { followMap = false },
                stops = if (stopsOn) state.stops.stops else emptyList(),
                visitedStops = state.stops.visitedToday + tracking.stopVisits.map { it.stopId },
                onStopClick = { selectedStop = it },
            )
            // 내 캐릭터와 동행 펫: 달리는 동안 걸음 속도에 맞춰 달리고(펫은 깡충), 대기·일시정지 중에는 서 있다
            Row(
                Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                val running = tracking.status == TrackingStatus.RUNNING
                state.look?.let { look ->
                    RunningHero(
                        look = look,
                        running = running,
                        size = 72.dp,
                        stepsPerMinute = tracking.cadenceSpm,
                        contentDescription = "내 캐릭터",
                    )
                }
                state.companion?.let { pet ->
                    RunningPet(
                        species = pet.species,
                        running = running,
                        size = 54.dp,
                        stepsPerMinute = tracking.cadenceSpm,
                        contentDescription = "동행 펫 ${pet.species.label}",
                    )
                }
            }
            if (!followMap) {
                SmallFloatingActionButton(
                    onClick = { followMap = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 32.dp),
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "내 위치 따라가기")
                }
            }
            GpsChip(
                accuracy = accuracy,
                weak = tracking.weakSignal || currentLocation == null,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            )
            if (stopsOn) {
                StopsChip(
                    stops = state.stops,
                    visitedThisRun = tracking.stopVisits.count { it.stopId !in state.stops.visitedToday },
                    onClick = { explainStops = true },
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                )
            }
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 52.dp, start = 12.dp, end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StopBanner(tracking.stopVisits)
                DropBanner(tracking.nonStopDrops)
                selectedStop?.let { stop ->
                    StopInfo(
                        stop = stop,
                        visited = stop.id in state.stops.visitedToday || tracking.stopVisits.any { it.stopId == stop.id },
                        onDismiss = { selectedStop = null },
                    )
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (idle) {
                SectionCard {
                    Text("다음 레벨까지", style = MaterialTheme.typography.labelLarge)
                    XpBar(state.levelInfo)
                }
                GoalPicker(state.goal, onSelect = viewModel::selectGoal)
                CoordinateCard(currentLocation?.latitude, currentLocation?.longitude, accuracy)
            } else {
                if (tracking.recovered) RecoveredBanner(tracking.distanceMeters, tracking.saveFailed)
                LiveStats(state)
            }

            ControlButtons(
                status = tracking.status,
                saving = state.saving,
                enabled = currentLocation != null || !idle,
                onStart = { if (state.profile == null && state.bodyConsent) askProfile = true else viewModel.start() },
                onPause = viewModel::pause,
                onResume = viewModel::resume,
                onStop = { confirmStop = true },
            )
        }
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text("모험을 마칠까요?") },
            text = { Text("${Formatters.km(tracking.distanceMeters)} km 를 달렸습니다. 기록을 저장하고 보상을 받습니다.") },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; viewModel.stop() }) { Text("종료") }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("계속 달리기") } },
        )
    }

    if (askProfile) {
        ProfileDialog(
            initial = null,
            title = "모험가 등록",
            message = "칼로리 소모량을 계산하려면 신체 정보가 필요해요. 처음 한 번만 입력하면 됩니다.",
            confirmLabel = "저장하고 시작",
            onSave = { askProfile = false; viewModel.saveProfileAndStart(it) },
            onDismiss = { askProfile = false },
        )
    }

    result?.let { RewardDialog(it, onDismiss = viewModel::dismissResult) }

    if (explainStops) {
        StopsHelpDialog(state.stops, onRetry = { viewModel.retryStops(); explainStops = false }, onDismiss = { explainStops = false })
    }

    message?.let {
        AlertDialog(
            onDismissRequest = viewModel::dismissMessage,
            text = { Text(it) },
            confirmButton = { TextButton(onClick = viewModel::dismissMessage) { Text("확인") } },
        )
    }
}

@Composable
private fun PermissionRequest(denied: Boolean, onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Default.LocationOn, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("위치 권한이 필요해요", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "달린 거리와 속도를 GPS 로 측정해 캐릭터의 경험치로 바꿉니다.\n" +
                "'정확한 위치'를 허용해 주세요. 알림 권한은 화면이 꺼져도 기록이 계속되는 것을 보여주는 데, " +
                "신체 활동 권한은 걸음 수(케이던스)와 걸음 없는 이동 검사에 사용됩니다.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (denied) {
            Spacer(Modifier.height(8.dp))
            Text(
                "권한이 거부되었습니다. 다시 요청해도 창이 뜨지 않으면 설정 > 앱 > RunQuest > 권한에서 허용해 주세요.",
                textAlign = TextAlign.Center,
                color = Danger,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text("권한 허용하기") }
    }
}

@Composable
private fun GpsChip(accuracy: Float?, weak: Boolean, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val (text, color) = when {
        accuracy == null -> "GPS 검색 중…" to c.overlayMuted
        weak -> "GPS 약함 (±${accuracy.toInt()}m)" to c.overlayBad
        accuracy <= 10f -> "GPS 좋음 (±${accuracy.toInt()}m)" to c.overlayGood
        else -> "GPS 보통 (±${accuracy.toInt()}m)" to c.overlayWarn
    }
    Row(
        modifier.background(c.overlay, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(color, RoundedCornerShape(50)))
        Spacer(Modifier.size(6.dp))
        Text(text, color = c.onOverlay, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun CoordinateCard(lat: Double?, lng: Double?, accuracy: Float?) {
    SectionCard {
        Text("현재 위치", style = MaterialTheme.typography.labelLarge)
        if (lat == null || lng == null) {
            Text("위치를 찾는 중입니다… 실외에서 잠시 기다려 주세요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                String.format(Locale.US, "위도 %.6f · 경도 %.6f", lat, lng),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            accuracy?.let {
                Text("정확도 ±${it.toInt()}m", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun LiveStats(state: RunUiState) {
    val t = state.tracking
    val xpPreview = ExperienceCalculator.calculate(t.distanceMeters, t.activeMillis)
    val kcal = state.profile?.let { CalorieCalculator.kcal(it.weightKg, t.distanceMeters, t.activeMillis) }
    SectionCard {
        Text(
            when {
                t.status == TrackingStatus.PAUSED && t.autoPaused -> "⏸ 자동 일시정지 — 움직이면 다시 시작해요"
                t.status == TrackingStatus.PAUSED -> "⏸ 일시정지"
                else -> "🏃 달리는 중"
            },
            style = MaterialTheme.typography.labelLarge,
            color = if (t.status == TrackingStatus.PAUSED) Gold else MaterialTheme.colorScheme.primary,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
            Text(Formatters.km(t.distanceMeters), fontSize = 56.sp, fontWeight = FontWeight.Black)
            Text(" km", fontSize = 20.sp, modifier = Modifier.padding(bottom = 10.dp))
        }
        t.goal?.let { GoalProgress(it, t.goalProgress ?: 0.0, it.remaining(t.distanceMeters, t.activeMillis)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatItem(Formatters.duration(t.activeMillis), "시간", Modifier.weight(1f))
            StatItem(Formatters.pace(t.paceSecPerKm), "페이스", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            StatItem(Formatters.kcal(kcal), "소모 kcal", Modifier.weight(1f))
            StatItem("+${xpPreview.totalXp}", "예상 XP (${xpPreview.band.label} ×${xpPreview.band.multiplier})", Modifier.weight(1f))
        }
        if (t.splits.isNotEmpty() || t.cadenceSpm != null) {
            Text(
                listOfNotNull(
                    t.splits.lastOrNull()?.let { "직전 ${it.index + 1}km ${Formatters.pace(it.paceSecPerKm)}" },
                    t.cadenceSpm?.let { "케이던스 ${it.toInt()} spm" },
                ).joinToString("  ·  "),
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            GoldIcon()
            Text(" ${t.goldCollected} 골드  ·  ", fontWeight = FontWeight.Medium)
            PixelImage(PixelSprites.chest, contentDescription = null, size = 18.dp)
            Text(" 아이템 ${t.itemsCollected}개", fontWeight = FontWeight.Medium)
            Text(
                "  (다음 상자까지 ${(500 - (t.distanceMeters % 500)).toInt()}m)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.nextHatch?.let { (rarity, meters) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                PixelImage(PixelSprites.egg(rarity), contentDescription = null, size = 18.dp)
                Text(
                    if (meters <= 0.0) " 알 ${state.eggCount}개 · 종료하면 부화해요! 🐣" else " 알 ${state.eggCount}개 · 다음 부화까지 ${Formatters.km(meters)} km",
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        if (t.flaggedDistanceMeters > 0 || t.rejectedPoints > 0 || t.noStepFlaggedMeters > 0) {
            HorizontalDivider()
            Text(
                buildString {
                    append("필터링된 좌표 ${t.rejectedPoints}개")
                    if (t.flaggedDistanceMeters > 0) {
                        append(" · 비정상 속도 구간 ${t.flaggedDistanceMeters.toInt()}m 제외")
                    }
                    if (t.noStepFlaggedMeters > 0) {
                        append(" · 걸음 없는 이동 ${t.noStepFlaggedMeters.toInt()}m 제외")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (t.flaggedDistanceMeters > 0 || t.noStepFlaggedMeters > 0) Danger else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ControlButtons(
    status: TrackingStatus,
    saving: Boolean,
    enabled: Boolean,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    val big = Modifier.height(56.dp)
    when {
        saving -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            CircularProgressIndicator()
        }
        status == TrackingStatus.IDLE -> Button(
            onClick = onStart,
            enabled = enabled,
            modifier = big.fillMaxWidth(),
        ) {
            Icon(Icons.AutoMirrored.Filled.DirectionsRun, null)
            Spacer(Modifier.size(8.dp))
            Text(if (enabled) "모험 시작" else "GPS 대기 중…", fontSize = 18.sp)
        }
        else -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (status == TrackingStatus.RUNNING) {
                OutlinedButton(onClick = onPause, modifier = big.weight(1f)) {
                    Icon(Icons.Default.Pause, null); Spacer(Modifier.size(6.dp)); Text("일시정지")
                }
            } else {
                Button(onClick = onResume, modifier = big.weight(1f)) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.size(6.dp)); Text("재개")
                }
            }
            Button(
                onClick = onStop,
                modifier = big.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppTheme.colors.dangerContainer,
                    contentColor = AppTheme.colors.onDangerContainer,
                ),
            ) {
                Icon(Icons.Default.Stop, null); Spacer(Modifier.size(6.dp)); Text("종료")
            }
        }
    }
}

/** 대기 화면: 이번 러닝의 목표 (없음 / 거리 / 시간 + 프리셋) */
@Composable
private fun GoalPicker(goal: RunGoal?, onSelect: (RunGoal?) -> Unit) {
    SectionCard {
        Text("이번 목표", style = MaterialTheme.typography.labelLarge)
        val selectedType = when (goal) {
            null -> 0
            is RunGoal.Distance -> 1
            is RunGoal.Time -> 2
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("없음", "거리", "시간").forEachIndexed { i, label ->
                SegmentedButton(
                    selected = selectedType == i,
                    onClick = {
                        onSelect(
                            when (i) {
                                0 -> null
                                1 -> goal as? RunGoal.Distance ?: RunGoal.DISTANCE_PRESETS[1]
                                else -> goal as? RunGoal.Time ?: RunGoal.TIME_PRESETS[1]
                            },
                        )
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = 3),
                ) { Text(label) }
            }
        }
        if (goal != null) {
            val presets = if (goal is RunGoal.Distance) RunGoal.DISTANCE_PRESETS else RunGoal.TIME_PRESETS
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { preset ->
                    FilterChip(
                        selected = preset == goal,
                        onClick = { onSelect(preset) },
                        label = { Text(preset.label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Text(
                "절반과 목표 지점에서 음성으로 알려 드려요. 목표를 넘겨도 종료할 때까지 계속 기록합니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 러닝 중: 목표 진행률 */
@Composable
private fun GoalProgress(goal: RunGoal, progress: Double, remaining: String?) {
    val reached = progress >= 1.0
    val color = if (reached) AppTheme.colors.success else MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("🎯 목표 ${goal.label}", style = MaterialTheme.typography.labelLarge)
            Text(
                if (reached) "달성!" else "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelLarge,
                color = color,
                fontWeight = FontWeight.Bold,
            )
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0.0, 1.0).toFloat() },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = color,
            strokeCap = StrokeCap.Round,
        )
        Text(
            remaining ?: "목표를 달성했어요! 종료할 때까지 계속 기록합니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RewardDialog(result: RunResult, onDismiss: () -> Unit) {
    val outcome = result.outcome
    val xp = outcome.runXp
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (outcome.leveledUp) "🎉 레벨 업! Lv.${outcome.levelBefore} → Lv.${outcome.levelAfter}" else "⚔️ 모험 완료!") },
        text = {
            // 거점·부화·퀘스트가 한꺼번에 나오면 작은 화면에서 넘치므로 스크롤
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${Formatters.km(xp.distanceMeters)} km · 페이스 ${Formatters.pace(xp.paceSecPerKm)}")
                result.goal?.let { goal ->
                    if (result.goalReached) {
                        Text("🎯 목표 ${goal.label} 달성!", color = AppTheme.colors.success, fontWeight = FontWeight.Bold)
                    } else {
                        Text("🎯 목표 ${goal.label}의 ${((result.goalProgress ?: 0.0) * 100).toInt()}% 달성")
                    }
                }
                outcome.caloriesKcal?.let { Text("🔥 소모 칼로리 ${Formatters.kcal(it)} kcal") }
                if (outcome.drops.isNotEmpty()) {
                    HorizontalDivider()
                    Text("전리품", style = MaterialTheme.typography.labelLarge)
                    if (outcome.goldEarned > 0) {
                        // 거점 골드도 합계에 들어 있다 (거점별 골드는 아래 거점 목록에)
                        val stopGold = outcome.stopVisits.sumOf { it.gold }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            GoldIcon(); Text(" ${outcome.goldEarned} 골드" + if (stopGold > 0) " (거점 $stopGold 포함)" else "")
                        }
                    }
                    outcome.itemsFound.forEach { drop ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RarityIcon(drop.template, drop.rarity, drop.level, 28.dp)
                            Text("  ${drop.displayName}", color = drop.rarity.color, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                if (outcome.stopVisits.isNotEmpty()) {
                    HorizontalDivider()
                    Text("📍 거점 ${outcome.stopVisits.size}곳", style = MaterialTheme.typography.labelLarge)
                    outcome.stopVisits.forEach { v -> StopVisitRow(v) }
                    if (outcome.eggsFound.isNotEmpty()) {
                        Text(
                            "알은 달린 거리만큼 자라 부화해요 (일반 2 km ~ 전설 10 km).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (outcome.hatched.isNotEmpty()) {
                    HorizontalDivider()
                    Text("🐣 알이 부화했어요!", style = MaterialTheme.typography.labelLarge)
                    outcome.hatched.forEach { pet ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PetSprite(pet.species, 40.dp)
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(pet.displayName, color = pet.rarity.color, fontWeight = FontWeight.Bold)
                                Text(
                                    pet.stats.nonZero().joinToString(" · ") { (label, v) -> "$label +$v" },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                    Text(
                        "인벤토리 > 펫에서 동행시키면 능력치와 전투력이 올라가요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "기본 ${xp.baseXp} XP × ${xp.band.multiplier} (${xp.band.label}) = +${xp.totalXp} XP",
                    fontWeight = FontWeight.Medium,
                )
                outcome.raid?.let { raid ->
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BossSprite(raid.boss, 24.dp, contentDescription = null)
                        Text("  월드보스 ${raid.boss.name}", style = MaterialTheme.typography.labelLarge)
                    }
                    Text("⚔️ 이번 주 ${Formatters.km(raid.weekDistanceMeters)} km × 전투력 ${"%,d".format(raid.combatPower)} = ${"%,d".format(raid.weekDamage)} 피해", fontWeight = FontWeight.Medium)
                }
                if (outcome.newRecords.isNotEmpty()) {
                    HorizontalDivider()
                    Text("🏅 새 기록", style = MaterialTheme.typography.labelLarge)
                    outcome.newRecords.forEach { nr ->
                        Text(
                            buildString {
                                append("${nr.record.kind.label} ${nr.record.display}")
                                append(nr.previous?.let { " (이전 ${it.display})" } ?: " (첫 기록)")
                            },
                            color = Gold,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (outcome.completedQuests.isNotEmpty()) {
                    HorizontalDivider()
                    Text("퀘스트 완료", style = MaterialTheme.typography.labelLarge)
                    outcome.completedQuests.forEach { Text("✅ ${it.title}  +${it.rewardXp} XP") }
                }
                if (outcome.newAchievements.isNotEmpty()) {
                    HorizontalDivider()
                    Text("업적 해금", style = MaterialTheme.typography.labelLarge)
                    outcome.newAchievements.forEach { Text("${it.emoji} ${it.title} — ${it.description}") }
                }
                HorizontalDivider()
                Text("총 획득 +${outcome.xpGained} XP", fontWeight = FontWeight.Bold, color = Gold)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("확인") } },
    )
}

/** 새 드롭이 생기면 3초 동안 지도 위에 띄우는 배너 */
@Composable
private fun DropBanner(drops: List<Drop>, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf<Drop?>(null) }
    var lastCount by remember { mutableStateOf(drops.size) }
    LaunchedEffect(drops.size) {
        if (drops.size > lastCount) {
            shown = drops.last()
            lastCount = drops.size
            delay(3_000)
            shown = null
        } else {
            lastCount = drops.size
        }
    }
    AnimatedVisibility(visible = shown != null, modifier = modifier, enter = fadeIn() + slideInVertically(), exit = fadeOut()) {
        val d = shown ?: return@AnimatedVisibility
        // 지도 위 배너는 두 모드 모두 어두운 바탕이므로 다크 팔레트로 그린다
        OnDarkOverlay {
            Row(
                Modifier.background(AppTheme.colors.overlay, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (d) {
                    is Drop.Gold -> {
                        PixelImage(PixelSprites.coin, contentDescription = null, size = 28.dp)
                        Text("  ${d.amount} 골드 획득!", color = AppTheme.colors.onOverlay, fontWeight = FontWeight.Bold)
                    }
                    is Drop.NewItem -> {
                        // 상자에서 나온 아이템: 상자 + 등급 색 아이템 아이콘
                        PixelImage(PixelSprites.chest, contentDescription = null, size = 28.dp)
                        Spacer(Modifier.size(6.dp))
                        RarityIcon(d.template, d.rarity, d.level, 28.dp)
                        Text("  ${d.displayName} 획득!", color = d.rarity.color, fontWeight = FontWeight.Bold)
                    }
                    is Drop.Egg -> Text("🥚 ${d.rarity.label} 알 획득!", color = d.rarity.color, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** 결과 창의 거점 한 줄: 아이콘 · 이름 · 골드 · 알 */
@Composable
private fun StopVisitRow(v: StopVisit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelImage(PixelSprites.stop(v.kind), contentDescription = v.kind?.label, size = 20.dp)
        Text("  ${v.name}", Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("  +${v.gold}", color = Gold, fontWeight = FontWeight.Medium)
        v.egg?.let { egg ->
            Text("  ")
            PixelImage(PixelSprites.egg(egg), contentDescription = null, size = 18.dp)
            Text(" ${egg.label} 알", color = egg.color, fontWeight = FontWeight.Medium)
        }
    }
}

/** 지도 오른쪽 위: 주변 거점 수와 오늘 받은 수. 누르면 거점 안내 */
@Composable
private fun StopsChip(stops: NearbyStops, visitedThisRun: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = AppTheme.colors
    val text = when {
        stops.stops.isNotEmpty() -> "주변 거점 ${stops.stops.size}곳 · 오늘 ${stops.visitedCount + visitedThisRun}곳"
        stops.status == NearbyStops.Status.OUTSIDE -> "이 지역은 거점이 없어요"
        stops.status == NearbyStops.Status.ERROR -> "거점을 불러오지 못했어요"
        stops.status == NearbyStops.Status.READY -> "주변에 거점이 없어요"
        else -> "거점 찾는 중…"
    }
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(c.overlay)
            .clickable(role = Role.Button, onClickLabel = "거점 안내 보기", onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelImage(PixelSprites.stop(StopKind.PARK), contentDescription = null, size = 16.dp)
        Spacer(Modifier.size(6.dp))
        Text(text, color = c.onOverlay, style = MaterialTheme.typography.labelMedium)
    }
}

/** 거점을 지나 보상을 받으면 4초 동안 지도 위에 띄우는 배너 */
@Composable
private fun StopBanner(visits: List<StopVisit>) {
    var shown by remember { mutableStateOf<StopVisit?>(null) }
    var lastCount by remember { mutableStateOf(visits.size) }
    LaunchedEffect(visits.size) {
        if (visits.size > lastCount) {
            shown = visits.last()
            lastCount = visits.size
            delay(4_000)
            shown = null
        } else {
            lastCount = visits.size
        }
    }
    AnimatedVisibility(visible = shown != null, enter = fadeIn() + slideInVertically(), exit = fadeOut()) {
        val v = shown ?: return@AnimatedVisibility
        OnDarkOverlay {
            Row(
                Modifier.background(AppTheme.colors.overlay, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelImage(PixelSprites.stop(v.kind), contentDescription = null, size = 32.dp)
                Spacer(Modifier.size(10.dp))
                Column {
                    Text("거점 · ${v.name}", color = AppTheme.colors.onOverlay, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelImage(PixelSprites.coin, contentDescription = null, size = 16.dp)
                        Text(" +${v.gold} 골드", color = AppTheme.colors.onOverlay)
                        v.egg?.let { egg ->
                            Text("  ·  ", color = AppTheme.colors.onOverlay)
                            PixelImage(PixelSprites.egg(egg), contentDescription = null, size = 16.dp)
                            Text(" ${egg.label} 알!", color = egg.color, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/** 지도에서 누른 거점: 이름·종류와 오늘 받을 수 있는지. 4초 뒤 또는 누르면 사라진다. */
@Composable
private fun StopInfo(stop: StopPoint, visited: Boolean, onDismiss: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(stop) {
        delay(4_000)
        dismiss()
    }
    OnDarkOverlay {
        Row(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(AppTheme.colors.overlay)
                .clickable(onClickLabel = "닫기", onClick = onDismiss)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelImage(PixelSprites.stop(stop.kind), contentDescription = null, size = 32.dp, alpha = if (visited) 0.5f else 1f)
            Spacer(Modifier.size(10.dp))
            Column {
                Text(stop.name, color = AppTheme.colors.onOverlay, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (visited) "${stop.kind.label} · 오늘은 이미 받았어요 (자정에 다시)" else "${stop.kind.label} · 지나가면 골드와 알을 받을 수 있어요",
                    color = AppTheme.colors.onOverlay.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

/** 거점 안내 (거점 칩을 누르면) */
@Composable
private fun StopsHelpDialog(stops: NearbyStops, onRetry: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { PixelImage(PixelSprites.stop(StopKind.PARK), contentDescription = null, size = 32.dp) },
        title = { Text("거점") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("공원·조형물·도서관·전망대 같은 실제 장소예요. 달리면서 지나가면 골드를 받고, 20% 확률로 펫 알이 나와요.")
                Text("거점마다 하루 한 번 받을 수 있어요(자정에 초기화). 오늘 받은 곳은 지도에서 흐리게 보여요.")
                Text("알은 달린 거리만큼 자라 부화해요. 부화한 펫은 인벤토리 > 펫에서 동행시킬 수 있어요.")
                listOf(StopKind.entries.take(4), StopKind.entries.drop(4)).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        row.forEach { kind ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PixelImage(PixelSprites.stop(kind), contentDescription = null, size = 16.dp)
                                Text(" ${kind.label}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (stops.status == NearbyStops.Status.OUTSIDE) {
                    Text("거점 데이터는 한국 안의 장소만 들어 있어요. 한국 밖에서는 거점이 보이지 않아요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    if (stops.status == NearbyStops.Status.ERROR) {
                        Text("지금은 주변 거점을 불러오지 못했어요. 잠시 뒤 자동으로 다시 시도합니다.", color = Danger)
                    }
                    // 실패 이유 (저장된 목록으로 계속 쓰는 중이어도 보여 준다)
                    stops.error?.let { Text("이유: $it", color = Danger, style = MaterialTheme.typography.bodySmall) }
                }
                Text(
                    "거점은 앱에 든 OpenStreetMap 데이터(© OpenStreetMap contributors)에서 기기 안에서만 찾아요. 위치는 밖으로 보내지 않아요. " +
                        "설정 > 개인정보 > 주변 거점 찾기에서 끌 수 있어요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("확인") } },
        dismissButton = if (stops.error != null && stops.status != NearbyStops.Status.LOADING && stops.status != NearbyStops.Status.OUTSIDE) {
            { TextButton(onClick = onRetry) { Text("다시 시도") } }
        } else {
            null
        },
    )
}

/** 앱이 강제 종료된 뒤, 또는 기록 저장에 실패해 되돌린 러닝 안내 */
@Composable
private fun RecoveredBanner(distanceMeters: Double, saveFailed: Boolean) {
    SectionCard {
        Text(
            if (saveFailed) "⚠️ 기록을 저장하지 못해 러닝을 되돌렸어요" else "⚠️ 앱이 종료되어 러닝이 일시정지되었어요",
            fontWeight = FontWeight.Bold,
            color = Gold,
        )
        Text(
            "지금까지의 기록(${Formatters.km(distanceMeters)} km, 전리품 포함)은 기기에 남아 있습니다. " +
                "재개를 누르면 현재 위치에서 이어 달리고, 종료를 누르면 지금까지의 기록으로 보상을 받습니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
