package com.runquest.app.ui.inventory

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.runquest.app.domain.ItemOptions
import com.runquest.app.domain.OptionAction
import com.runquest.app.domain.StatType
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.InventorySort
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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

/** 인벤토리 위쪽 전환 */
enum class InventoryPane(val label: String) { EQUIPMENT("장비"), PETS("펫") }

/**
 * 인벤토리: 위쪽 [장비 | 펫] 전환.
 * @param pane 보여 줄 칸. null 이면 화면이 직접 기억한다 (캐릭터 탭에서 펫 칸으로 바로 오도록 밖에서 넘길 수 있다)
 */
@Composable
fun InventoryScreen(
    onOpenSynthesis: () -> Unit = {},
    onOpenPetSynthesis: () -> Unit = {},
    pane: InventoryPane? = null,
    onPaneChange: (InventoryPane) -> Unit = {},
    viewModel: InventoryViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    var ownPane by rememberSaveable { mutableStateOf(InventoryPane.EQUIPMENT) }
    val current = pane ?: ownPane
    Column(Modifier.fillMaxSize()) {
        PaneSwitch(current, onSelect = { ownPane = it; onPaneChange(it) })
        Box(Modifier.weight(1f)) {
            when (current) {
                InventoryPane.EQUIPMENT -> EquipmentPane(onOpenSynthesis, viewModel)
                InventoryPane.PETS -> PetPane(onOpenSynthesis = onOpenPetSynthesis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaneSwitch(selected: InventoryPane, onSelect: (InventoryPane) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp)) {
        InventoryPane.entries.forEachIndexed { i, p ->
            SegmentedButton(
                selected = selected == p,
                onClick = { onSelect(p) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = InventoryPane.entries.size),
            ) { Text(p.label) }
        }
    }
}

@Composable
private fun EquipmentPane(onOpenSynthesis: () -> Unit, viewModel: InventoryViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var bulkSell by remember { mutableStateOf(false) }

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
            item(span = { GridItemSpan(maxLineSpan) }) { Header(state, onBulkSell = { bulkSell = true }, onSynthesis = onOpenSynthesis) }
            item(span = { GridItemSpan(maxLineSpan) }) { EquippedRow(state, onSelect = viewModel::select) }
            item(span = { GridItemSpan(maxLineSpan) }) { SlotFilter(state.filter, viewModel::setFilter) }
            item(span = { GridItemSpan(maxLineSpan) }) { SortRow(state.sort, viewModel::setSort) }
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
                        item.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = item.rarity.color,
                        maxLines = 1,
                    )
                    if (state.sort == InventorySort.POWER && !item.equipped) {
                        PowerDelta(state.powerDeltas[item.id] ?: 0, MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    state.selected?.let { item ->
        ItemSheet(
            item = item,
            equippedInSlot = item.slot?.let { state.equipped[it] }?.takeIf { it.id != item.id },
            gold = state.gold,
            stones = state.stones,
            powerDelta = state.powerDeltas[item.id] ?: 0,
            onDismiss = { viewModel.select(null) },
            onToggleEquip = { viewModel.toggleEquip(item) },
            onToggleLock = { viewModel.toggleLock(item) },
            onOption = { viewModel.applyOption(item, it) },
            onEnhance = { viewModel.enhance(item) },
            onSell = { viewModel.sell(item) },
        )
    }

    if (bulkSell) {
        BulkSellDialog(
            targetsFor = state::bulkTargets,
            onDismiss = { bulkSell = false },
            onSell = { bulkSell = false; viewModel.sellAll(it) },
        )
    }
}

@Composable
private fun Header(state: InventoryUiState, onBulkSell: () -> Unit, onSynthesis: () -> Unit) {
    SectionCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GoldIcon(28.dp)
                Text(" ${"%,d".format(state.gold)}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Gold)
            }
            Text("보유 아이템 ${state.items.size}개", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("⚔️ 전투력 ${"%,d".format(state.currentPower)}", fontWeight = FontWeight.Bold)
            Text("🔮 부여석 ${state.stones}개", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onSynthesis, modifier = Modifier.weight(1f)) { Text("합성") }
            OutlinedButton(onClick = onBulkSell, enabled = state.items.isNotEmpty(), modifier = Modifier.weight(1f)) { Text("일괄 판매") }
        }
    }
}

@Composable
private fun SortRow(selected: InventorySort, onSelect: (InventorySort) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("정렬", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        InventorySort.entries.forEach { order ->
            FilterChip(selected = selected == order, onClick = { onSelect(order) }, label = { Text(order.label) })
        }
    }
}

/** 전투력 변화 (▲ 초록 / ▼ 빨강 / 변화 없음) */
@Composable
internal fun PowerDelta(delta: Int, style: TextStyle, prefix: String = "") {
    val (text, color) = when {
        delta > 0 -> "$prefix▲${"%,d".format(delta)}" to XpGreen
        delta < 0 -> "$prefix▼${"%,d".format(-delta)}" to Danger
        else -> "$prefix=" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, style = style, color = color, fontWeight = FontWeight.Bold)
}

@Composable
private fun BulkSellDialog(
    targetsFor: (Set<Rarity>) -> List<Item>,
    onDismiss: () -> Unit,
    onSell: (Set<Rarity>) -> Unit,
) {
    var chosen by remember { mutableStateOf(setOf(Rarity.COMMON)) }
    val targets = targetsFor(chosen)
    val gold = targets.sumOf { it.sellPrice }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("일괄 판매") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("판매할 등급을 고르세요. 장착 중이거나 잠긴 아이템은 팔지 않아요.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Rarity.entries.forEach { r ->
                    val count = targetsFor(setOf(r)).size
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { chosen = if (r in chosen) chosen - r else chosen + r },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = r in chosen, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                        Text(r.label, color = r.color, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("${count}개", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${targets.size}개 판매 시 ", fontWeight = FontWeight.Bold)
                    GoldIcon(16.dp)
                    Text(" +${"%,d".format(gold)}", color = Gold, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSell(chosen) }, enabled = targets.isNotEmpty()) { Text("${targets.size}개 판매", color = if (targets.isNotEmpty()) Danger else Color.Unspecified) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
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
    stones: Int,
    powerDelta: Int,
    onDismiss: () -> Unit,
    onToggleEquip: () -> Unit,
    onToggleLock: () -> Unit,
    onOption: (OptionAction) -> Unit,
    onEnhance: () -> Unit,
    onSell: () -> Unit,
) {
    var confirmSell by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        // 수식어·추가 옵션까지 들어가면 작은 화면에서 넘치므로 스크롤
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ItemIcon(item, 72.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = item.rarity.color)
                    Text(
                        "${item.slot?.label ?: "-"} · 착용 Lv.${item.requiredLevel} · ${item.rarity.label} 등급",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onToggleLock) {
                    Icon(
                        if (item.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = if (item.locked) "잠금 풀기" else "잠그기",
                        tint = if (item.locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!item.equipped) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("장착하면 전투력 ", style = MaterialTheme.typography.bodyLarge)
                    PowerDelta(powerDelta, MaterialTheme.typography.bodyLarge)
                }
            }
            HorizontalDivider()
            Text("능력치" + if (equippedInSlot != null) "  (장착 중인 ${equippedInSlot.fullName} 대비)" else "", style = MaterialTheme.typography.labelLarge)
            StatCompare(item.stats, equippedInSlot?.stats)
            item.affix?.let { affix ->
                val bonus = item.affixBonus.nonZero().joinToString(", ") { (label, v) -> "$label +$v" }
                Text("✨ 추가 효과 「${affix.label}」 $bonus (위 능력치에 포함)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }

            HorizontalDivider()
            OptionSection(item, gold, stones, onOption)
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
                    enabled = !item.equipped && !item.locked,
                    modifier = Modifier.weight(1f).height(56.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("판매")
                        Text("+${item.sellPrice}G", style = MaterialTheme.typography.labelSmall, color = Gold)
                    }
                }
            }
            Text(
                when {
                    item.equipped -> "장착 중인 아이템은 판매할 수 없습니다."
                    item.locked -> "잠긴 아이템은 판매할 수 없습니다. 🔒 을 눌러 잠금을 푸세요."
                    else -> "강화에 실패해도 단계가 내려가거나 아이템이 사라지지 않습니다."
                },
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

/** 추가 옵션: 옵션 부여석 1개 + 골드로 부여·옵션 변경·수치 변경 */
@Composable
private fun OptionSection(item: Item, gold: Long, stones: Int, onOption: (OptionAction) -> Unit) {
    val cost = ItemOptions.goldCost(item)
    val range = ItemOptions.range(item.rarity, item.level)
    val affordable = stones >= ItemOptions.STONE_COST && gold >= cost
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("🔮 추가 옵션", style = MaterialTheme.typography.labelLarge)
        Text("보유 부여석 ${stones}개", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val option = item.option
    Text(
        option?.let { "${it.label}  (수치 범위 ${range.first}~${range.last}, 위 능력치에 포함)" } ?: "없음 — 능력치 5종 중 하나가 ${range.first}~${range.last} 무작위로 붙어요",
        fontWeight = if (option != null) FontWeight.Bold else FontWeight.Normal,
        color = if (option != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val actions = if (option == null) listOf(OptionAction.ADD) else listOf(OptionAction.CHANGE_STAT, OptionAction.REROLL_VALUE)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        actions.forEach { action ->
            OutlinedButton(onClick = { onOption(action) }, enabled = affordable, modifier = Modifier.weight(1f).height(56.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(action.label)
                    Text(
                        "🔮${ItemOptions.STONE_COST} · ${cost}G",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (affordable) MaterialTheme.colorScheme.onSurfaceVariant else Danger,
                    )
                }
            }
        }
    }
    if (option != null) {
        Text(
            "옵션 변경은 수치를 그대로 두고 능력치만, 수치 변경은 능력치를 그대로 두고 수치만 다시 뽑아요.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else if (stones < ItemOptions.STONE_COST) {
        Text("옵션 부여석은 일일 던전을 클리어하면 얻어요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 능력치 목록. [compareTo] 가 있으면 그 값과의 차이(▲/▼)도 보여 준다 */
@Composable
internal fun StatCompare(stats: CharacterStats, compareTo: CharacterStats?) {
    val rows = StatType.entries.map { Triple(it.label, stats[it], compareTo?.get(it)) }
        .filter { it.second != 0 || (it.third ?: 0) != 0 }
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
