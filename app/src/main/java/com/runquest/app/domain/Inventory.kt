package com.runquest.app.domain

/** 인벤토리 정렬 기준 */
enum class InventorySort(val label: String) {
    /** 등급 높은 순 → 전투력 상승량 → 최신순 */
    RARITY("등급순"),
    /** 지금 장비 대신 끼면 오르는 전투력이 큰 순 → 등급 → 최신순 */
    POWER("전투력 상승순"),
    /** 얻은 시각 최신순 */
    NEWEST("최신순"),
}

/**
 * 지금 캐릭터 기준으로 아이템을 비교·정렬·일괄 판매한다.
 * @param extra 장비 밖의 추가 능력치 (동행 펫). 전투력이 캐릭터 화면과 같게 나오도록 더한다.
 */
class InventoryCalculator(
    private val cls: CharacterClass,
    private val level: Int,
    private val items: List<Item>,
    extra: CharacterStats = CharacterStats.ZERO,
) {
    private val equipped = Equipment.bySlot(items)
    private val base = ClassGrowth.baseStats(cls, level)
    private val currentTotal = base + Equipment.totalBonus(items) + extra

    /** 지금 전투력 */
    val currentPower: Int = Combat.compute(cls, level, currentTotal).combatPower

    /**
     * [item] 을 같은 부위에 장착하면 바뀌는 전투력. 이미 장착 중이면 0.
     * 같은 부위에 장착한 아이템이 있으면 그 아이템을 빼고 계산한다.
     */
    fun powerDelta(item: Item): Int {
        if (item.equipped) return 0
        val slot = item.slot ?: return 0
        val replaced = equipped[slot]?.stats ?: CharacterStats.ZERO
        val total = currentTotal - replaced + item.stats
        return Combat.compute(cls, level, total).combatPower - currentPower
    }

    fun sorted(sort: InventorySort): List<Item> {
        val newest = compareByDescending<Item> { it.acquiredAt }.thenByDescending { it.id }
        val deltas = items.associate { it.id to powerDelta(it) }
        val comparator = when (sort) {
            InventorySort.RARITY -> compareByDescending<Item> { it.rarity.ordinal }.thenByDescending { deltas[it.id] }.then(newest)
            InventorySort.POWER -> compareByDescending<Item> { deltas[it.id] }.thenByDescending { it.rarity.ordinal }.then(newest)
            InventorySort.NEWEST -> newest
        }
        return items.sortedWith(comparator)
    }

    companion object {
        /** 일괄 판매 대상: 고른 등급이면서 장착·잠금이 아닌 아이템 */
        fun bulkSellTargets(items: List<Item>, rarities: Set<Rarity>): List<Item> =
            items.filter { it.rarity in rarities && !it.equipped && !it.locked }
    }
}

/**
 * 장비 합성: 같은 등급·같은 착용 레벨 구간의 아이템 [REQUIRED] 개를 합쳐 다음 등급 아이템 1개를 만든다 (예: 일반 9개 → 고급 1개).
 * 장착 중이거나 잠긴 아이템은 재료로 쓰지 않는다. 전설은 더 올라갈 등급이 없다.
 * 결과의 종류는 고를 수 있다(부위만 고르면 그 부위에서 무작위, 아무것도 안 고르면 전체에서 무작위).
 * 레벨은 재료 중 가장 높은 레벨(같은 구간이라 착용 레벨은 그대로), 방어구·장신구에는 수식어가 새로 붙는다.
 */
object Synthesis {
    const val REQUIRED = 9

    /** 합성하면 나오는 등급. 전설이면 null */
    fun next(rarity: Rarity): Rarity? = Rarity.entries.getOrNull(rarity.ordinal + 1)

    /** 재료가 될 수 있는 아이템인지 (장착·잠금·전설·알 수 없는 종류 제외) */
    fun isMaterial(item: Item): Boolean = !item.equipped && !item.locked && next(item.rarity) != null && item.template != null

    /** 재료를 고르는 순서: 강화 안 한 것 → 오래된 것부터 */
    val materialOrder: Comparator<Item> = compareBy<Item> { it.enhanceLevel }.thenBy { it.acquiredAt }.thenBy { it.id }

    /** 같은 등급·같은 착용 레벨 구간 묶음 */
    data class Group(val rarity: Rarity, val tierIndex: Int, val candidates: List<Item>) {
        val requiredLevel: Int get() = ItemTiers.minLevels[tierIndex]
        val result: Rarity? get() = next(rarity)
        val canSynthesize: Boolean get() = result != null && candidates.size >= REQUIRED

        /** 자동으로 넣을 재료 */
        val materials: List<Item> get() = candidates.sortedWith(materialOrder).take(REQUIRED)

        fun contains(item: Item): Boolean = item.rarity == rarity && ItemTiers.index(item.level) == tierIndex
    }

    /** 재료가 될 수 있는 아이템을 등급·착용 레벨 구간으로 묶는다 (높은 등급 → 높은 구간 순) */
    fun groups(items: List<Item>): List<Group> =
        items.filter(::isMaterial)
            .groupBy { it.rarity to ItemTiers.index(it.level) }
            .map { (key, list) -> Group(key.first, key.second, list) }
            .sortedWith(compareByDescending<Group> { it.rarity.ordinal }.thenByDescending { it.tierIndex })

    /**
     * 자동 넣기. 이미 넣은 재료가 있으면 그 묶음에서 남은 칸을 채우고,
     * 비어 있으면 9개를 채울 수 있는 묶음 중 가장 낮은 등급·낮은 구간을 고른다(없으면 가장 많이 모은 묶음).
     */
    fun autoFill(items: List<Item>, selected: List<Item>): List<Item> {
        val all = groups(items)
        val group = selected.firstOrNull()?.let { first -> all.firstOrNull { it.contains(first) } }
            ?: all.filter { it.canSynthesize }.minWithOrNull(compareBy<Group> { it.rarity.ordinal }.thenBy { it.tierIndex })
            ?: all.maxWithOrNull(compareBy<Group> { it.candidates.size }.thenBy { -it.rarity.ordinal })
            ?: return selected
        val chosen = selected.filter { group.contains(it) && isMaterial(it) }.distinctBy { it.id }
        val ids = chosen.map { it.id }.toSet()
        val rest = group.candidates.filter { it.id !in ids }.sortedWith(materialOrder)
        return (chosen + rest).take(REQUIRED)
    }

    /** 고른 재료로 합성할 수 없는 이유. 합성할 수 있으면 null */
    fun problem(materials: List<Item>): String? = when {
        materials.size != REQUIRED || materials.distinctBy { it.id }.size != REQUIRED -> "재료 ${REQUIRED}개를 넣어 주세요."
        materials.any { !isMaterial(it) } -> "장착 중·잠김·전설 장비는 재료로 쓸 수 없어요."
        materials.map { it.rarity }.distinct().size != 1 -> "같은 등급끼리만 합성할 수 있어요."
        materials.map { ItemTiers.index(it.level) }.distinct().size != 1 -> "같은 착용 레벨끼리만 합성할 수 있어요."
        else -> null
    }

    /** 결과로 만들 종류의 후보: [templateId] 를 고르면 그것, [slot] 만 고르면 그 부위 전체, 둘 다 없으면 전체 */
    fun resultCandidates(slot: EquipmentSlot?, templateId: String?): List<ItemTemplate> {
        templateId?.let { id -> ItemCatalog.get(id)?.let { return listOf(it) } }
        return if (slot == null) ItemCatalog.all else ItemCatalog.all.filter { it.slot == slot }
    }

    /** 합성 결과로 만들 새 아이템 (아직 저장 전). 재료가 맞지 않으면 null */
    fun craft(
        materials: List<Item>,
        random: kotlin.random.Random,
        slot: EquipmentSlot? = null,
        templateId: String? = null,
    ): Drop.NewItem? {
        if (problem(materials) != null) return null
        val rarity = next(materials.first().rarity) ?: return null
        val level = materials.maxOf { it.level }
        val pool = resultCandidates(slot, templateId)
        val template = pool[random.nextInt(pool.size)]
        return Drop.NewItem(
            template.id, rarity, level, ItemFactory.rollStats(template, rarity, level, random),
            ItemAffix.roll(template.slot, rarity, random),
        )
    }
}
