package com.runquest.app.ui.inventory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.repository.ItemRepository
import com.runquest.app.data.repository.PetRepository
import com.runquest.app.domain.Egg
import com.runquest.app.domain.EnhanceResult
import com.runquest.app.domain.Loadout
import com.runquest.app.domain.Pet
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.PetSynthesis
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.Synthesis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 인벤토리 > 펫: 동행 펫, 알, 펫 목록 */
data class PetUiState(
    val loaded: Boolean = false,
    /** 동행 중 → 높은 등급 → 강화 → 레벨 → 최근 순 */
    val pets: List<Pet> = emptyList(),
    /** 부화가 가까운 순 */
    val eggs: List<Egg> = emptyList(),
    val gold: Long = 0,
    val selected: Pet? = null,
    /** 지금 전투력 (동행 펫 포함) */
    val currentPower: Int = 0,
    /** 펫별로, 동행시키면 바뀌는 전투력 (동행 중인 펫은 0) */
    val powerDeltas: Map<Long, Int> = emptyMap(),
) {
    val companion: Pet? get() = pets.firstOrNull { it.companion }

    /** 같은 등급 3마리가 모인 묶음이 있는지 */
    val canSynthesize: Boolean get() = PetSynthesis.groups(pets).any { it.canSynthesize }
}

class PetViewModel(
    private val petRepository: PetRepository,
    characterRepository: CharacterRepository,
    itemRepository: ItemRepository,
) : ViewModel() {
    private val selectedId = MutableStateFlow<Long?>(null)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<PetUiState> = combine(
        petRepository.observePets(),
        petRepository.observeEggs(),
        characterRepository.observeActiveHero(),
        itemRepository.observeItems(),
        selectedId,
    ) { pets, eggs, hero, items, sel ->
        val companion = pets.firstOrNull { it.companion }
        val power = hero?.let { Loadout.combatPower(it.cls, it.level, items, companion) } ?: 0
        PetUiState(
            loaded = true,
            pets = pets.sortedWith(ORDER),
            eggs = eggs.sortedWith(compareBy<Egg> { it.remainingMeters }.thenBy { it.acquiredAt }),
            gold = hero?.gold ?: 0,
            selected = sel?.let { id -> pets.firstOrNull { it.id == id } },
            currentPower = power,
            powerDeltas = if (hero == null) {
                emptyMap()
            } else {
                pets.associate { p -> p.id to if (p.companion) 0 else Loadout.combatPower(hero.cls, hero.level, items, p) - power }
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PetUiState())

    fun select(pet: Pet?) { selectedId.value = pet?.id }
    fun dismissMessage() { _message.value = null }

    /** 동행시키거나(지금 동행 중인 펫과 바뀐다) 동행을 푼다 */
    fun toggleCompanion(pet: Pet) {
        viewModelScope.launch {
            if (pet.companion) {
                petRepository.clearCompanion()
                _message.value = "${pet.species.label}의 동행을 해제했어요."
            } else {
                petRepository.setCompanion(pet.id)
                _message.value = "🐾 ${pet.displayName} 와(과) 함께 달려요!"
            }
        }
    }

    fun enhance(pet: Pet) {
        viewModelScope.launch {
            _message.value = when (petRepository.enhance(pet.id)) {
                EnhanceResult.SUCCESS -> "✨ 강화 성공! ${pet.species.label} +${pet.enhanceLevel + 1}"
                EnhanceResult.FAILURE -> "💥 강화 실패… 골드만 소모되었습니다."
                EnhanceResult.MAX_LEVEL -> "이미 최대 강화(+10)입니다."
                EnhanceResult.NOT_ENOUGH_GOLD -> "골드가 부족합니다. (필요: ${pet.enhanceCost} 골드)"
            }
        }
    }

    private companion object {
        val ORDER: Comparator<Pet> = compareByDescending<Pet> { it.companion }
            .thenByDescending { it.rarity.ordinal }
            .thenByDescending { it.enhanceLevel }
            .thenByDescending { it.level }
            .thenByDescending { it.acquiredAt }
            .thenByDescending { it.id }
    }
}

/** 펫 합성: 같은 등급 3마리 → 다음 등급 1마리 */
data class PetSynthesisUiState(
    val loaded: Boolean = false,
    /** 재료가 될 수 있는 펫 (동행 중·전설 제외), 낮은 등급 → 강화 안 한 것 → 오래된 것 순 */
    val candidates: List<Pet> = emptyList(),
    /** 넣은 재료 (최대 3마리) */
    val selected: List<Pet> = emptyList(),
    /** 결과 종 (null = 6종 중 무작위). 재료의 종 중에서만 고를 수 있다 */
    val species: PetSpecies? = null,
    val busy: Boolean = false,
) {
    val first: Pet? get() = selected.firstOrNull()
    val result: Rarity? get() = first?.let { Synthesis.next(it.rarity) }
    val problem: String? get() = PetSynthesis.problem(selected)
    val usesEnhanced: Boolean get() = selected.any { it.enhanceLevel > 0 }
    val speciesChoices: List<PetSpecies> get() = PetSynthesis.speciesChoices(selected)

    /** 결과 레벨 (재료 중 가장 높은 레벨) */
    val level: Int? get() = selected.maxOfOrNull { it.level }

    /** 지금 넣은 재료와 같은 등급인지 (비어 있으면 모두 가능) */
    fun fits(pet: Pet): Boolean = first?.let { it.rarity == pet.rarity } ?: true
}

class PetSynthesisViewModel(private val petRepository: PetRepository) : ViewModel() {
    private val selectedIds = MutableStateFlow<List<Long>>(emptyList())
    private val species = MutableStateFlow<PetSpecies?>(null)
    private val busy = MutableStateFlow(false)

    private val _crafted = MutableStateFlow<Pet?>(null)
    /** 방금 만든 펫 (결과 창) */
    val crafted: StateFlow<Pet?> = _crafted.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<PetSynthesisUiState> = combine(petRepository.observePets(), selectedIds, species, busy) { pets, ids, sp, b ->
        val candidates = pets.filter(PetSynthesis::isMaterial)
            .sortedWith(compareBy<Pet> { it.rarity.ordinal }.thenBy { it.enhanceLevel }.thenBy { it.acquiredAt }.thenBy { it.id })
        val byId = candidates.associateBy { it.id }
        val selected = ids.mapNotNull(byId::get) // 동행시켰거나 합성에 쓴 펫은 빠진다
        PetSynthesisUiState(
            loaded = true,
            candidates = candidates,
            selected = selected,
            species = sp?.takeIf { it in PetSynthesis.speciesChoices(selected) },
            busy = b,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PetSynthesisUiState())

    /** 재료를 넣거나 뺀다. 다른 등급이면 넣지 않는다. */
    fun toggle(pet: Pet) {
        val s = uiState.value
        selectedIds.value = when {
            s.selected.any { it.id == pet.id } -> s.selected.map { it.id } - pet.id
            s.selected.size >= PetSynthesis.REQUIRED -> { _message.value = "재료는 ${PetSynthesis.REQUIRED}마리까지 넣을 수 있어요."; return }
            !s.fits(pet) -> { _message.value = "같은 등급 펫끼리만 함께 넣을 수 있어요."; return }
            else -> s.selected.map { it.id } + pet.id
        }
    }

    /** 넣은 재료와 같은 등급으로 빈 칸을 채운다. 비어 있으면 3마리가 모인 가장 낮은 등급부터. */
    fun autoFill() {
        val s = uiState.value
        val rarity = s.first?.rarity
            ?: PetSynthesis.groups(s.candidates).firstOrNull { it.canSynthesize }?.rarity
            ?: s.candidates.firstOrNull()?.rarity
        if (rarity == null) {
            _message.value = "재료로 쓸 수 있는 펫이 없어요."
            return
        }
        val filled = PetSynthesis.autoFill(s.candidates, rarity, s.selected)
        if (filled.size < PetSynthesis.REQUIRED) _message.value = "${rarity.label} 펫이 ${filled.size}마리뿐이에요."
        selectedIds.value = filled.map { it.id }
    }

    fun clear() { selectedIds.value = emptyList() }
    fun chooseSpecies(choice: PetSpecies?) { species.value = choice }
    fun dismissMessage() { _message.value = null }
    fun dismissCrafted() { _crafted.value = null }

    fun synthesize() {
        val s = uiState.value
        if (s.problem != null || busy.value) return
        busy.value = true
        viewModelScope.launch {
            val pet = petRepository.synthesize(s.selected.map { it.id }, s.species)
            busy.value = false
            if (pet == null) {
                _message.value = "합성하지 못했어요. 재료를 다시 확인해 주세요."
            } else {
                selectedIds.value = emptyList()
                species.value = null
                _crafted.value = pet
            }
        }
    }
}
