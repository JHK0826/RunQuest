package com.runquest.app.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.domain.EnhanceResult
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InventoryUiState(
    val loaded: Boolean = false,
    /** 전체 보유 아이템 */
    val items: List<Item> = emptyList(),
    /** 필터·정렬을 적용한 목록 (등급 높은 순 → 최신순) */
    val visible: List<Item> = emptyList(),
    val filter: EquipmentSlot? = null,
    val gold: Long = 0,
    val selected: Item? = null,
) {
    val equipped: Map<EquipmentSlot, Item> get() = Equipment.bySlot(items)
}

class InventoryViewModel(
    private val itemRepository: ItemRepository,
    characterRepository: CharacterRepository,
) : ViewModel() {

    private val filter = MutableStateFlow<EquipmentSlot?>(null)
    private val selectedId = MutableStateFlow<Long?>(null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<InventoryUiState> = combine(
        itemRepository.observeItems(),
        characterRepository.observeCharacter(),
        filter,
        selectedId,
    ) { items, character, f, sel ->
        val sorted = items.sortedWith(compareByDescending<Item> { it.rarity.ordinal }.thenByDescending { it.acquiredAt }.thenByDescending { it.id })
        InventoryUiState(
            loaded = true,
            items = items,
            visible = if (f == null) sorted else sorted.filter { it.slot == f },
            filter = f,
            gold = character.gold,
            selected = sel?.let { id -> items.firstOrNull { it.id == id } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InventoryUiState())

    fun setFilter(slot: EquipmentSlot?) { filter.value = slot }
    fun select(item: Item?) { selectedId.value = item?.id }
    fun dismissMessage() { _message.value = null }

    fun toggleEquip(item: Item) {
        viewModelScope.launch {
            if (item.equipped) itemRepository.unequip(item.id) else itemRepository.equip(item.id)
        }
    }

    fun sell(item: Item) {
        viewModelScope.launch {
            val gold = itemRepository.sell(item.id)
            if (gold > 0) {
                selectedId.value = null
                _message.value = "${item.displayName} 을(를) ${gold} 골드에 판매했습니다."
            }
        }
    }

    fun enhance(item: Item) {
        viewModelScope.launch {
            _message.value = when (itemRepository.enhance(item.id)) {
                EnhanceResult.SUCCESS -> "✨ 강화 성공! +${item.enhanceLevel + 1}"
                EnhanceResult.FAILURE -> "💥 강화 실패… 골드만 소모되었습니다."
                EnhanceResult.MAX_LEVEL -> "이미 최대 강화(+10)입니다."
                EnhanceResult.NOT_ENOUGH_GOLD -> "골드가 부족합니다. (필요: ${item.enhanceCost} 골드)"
            }
        }
    }
}
