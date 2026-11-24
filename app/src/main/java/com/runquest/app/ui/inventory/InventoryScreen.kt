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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.components.EmptySlotIcon
import com.runquest.app.ui.components.GoldIcon
import com.runquest.app.ui.components.ItemIcon
import com.runquest.app.ui.components.SectionCard
import com.runquest.app.ui.components.color
import com.runquest.app.ui.theme.Danger
import com.runquest.app.ui.theme.Gold
import com.runquest.app.ui.theme.XpGreen
import kotlin.math.roundToInt

@Composable
fun InventoryScreen(viewModel: InventoryViewModel = viewModel(factory = AppViewModelFactory.instance)) {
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
            item(span = { GridItemSpan(maxLineSpan) }) { Header(state) }
            item(span = { GridItemSpan(maxLineSpan) }) { EquippedRow(state, onSelect = viewModel::select) }
            item(span = { GridItemSpan(maxLineSpan) }) { SlotFilter(state.filter, viewModel::setFilter) }
            if (state.visible.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (state.items.isEmpty()) "아직 아이템이 없어요.\n달리면 500m마다 상자가 열립니다! 🎁" else "이 부위의 아이템이 없어요.",
                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.visible, key = { it.id }) { item ->
                Column(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable { viewModel.select(item) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ItemIcon(item, 64.dp)
                    Text(
                        item.template?.name ?: "?",
                        style = MaterialTheme.typography.labelSmall,
                        color = item.rarity.color,
                        maxLines = 1,
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "아이콘: game-icons.net (Lorc, Delapouite) · CC BY 3.0",
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    state.selected?.let { item ->
        ItemSheet(
            item = item,
            equippedInSlot = item.slot?.let { state.equipped[it] }?.takeIf { it.id != item.id },
            gold = state.gold,
            onDismiss = { viewModel.select(null) },
            onToggleEquip = { viewModel.toggleEquip(item) },
            onEnhance = { viewModel.enhance(item) },
            onSell = { viewModel.sell(item) },
        )
    }
}

@Composable
private fun Header(state: InventoryUiState) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoldIcon(28.dp)
                Text(" ${"%,d".format(state.gold)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Gold)
            }
            Text("보유 아이템 ${state.items.size}개", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EquippedRow(state: InventoryUiState, onSelect: (Item) -> Unit) {
    SectionCard {
        Text("장착 중", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            EquipmentSlot.entries.forEach { slot ->
                val item = state.equipped[slot]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (item != null) {
                        ItemIcon(item, 44.dp, Modifier.clickable { onSelect(item) })
                    } else {
                        EmptySlotIcon(slot, 44.dp)
                    }
                    Text(slot.label, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun SlotFilter(selected: EquipmentSlot?, onSelect: (EquipmentSlot?) -> Unit) {
    val options = listOf<EquipmentSlot?>(null) + EquipmentSlot.entries
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { slot ->
            FilterChip(
                selected = selected == slot,
                onClick = { onSelect(slot) },
                label = { Text(slot?.label ?: "전체") },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ItemSheet(
    item: Item,
    equippedInSlot: Item?,
    gold: Long,
    onDismiss: () -> Unit,
    onToggleEquip: () -> Unit,
    onEnhance: () -> Unit,
    onSell: () -> Unit,
) {
    var confirmSell by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(item, 72.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(item.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = item.rarity.color)
                    Text(
                        "${item.slot?.label ?: "-"} · Lv.${item.level} · ${item.rarity.label} 등급",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider()
            Text("능력치" + if (equippedInSlot != null) "  (장착 중인 ${equippedInSlot.template?.name} 대비)" else "", style = MaterialTheme.typography.labelLarge)
            StatCompare(item.stats, equippedInSlot?.stats)

            HorizontalDivider()
            Button(onClick = onToggleEquip, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (item.equipped) "장착 해제" else "장착하기")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onEnhance,
                    enabled = !item.isMaxEnhanced,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (item.isMaxEnhanced) "최대 강화" else "강화 +${item.enhanceLevel + 1}")
                        if (!item.isMaxEnhanced) {
                            Text(
                                "${item.enhanceCost}G · 성공 ${(item.enhanceSuccessRate * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (gold >= item.enhanceCost) MaterialTheme.colorScheme.onSurfaceVariant else Danger,
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { confirmSell = true },
                    enabled = !item.equipped,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("판매")
                        Text("+${item.sellPrice}G", style = MaterialTheme.typography.labelSmall, color = Gold)
                    }
                }
            }
            Text(
                if (item.equipped) "장착 중인 아이템은 판매할 수 없습니다." else "강화에 실패해도 단계가 내려가거나 아이템이 사라지지 않습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (confirmSell) {
        AlertDialog(
            onDismissRequest = { confirmSell = false },
            title = { Text("아이템 판매") },
            text = { Text("${item.displayName} 을(를) ${item.sellPrice} 골드에 판매할까요?") },
            confirmButton = {
                TextButton(onClick = { confirmSell = false; onSell() }) { Text("판매", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmSell = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun StatCompare(stats: CharacterStats, compareTo: CharacterStats?) {
    val rows = listOf(
        Triple("💪 힘", stats.strength, compareTo?.strength),
        Triple("❤️ 지구력", stats.endurance, compareTo?.endurance),
        Triple("⚡ 민첩", stats.agility, compareTo?.agility),
        Triple("🔥 의지", stats.willpower, compareTo?.willpower),
    ).filter { it.second != 0 || (it.third ?: 0) != 0 }
    rows.forEach { (label, value, other) ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Row {
                Text("+$value", fontWeight = FontWeight.Bold)
                if (other != null) {
                    val diff = value - other
                    val (text, color) = when {
                        diff > 0 -> "  ▲$diff" to XpGreen
                        diff < 0 -> "  ▼${-diff}" to Danger
                        else -> "  =" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(text, color = color)
                }
            }
        }
    }
}
