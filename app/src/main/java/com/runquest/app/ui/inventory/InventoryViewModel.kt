package com.runquest.app.ui.inventory

import com.runquest.app.domain.CharacterStats
import kotlinx.coroutines.flow.flowOf
import com.runquest.app.data.repository.PetRepository
import com.runquest.app.domain.ItemOptions
import com.runquest.app.domain.OptionResult
import com.runquest.app.domain.OptionAction
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.domain.EnhanceResult
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.InventoryCalculator
import com.runquest.app.domain.InventorySort
import com.runquest.app.domain.Item
import com.runquest.app.domain.Rarity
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
    /** 필터·정렬을 적용한 목록 */
    val visible: List<Item> = emptyList(),
    val filter: EquipmentSlot? = null,
    val sort: InventorySort = InventorySort.RARITY,
    val gold: Long = 0,
    /** 옵션 부여석 */
    val stones: Int = 0,
    val selected: Item? = null,
    /** 아이템별로, 같은 부위에 장착하면 바뀌는 전투력 */
    val powerDeltas: Map<Long, Int> = emptyMap(),
    val currentPower: Int = 0,
) {
    val equipped: Map<EquipmentSlot, Item> get() = Equipment.bySlot(items)

    /** 일괄 판매 대상 (장착·잠금 제외) */
    fun bulkTargets(rarities: Set<Rarity>): List<Item> = InventoryCalculator.bulkSellTargets(items, rarities)
}

class InventoryViewModel(
    private val itemRepository: ItemRepository,
    characterRepository: CharacterRepository,
    petRepository: PetRepository? = null,
) : ViewModel() {

    private val filter = MutableStateFlow<EquipmentSlot?>(null)
    private val sort = MutableStateFlow(InventorySort.RARITY)
    private val selectedId = MutableStateFlow<Long?>(null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<InventoryUiState> = combine(
        combine(itemRepository.observeItems(), petRepository?.observeCompanion() ?: flowOf(null), ::Pair),
        characterRepository.observeActiveHero(),
        combine(filter, sort, ::Pair),
        selectedId,
    ) { (items, companion), hero, (f, order), sel ->
        // 동행 펫 능력치도 더해 캐릭터 화면과 같은 전투력으로 비교한다
        val calc = hero?.let { InventoryCalculator(it.cls, it.level, items, companion?.stats ?: CharacterStats.ZERO) }
        val sorted = calc?.sorted(order) ?: items.sortedByDescending { it.rarity.ordinal }
        InventoryUiState(
            loaded = true,
            items = items,
            visible = if (f == null) sorted else sorted.filter { it.slot == f },
            filter = f,
            sort = order,
            gold = hero?.gold ?: 0,
            stones = hero?.stones ?: 0,
            selected = sel?.let { id -> items.firstOrNull { it.id == id } },
            powerDeltas = calc?.let { c -> items.associate { it.id to c.powerDelta(it) } } ?: emptyMap(),
            currentPower = calc?.currentPower ?: 0,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InventoryUiState())

    fun setFilter(slot: EquipmentSlot?) { filter.value = slot }
    fun setSort(order: InventorySort) { sort.value = order }
    fun select(item: Item?) { selectedId.value = item?.id }
    fun dismissMessage() { _message.value = null }

    fun toggleEquip(item: Item) {
        viewModelScope.launch {
            if (item.equipped) itemRepository.unequip(item.id) else itemRepository.equip(item.id)
        }
    }

    fun toggleLock(item: Item) {
        viewModelScope.launch {
            itemRepository.setLocked(item.id, !item.locked)
            _message.value = if (item.locked) "잠금을 풀었습니다." else "🔒 잠갔습니다. 잠긴 아이템은 판매되지 않습니다."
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

    fun sellAll(rarities: Set<Rarity>) {
        viewModelScope.launch {
            val sale = itemRepository.sellAll(rarities)
            _message.value = if (sale.count == 0) "판매할 아이템이 없습니다." else "아이템 ${sale.count}개를 ${"%,d".format(sale.gold)} 골드에 판매했습니다."
        }
    }

    /** 옵션 부여석으로 추가 옵션을 붙이거나 바꾼다 */
    fun applyOption(item: Item, action: OptionAction) {
        viewModelScope.launch {
            val (result, option) = itemRepository.applyOption(item.id, action)
            _message.value = when (result) {
                OptionResult.SUCCESS -> when (action) {
                    OptionAction.ADD -> "🔮 추가 옵션 「${option!!.label}」 이(가) 붙었습니다!"
                    else -> "🔮 ${item.option?.label} → ${option!!.label}"
                }
                OptionResult.NOT_ENOUGH_STONES -> "옵션 부여석이 부족합니다. 일일 던전을 클리어하면 얻을 수 있어요."
                OptionResult.NOT_ENOUGH_GOLD -> "골드가 부족합니다. (필요: ${ItemOptions.goldCost(item)} 골드)"
                OptionResult.NOT_ALLOWED -> "지금은 할 수 없는 동작입니다."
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
