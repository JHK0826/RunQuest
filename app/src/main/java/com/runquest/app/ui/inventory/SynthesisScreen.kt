package com.runquest.app.ui.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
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
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import com.runquest.app.domain.ItemCatalog
import com.runquest.app.domain.ItemTiers
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.Synthesis
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.ItemIcon
import com.runquest.app.ui.components.RarityIcon
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.color
import com.runquest.app.ui.theme.Danger

/** 장비 합성: 재료 9칸(직접 넣기·자동 넣기), 결과 부위·종류 고르기 */
@Composable
fun SynthesisScreen(
    onBack: () -> Unit,
    viewModel: SynthesisViewModel = viewModel(factory = AppViewModelFactory.instance),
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
                    Text("장비 합성", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                MaterialSlots(state, onRemove = viewModel::toggle, onAutoFill = viewModel::autoFill, onClear = viewModel::clear)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                ResultPicker(state, onSlot = viewModel::chooseSlot, onTemplate = viewModel::chooseTemplate)
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = { if (state.usesEnhanced) confirmEnhanced = true else viewModel.synthesize() },
                        enabled = state.problem == null && !state.busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("합성하기 (${state.selected.size}/${Synthesis.REQUIRED})") }
                    state.problem?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Text("재료 고르기", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "눌러서 넣고 빼요. 같은 등급·같은 착용 레벨끼리만 넣을 수 있고, 장착 중·잠긴 장비와 전설은 보이지 않아요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.candidates.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        "재료로 쓸 수 있는 장비가 없어요.",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.candidates, key = { it.id }) { item ->
                val picked = state.selected.any { it.id == item.id }
                val usable = picked || state.fits(item)
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp)).alpha(if (usable) 1f else 0.35f).clickable { viewModel.toggle(item) }
                        .semantics { contentDescription = item.displayName + if (picked) " (넣음)" else "" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        ItemIcon(item, 64.dp)
                        if (picked) PickedMark(Modifier.align(Alignment.TopStart))
                    }
                    Text(item.name, style = MaterialTheme.typography.labelSmall, color = item.rarity.color, maxLines = 1)
                    Text("Lv.${ItemTiers.requiredLevel(item.level)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (confirmEnhanced) {
        AlertDialog(
            onDismissRequest = { confirmEnhanced = false },
            title = { Text("강화한 장비가 들어 있어요") },
            text = { Text("강화 단계는 결과 장비로 옮겨지지 않습니다. 그래도 합성할까요?") },
            confirmButton = { TextButton(onClick = { confirmEnhanced = false; viewModel.synthesize() }) { Text("합성", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirmEnhanced = false }) { Text("취소") } },
        )
    }

    crafted?.let { item ->
        AlertDialog(
            onDismissRequest = viewModel::dismissCrafted,
            title = { Text("✨ 합성 성공!") },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ItemIcon(item, 72.dp)
                    Text(item.displayName, color = item.rarity.color, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(item.stats.nonZero().joinToString(" · ") { (label, v) -> "$label +$v" }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = viewModel::dismissCrafted) { Text("계속 합성") } },
            dismissButton = { TextButton(onClick = { viewModel.dismissCrafted(); onBack() }) { Text("인벤토리로") } },
        )
    }
}

/** 재료로 넣은 칸의 체크 표시 */
@Composable
internal fun PickedMark(modifier: Modifier) {
    Icon(
        Icons.Default.Check,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimary,
        modifier = modifier.padding(2.dp).background(MaterialTheme.colorScheme.primary, CircleShape).padding(2.dp).size(14.dp),
    )
}

@Composable
private fun MaterialSlots(state: SynthesisUiState, onRemove: (Item) -> Unit, onAutoFill: () -> Unit, onClear: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("재료 ${state.selected.size} / ${Synthesis.REQUIRED}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            state.first?.let { f ->
                Text("${f.rarity.label} · 착용 Lv.${state.tierLevel}", color = f.rarity.color, fontWeight = FontWeight.Bold)
            }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until 3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (0 until 3).forEach { col ->
                        val item = state.selected.getOrNull(row * 3 + col)
                        if (item != null) {
                            ItemIcon(item, 60.dp, Modifier.clickable { onRemove(item) })
                        } else {
                            EmptyMaterialSlot()
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAutoFill, enabled = state.candidates.isNotEmpty() && state.selected.size < Synthesis.REQUIRED, modifier = Modifier.weight(1f)) {
                Text("자동 넣기")
            }
            OutlinedButton(onClick = onClear, enabled = state.selected.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("비우기") }
        }
        Text(
            "자동 넣기는 넣은 재료와 같은 묶음에서 남은 칸을 채워요. 비어 있으면 ${Synthesis.REQUIRED}개를 모은 가장 낮은 등급부터 고르고, 강화 안 한 것·오래된 것을 먼저 넣어요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 비어 있는 재료 칸 */
@Composable
internal fun EmptyMaterialSlot() {
    val c = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Box(
        Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)).border(2.dp, c, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) { Text("+", color = c, style = MaterialTheme.typography.titleLarge) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultPicker(state: SynthesisUiState, onSlot: (EquipmentSlot?) -> Unit, onTemplate: (String?) -> Unit) {
    SectionCard {
        Text("만들 장비", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val template = state.templateId?.let(ItemCatalog::get)
        val rarity = state.result
        val level = state.first?.let { state.selected.maxOf { s -> s.level } } ?: 1
        Row(verticalAlignment = Alignment.CenterVertically) {
            RarityIcon(template, rarity ?: Rarity.COMMON, level, 56.dp)
            Spacer(Modifier.width(12.dp))
            Column {
                val kind = template?.let { ItemTiers.itemName(it, level) } ?: (state.slot?.let { "${it.label} 중 무작위" } ?: "아무 장비나 무작위")
                if (rarity != null) {
                    Text("${rarity.label} $kind", color = rarity.color, fontWeight = FontWeight.Bold)
                    Text("착용 Lv.${state.tierLevel} · 능력치는 새로 뽑아요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(kind, fontWeight = FontWeight.Bold)
                    Text("재료를 넣으면 등급이 정해져요", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text("부위", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = state.slot == null, onClick = { onSlot(null) }, label = { Text("아무거나") })
            EquipmentSlot.entries.forEach { slot ->
                FilterChip(selected = state.slot == slot, onClick = { onSlot(slot) }, label = { Text(slot.label) })
            }
        }
        state.slot?.let { slot ->
            Text("종류", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = state.templateId == null, onClick = { onTemplate(null) }, label = { Text("아무거나") })
                ItemCatalog.all.filter { it.slot == slot }.forEach { t ->
                    FilterChip(selected = state.templateId == t.id, onClick = { onTemplate(t.id) }, label = { Text(t.name) })
                }
            }
        }
        if (state.slot == EquipmentSlot.WEAPON) {
            Text("무기에는 수식어가 붙지 않아요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text("방어구·장신구가 나오면 수식어가 새로 붙어요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
