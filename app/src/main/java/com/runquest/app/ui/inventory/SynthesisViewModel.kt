package com.runquest.app.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.Item
import com.runquest.app.domain.ItemTiers
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.Synthesis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SynthesisUiState(
    val loaded: Boolean = false,
    /** 재료가 될 수 있는 아이템 (장착·잠금·전설 제외), 높은 등급 → 강화 안 한 것 → 오래된 것 순 */
    val candidates: List<Item> = emptyList(),
    /** 넣은 재료 (최대 9개) */
    val selected: List<Item> = emptyList(),
    /** 결과 부위 (null = 아무 부위) */
    val slot: EquipmentSlot? = null,
    /** 결과 종류 (null = 고른 부위 안에서 무작위) */
    val templateId: String? = null,
    val groups: List<Synthesis.Group> = emptyList(),
    val busy: Boolean = false,
) {
    val first: Item? get() = selected.firstOrNull()
    val result: Rarity? get() = first?.let { Synthesis.next(it.rarity) }
    val tierLevel: Int? get() = first?.let { ItemTiers.requiredLevel(it.level) }
    val problem: String? get() = Synthesis.problem(selected)
    val usesEnhanced: Boolean get() = selected.any { it.enhanceLevel > 0 }

    /** 지금 넣은 재료와 같은 묶음인지 (비어 있으면 모두 가능) */
    fun fits(item: Item): Boolean = first?.let { it.rarity == item.rarity && ItemTiers.index(it.level) == ItemTiers.index(item.level) } ?: true
}

class SynthesisViewModel(private val itemRepository: ItemRepository) : ViewModel() {
    private val selectedIds = MutableStateFlow<List<Long>>(emptyList())
    private val target = MutableStateFlow<Pair<EquipmentSlot?, String?>>(null to null)
    private val busy = MutableStateFlow(false)

    private val _crafted = MutableStateFlow<Item?>(null)
    /** 방금 만든 아이템 (결과 창) */
    val crafted: StateFlow<Item?> = _crafted.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<SynthesisUiState> = combine(itemRepository.observeItems(), selectedIds, target, busy) { items, ids, (slot, tpl), b ->
        val candidates = items.filter(Synthesis::isMaterial)
            .sortedWith(compareByDescending<Item> { it.rarity.ordinal }.thenByDescending { ItemTiers.index(it.level) }.then(Synthesis.materialOrder))
        val byId = candidates.associateBy { it.id }
        SynthesisUiState(
            loaded = true,
            candidates = candidates,
            selected = ids.mapNotNull(byId::get), // 팔렸거나 잠긴 재료는 빠진다
            slot = slot,
            templateId = tpl,
            groups = Synthesis.groups(items),
            busy = b,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SynthesisUiState())

    /** 재료를 넣거나 뺀다. 다른 등급·구간이면 넣지 않는다. */
    fun toggle(item: Item) {
        val s = uiState.value
        selectedIds.value = when {
            s.selected.any { it.id == item.id } -> s.selected.map { it.id } - item.id
            s.selected.size >= Synthesis.REQUIRED -> { _message.value = "재료는 ${Synthesis.REQUIRED}개까지 넣을 수 있어요."; return }
            !s.fits(item) -> { _message.value = "같은 등급·같은 착용 레벨 장비만 함께 넣을 수 있어요."; return }
            else -> s.selected.map { it.id } + item.id
        }
    }

    fun autoFill() {
        val s = uiState.value
        val filled = Synthesis.autoFill(s.candidates, s.selected)
        if (filled.isEmpty()) _message.value = "재료로 쓸 수 있는 장비가 없어요."
        else if (filled.size < Synthesis.REQUIRED) _message.value = "같은 등급·같은 착용 레벨 장비가 ${filled.size}개뿐이에요."
        selectedIds.value = filled.map { it.id }
    }

    fun clear() { selectedIds.value = emptyList() }

    /** 결과 부위를 고른다. 부위를 바꾸면 종류 선택은 풀린다. */
    fun chooseSlot(slot: EquipmentSlot?) { target.value = slot to null }

    fun chooseTemplate(templateId: String?) { target.value = target.value.first to templateId }

    fun dismissMessage() { _message.value = null }
    fun dismissCrafted() { _crafted.value = null }

    fun synthesize() {
        val s = uiState.value
        if (s.problem != null || busy.value) return
        busy.value = true
        viewModelScope.launch {
            val item = itemRepository.synthesize(s.selected.map { it.id }, s.slot, s.templateId)
            busy.value = false
            if (item == null) {
                _message.value = "합성하지 못했어요. 재료를 다시 확인해 주세요."
            } else {
                selectedIds.value = emptyList()
                _crafted.value = item
            }
        }
    }
}
