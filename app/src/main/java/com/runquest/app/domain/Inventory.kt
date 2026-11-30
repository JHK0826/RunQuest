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
