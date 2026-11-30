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

/** 지금 캐릭터 기준으로 아이템을 비교·정렬·일괄 판매한다 */
class InventoryCalculator(
    private val cls: CharacterClass,
    private val level: Int,
    private val items: List<Item>,
) {
    private val equipped = Equipment.bySlot(items)
    private val base = ClassGrowth.baseStats(cls, level)
    private val currentTotal = base + Equipment.totalBonus(items)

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
 * 결과의 종류(부위)는 무작위, 레벨은 재료 중 가장 높은 레벨(같은 구간이라 착용 레벨은 그대로), 방어구·장신구에는 수식어가 새로 붙는다.
 */
object Synthesis {
    const val REQUIRED = 9

    /** 합성하면 나오는 등급. 전설이면 null */
    fun next(rarity: Rarity): Rarity? = Rarity.entries.getOrNull(rarity.ordinal + 1)

    /** 같은 등급·같은 착용 레벨 구간 묶음 */
    data class Group(val rarity: Rarity, val tierIndex: Int, val candidates: List<Item>) {
        val requiredLevel: Int get() = ItemTiers.minLevels[tierIndex]
        val result: Rarity? get() = next(rarity)
        val canSynthesize: Boolean get() = result != null && candidates.size >= REQUIRED

        /** 재료로 쓸 아이템: 강화 안 한 것 → 오래된 것부터 */
        val materials: List<Item>
            get() = candidates.sortedWith(compareBy<Item> { it.enhanceLevel }.thenBy { it.acquiredAt }.thenBy { it.id }).take(REQUIRED)

        /** 재료 중 강화한 아이템이 섞여 있는지 (화면에서 경고) */
        val usesEnhanced: Boolean get() = materials.any { it.enhanceLevel > 0 }
    }

    /** 재료가 될 수 있는 아이템을 등급·착용 레벨 구간으로 묶는다 (전설 제외, 높은 등급 → 높은 구간 순) */
    fun groups(items: List<Item>): List<Group> =
        items.filter { !it.equipped && !it.locked && next(it.rarity) != null && it.template != null }
            .groupBy { it.rarity to ItemTiers.index(it.level) }
            .map { (key, list) -> Group(key.first, key.second, list) }
            .sortedWith(compareByDescending<Group> { it.rarity.ordinal }.thenByDescending { it.tierIndex })

    /** 합성 결과로 만들 새 아이템 (아직 저장 전) */
    fun craft(group: Group, random: kotlin.random.Random): Drop.NewItem? {
        val rarity = group.result ?: return null
        if (!group.canSynthesize) return null
        val level = group.materials.maxOf { it.level }
        val template = ItemCatalog.all[random.nextInt(ItemCatalog.all.size)]
        return Drop.NewItem(
            template.id, rarity, level, ItemFactory.rollStats(template, rarity, level, random),
            ItemAffix.roll(template.slot, rarity, random),
        )
    }
}
