package com.runquest.app.ui.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.Egg
import com.runquest.app.domain.EggRules
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.Pet
import com.runquest.app.domain.PetSynthesis
import com.runquest.app.domain.Rarity
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.EggIcon
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.PetIcon
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.color
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold
import kotlin.math.roundToInt

/** 인벤토리 > 펫: 동행 펫, 알 진행, 펫 목록. 펫을 누르면 동행·강화 시트가 열린다. */
@Composable
fun PetPane(
    onOpenSynthesis: () -> Unit,
    viewModel: PetViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    if (!state.loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(72.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { PetHeader(state, onOpenSynthesis) }
            item(span = { GridItemSpan(maxLineSpan) }) { CompanionCard(state.companion, hasPets = state.pets.isNotEmpty(), onSelect = viewModel::select) }
            item(span = { GridItemSpan(maxLineSpan) }) { EggCard(state.eggs) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("펫 ${state.pets.size}마리", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (state.pets.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "아직 펫이 없어요.\n알을 부화시키면 펫이 생겨요! 🐣",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.pets, key = { it.id }) { pet ->
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable { viewModel.select(pet) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PetIcon(pet, 64.dp)
                    Text(pet.species.label, style = MaterialTheme.typography.labelSmall, color = pet.rarity.color, maxLines = 1)
                    Text("Lv.${pet.level}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    state.selected?.let { pet ->
        PetSheet(
            pet = pet,
            companion = state.companion?.takeIf { it.id != pet.id },
            gold = state.gold,
            powerDelta = state.powerDeltas[pet.id] ?: 0,
            onDismiss = { viewModel.select(null) },
            onToggleCompanion = { viewModel.toggleCompanion(pet) },
            onEnhance = { viewModel.enhance(pet) },
        )
    }
}

@Composable
private fun PetHeader(state: PetUiState, onOpenSynthesis: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoldIcon(28.dp)
                Text(" ${"%,d".format(state.gold)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Gold)
            }
            Text("펫 ${state.pets.size}마리 · 알 ${state.eggs.size}개", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("⚔️ 전투력 ${"%,d".format(state.currentPower)}", fontWeight = FontWeight.Bold)
        OutlinedButton(onClick = onOpenSynthesis, enabled = state.pets.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text("펫 합성") }
        if (state.canSynthesize) {
            Text(
                "✨ 같은 등급 펫 ${PetSynthesis.REQUIRED}마리가 모였어요. 합성하면 다음 등급 펫 1마리가 돼요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun CompanionCard(companion: Pet?, hasPets: Boolean, onSelect: (Pet) -> Unit) {
    SectionCard {
        Text("동행 펫", style = MaterialTheme.typography.labelLarge)
        if (companion == null) {
            Text(
                if (hasPets) {
                    "동행 중인 펫이 없어요. 아래에서 펫을 눌러 동행시키면 능력치와 전투력이 올라가요."
                } else {
                    "러닝 중 거점(📍)에서 얻은 알을 달려서 부화시키면 펫이 생겨요. 동행시킨 펫은 능력치와 전투력을 올려 줘요."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onSelect(companion) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PetIcon(companion, 64.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(companion.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = companion.rarity.color)
                    Text(
                        "Lv.${companion.level} · 주 능력치 ${companion.species.mainLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        companion.stats.nonZero().joinToString(" · ") { (label, v) -> "$label +$v" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun EggCard(eggs: List<Egg>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("알 ${eggs.size}개", style = MaterialTheme.typography.labelLarge)
            val minKm = (EggRules.hatchMeters(Rarity.COMMON) / 1000).roundToInt()
            val maxKm = (EggRules.hatchMeters(Rarity.LEGENDARY) / 1000).roundToInt()
            Text("부화 거리 $minKm~$maxKm km", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (eggs.isEmpty()) {
            Text(
                "알이 없어요. 러닝 중 거점(📍)을 지나면 골드와 함께 일정 확률로 알을 얻어요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val shown = if (expanded) eggs else eggs.take(EGGS_FOLDED)
            shown.forEach { EggRow(it) }
            if (eggs.size > EGGS_FOLDED) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text(if (expanded) "접기" else "알 ${eggs.size}개 모두 보기")
                }
            }
            Text(
                "가진 알 모두에 달린 거리가 함께 쌓이고, 러닝을 마칠 때 다 자란 알이 부화해요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val EGGS_FOLDED = 4

@Composable
private fun EggRow(egg: Egg) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        EggIcon(egg.rarity, 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${egg.rarity.label} 알", color = egg.rarity.color, fontWeight = FontWeight.Bold)
                Text("부화까지 ${Formatters.km(egg.remainingMeters)} km", style = MaterialTheme.typography.labelMedium)
            }
            LinearProgressIndicator(
                progress = { egg.progress.toFloat() },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = egg.rarity.color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
            )
            Text(
                "${Formatters.km(egg.progressMeters)} / ${Formatters.km(egg.hatchMeters)} km",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PetSheet(
    pet: Pet,
    /** 지금 동행 중인 다른 펫 (능력치 비교용) */
    companion: Pet?,
    gold: Long,
    powerDelta: Int,
    onDismiss: () -> Unit,
    onToggleCompanion: () -> Unit,
    onEnhance: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PetIcon(pet, 72.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(pet.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = pet.rarity.color)
                    Text(
                        "${pet.rarity.label} 등급 · Lv.${pet.level} · 주 능력치 ${pet.species.mainLabel}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(pet.species.description, style = MaterialTheme.typography.bodyMedium)
            if (!pet.companion) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("동행하면 전투력 ", style = MaterialTheme.typography.bodyLarge)
                    PowerDelta(powerDelta, MaterialTheme.typography.bodyLarge)
                }
            }
            HorizontalDivider()
            Text("능력치" + if (companion != null) "  (동행 중인 ${companion.displayName} 대비)" else "", style = MaterialTheme.typography.labelLarge)
            StatCompare(pet.stats, companion?.stats)
            HorizontalDivider()
            Button(onClick = onToggleCompanion, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (pet.companion) "동행 해제" else "동행시키기")
            }
            OutlinedButton(onClick = onEnhance, enabled = !pet.isMaxEnhanced, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (pet.isMaxEnhanced) "최대 강화" else "강화 +${pet.enhanceLevel + 1}")
                    if (!pet.isMaxEnhanced) {
                        Text(
                            "${pet.enhanceCost}G · 성공 ${(pet.enhanceSuccessRate * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (gold >= pet.enhanceCost) MaterialTheme.colorScheme.onSurfaceVariant else Danger,
                        )
                    }
                }
            }
            Text(
                buildString {
                    if (!pet.companion && companion != null) append("동행시키면 지금 동행 중인 ${companion.species.label}와(과) 바뀌어요. ")
                    append("강화 단계마다 기본 능력치의 10%씩 올라요. 실패해도 단계는 내려가지 않고 골드만 사라지며, 합성 재료로 쓰면 강화 단계는 이어지지 않아요.")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
