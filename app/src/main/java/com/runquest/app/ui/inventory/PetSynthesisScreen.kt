package com.runquest.app.ui.inventory

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.Pet
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.PetSynthesis
import com.runquest.app.domain.Rarity
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.PetIcon
import com.runquest.app.ui.components.PixelImage
import com.runquest.app.ui.components.PixelSprites
import com.runquest.app.ui.components.RarityBox
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.color
import com.runquest.app.ui.theme.Danger

/** 펫 합성: 같은 등급 3마리 → 다음 등급 1마리. 재료 직접 넣기·자동 넣기, 결과 종 고르기 */
@Composable
fun PetSynthesisScreen(
    onBack: () -> Unit,
    viewModel: PetSynthesisViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val crafted by viewModel.crafted.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmEnhanced by remember { mutableStateOf(false) }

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
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로") }
                    Text("펫 합성", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                PetMaterialSlots(state, onRemove = viewModel::toggle, onAutoFill = viewModel::autoFill, onClear = viewModel::clear)
            }
            item(span = { GridItemSpan(maxLineSpan) }) { PetResultPicker(state, onSpecies = viewModel::chooseSpecies) }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = { if (state.usesEnhanced) confirmEnhanced = true else viewModel.synthesize() },
                        enabled = state.problem == null && !state.busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("합성하기 (${state.selected.size}/${PetSynthesis.REQUIRED})") }
                    state.problem?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("재료 고르기", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "눌러서 넣고 빼요. 같은 등급끼리만 넣을 수 있고, 동행 중인 펫과 전설 펫은 보이지 않아요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.candidates.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "재료로 쓸 수 있는 펫이 없어요.",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.candidates, key = { it.id }) { pet ->
                val picked = state.selected.any { it.id == pet.id }
                val usable = picked || state.fits(pet)
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp)).alpha(if (usable) 1f else 0.35f).clickable { viewModel.toggle(pet) }
                        .semantics { contentDescription = pet.displayName + if (picked) " (넣음)" else "" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        PetIcon(pet, 64.dp)
                        if (picked) PickedMark(Modifier.align(Alignment.TopStart))
                    }
                    Text(pet.species.label, style = MaterialTheme.typography.labelSmall, color = pet.rarity.color, maxLines = 1)
                    Text("Lv.${pet.level}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (confirmEnhanced) {
        AlertDialog(
            onDismissRequest = { confirmEnhanced = false },
            title = { Text("강화한 펫이 들어 있어요") },
            text = { Text("강화 단계는 결과 펫으로 옮겨지지 않습니다. 그래도 합성할까요?") },
            confirmButton = { TextButton(onClick = { confirmEnhanced = false; viewModel.synthesize() }) { Text("합성", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirmEnhanced = false }) { Text("취소") } },
        )
    }

    crafted?.let { pet ->
        AlertDialog(
            onDismissRequest = viewModel::dismissCrafted,
            title = { Text("✨ 합성 성공!") },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PetIcon(pet, 72.dp)
                    Text(pet.displayName, color = pet.rarity.color, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text("Lv.${pet.level} · 주 능력치 ${pet.species.mainLabel}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(pet.stats.nonZero().joinToString(" · ") { (label, v) -> "$label +$v" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = viewModel::dismissCrafted) { Text("계속 합성") } },
            dismissButton = { TextButton(onClick = { viewModel.dismissCrafted(); onBack() }) { Text("펫 목록으로") } },
        )
    }
}

@Composable
private fun PetMaterialSlots(state: PetSynthesisUiState, onRemove: (Pet) -> Unit, onAutoFill: () -> Unit, onClear: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("재료 ${state.selected.size} / ${PetSynthesis.REQUIRED}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            state.first?.let { f -> Text("${f.rarity.label} 등급", color = f.rarity.color, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            (0 until PetSynthesis.REQUIRED).forEach { i ->
                val pet = state.selected.getOrNull(i)
                if (pet != null) {
                    PetIcon(pet, 60.dp, Modifier.clickable { onRemove(pet) })
                } else {
                    EmptyMaterialSlot()
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAutoFill, enabled = state.candidates.isNotEmpty() && state.selected.size < PetSynthesis.REQUIRED, modifier = Modifier.weight(1f)) {
                Text("자동 넣기")
            }
            OutlinedButton(onClick = onClear, enabled = state.selected.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("비우기") }
        }
        Text(
            "자동 넣기는 넣은 재료와 같은 등급으로 남은 칸을 채워요. 비어 있으면 ${PetSynthesis.REQUIRED}마리를 모은 가장 낮은 등급부터 고르고, 강화 안 한 것·오래된 것을 먼저 넣어요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PetResultPicker(state: PetSynthesisUiState, onSpecies: (PetSpecies?) -> Unit) {
    SectionCard {
        Text("만들 펫", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val rarity = state.result
        Row(verticalAlignment = Alignment.CenterVertically) {
            RarityBox(rarity ?: Rarity.COMMON, 56.dp) {
                val species = state.species
                if (species != null) {
                    PixelImage(PixelSprites.pet(species), contentDescription = null, size = 42.dp)
                } else {
                    Text("?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = (rarity ?: Rarity.COMMON).color)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                val kind = state.species?.label ?: "6종 중 무작위"
                if (rarity != null) {
                    Text("${rarity.label} $kind", color = rarity.color, fontWeight = FontWeight.Bold)
                    Text(
                        "Lv.${state.level} (재료 중 가장 높은 레벨) · 강화는 0부터",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(kind, fontWeight = FontWeight.Bold)
                    Text("재료를 넣으면 등급이 정해져요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (state.speciesChoices.isNotEmpty()) {
            Text("종류", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = state.species == null, onClick = { onSpecies(null) }, label = { Text("무작위") })
                state.speciesChoices.forEach { species ->
                    FilterChip(
                        selected = state.species == species,
                        onClick = { onSpecies(species) },
                        label = { Text("${species.label} · ${species.mainLabel}") },
                    )
                }
            }
        }
        Text(
            "결과 종류는 재료로 넣은 펫의 종류 중에서 고르거나, 6종 중 무작위로 정해요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
