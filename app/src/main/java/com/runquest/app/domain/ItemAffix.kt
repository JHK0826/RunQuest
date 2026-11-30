package com.runquest.app.domain

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 방어구·장신구(방어구·신발·장갑·목걸이·귀고리)에 붙는 수식어. 이름 앞에 붙고(예: 힘과 지력의 사슬 흉갑) 추가 능력치를 준다.
 * 능력치 1개짜리(힘의)와 2개짜리(힘과 지력의)가 있다. 무기에는 붙지 않는다.
 *
 * 추가 능력치 = 기본값 × 등급 배율 × (1 + 0.05 × (레벨 − 1)), 반올림·최소 1. 기본값은 1개짜리 3, 2개짜리 각 2.
 * 드롭할 때 수식어만 정해 저장하고, 추가 능력치는 등급·레벨로 매번 계산한다(강화는 반영하지 않는다).
 */
data class ItemAffix(val stats: List<StatType>) {
    init {
        require(stats.size in 1..2 && stats.distinct().size == stats.size)
    }

    /** 저장용 ID (예: STRENGTH, STRENGTH+INTELLIGENCE) */
    val id: String get() = stats.joinToString("+") { it.name }

    /** 이름 앞에 붙는 말 (예: 힘의, 의지와 지구력의) */
    val label: String
        get() = when (stats.size) {
            1 -> "${stats[0].label}의"
            else -> "${stats[0].label}${withAnd(stats[0].label)} ${stats[1].label}의"
        }

    /** 추가 능력치 */
    fun bonus(rarity: Rarity, level: Int): CharacterStats {
        val base = if (stats.size == 1) SINGLE_BASE else DUAL_BASE
        val levelFactor = 1 + 0.05 * (level.coerceAtLeast(1) - 1)
        val amount = (base * rarity.statMultiplier * levelFactor).roundToInt().coerceAtLeast(1)
        return CharacterStats.of(stats.associateWith { amount })
    }

    companion object {
        const val SINGLE_BASE = 3
        const val DUAL_BASE = 2

        /** 등급별로 능력치 2개짜리 수식어가 붙을 확률 (일반 0% ~ 전설 100%) */
        val DUAL_CHANCE = mapOf(
            Rarity.COMMON to 0.0,
            Rarity.UNCOMMON to 0.25,
            Rarity.RARE to 0.5,
            Rarity.EPIC to 0.75,
            Rarity.LEGENDARY to 1.0,
        )

        /** 수식어가 붙는 부위 */
        val SLOTS = setOf(EquipmentSlot.ARMOR, EquipmentSlot.SHOES, EquipmentSlot.GLOVES, EquipmentSlot.NECKLACE, EquipmentSlot.EARRING)

        val singles: List<ItemAffix> = StatType.entries.map { ItemAffix(listOf(it)) }
        val duals: List<ItemAffix> = StatType.entries.flatMapIndexed { i, a ->
            StatType.entries.drop(i + 1).map { b -> ItemAffix(listOf(a, b)) }
        }
        val all: List<ItemAffix> = singles + duals

        fun fromId(id: String?): ItemAffix? = id?.let { s -> all.firstOrNull { it.id == s } }

        /** 드롭할 때 수식어를 뽑는다. 무기는 null. */
        fun roll(slot: EquipmentSlot, rarity: Rarity, random: Random): ItemAffix? {
            if (slot !in SLOTS) return null
            val dual = random.nextDouble() < (DUAL_CHANCE[rarity] ?: 0.0)
            val pool = if (dual) duals else singles
            return pool[random.nextInt(pool.size)]
        }

        /** 받침이 있으면 "과", 없으면 "와" (힘과, 의지와) */
        private fun withAnd(word: String): String {
            val c = word.last()
            if (c !in '가'..'힣') return "과"
            return if ((c - '가') % 28 != 0) "과" else "와"
        }
    }
}
