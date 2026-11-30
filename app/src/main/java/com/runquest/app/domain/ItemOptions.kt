package com.runquest.app.domain

import kotlin.math.roundToInt
import kotlin.random.Random

/** 아이템 추가 옵션: 능력치 5종 중 하나와 수치 */
data class ItemOption(val stat: StatType, val value: Int) {
    val bonus: CharacterStats get() = CharacterStats.of(mapOf(stat to value))
    val label: String get() = "${stat.label} +$value"
}

/** 옵션 부여석으로 하는 일 */
enum class OptionAction(val label: String) {
    /** 옵션이 없는 아이템에 새 옵션 (능력치·수치 모두 무작위) */
    ADD("옵션 부여"),
    /** 능력치만 다른 것으로 바꾼다 (수치는 그대로) */
    CHANGE_STAT("옵션 변경"),
    /** 수치만 다시 뽑는다 (능력치는 그대로) */
    REROLL_VALUE("수치 변경"),
}

enum class OptionResult { SUCCESS, NOT_ENOUGH_STONES, NOT_ENOUGH_GOLD, NOT_ALLOWED }

/**
 * 옵션 부여석과 골드로 아이템에 추가 옵션을 붙이거나 바꾼다. 어떤 아이템(무기 포함)에도 1개 붙일 수 있다.
 * 수치 범위 = [1 ~ 4] × 등급 배율 × (1 + 0.05 × (레벨 − 1)), 반올림, 최소 1. 강화는 반영하지 않는다.
 */
object ItemOptions {
    const val STONE_COST = 1
    const val MIN_BASE = 1
    const val MAX_BASE = 4

    /** 골드 비용 = 등급별 강화 기본 비용 (일반 30 ~ 전설 500) */
    fun goldCost(item: Item): Int = item.rarity.enhanceBase

    fun range(rarity: Rarity, level: Int): IntRange {
        val f = rarity.statMultiplier * (1 + 0.05 * (level.coerceAtLeast(1) - 1))
        val low = (MIN_BASE * f).roundToInt().coerceAtLeast(1)
        val high = (MAX_BASE * f).roundToInt().coerceAtLeast(low)
        return low..high
    }

    fun allowed(item: Item, action: OptionAction): Boolean = when (action) {
        OptionAction.ADD -> item.option == null
        OptionAction.CHANGE_STAT, OptionAction.REROLL_VALUE -> item.option != null
    }

    /** 새 옵션을 뽑는다. 허용되지 않는 동작이면 null */
    fun roll(item: Item, action: OptionAction, random: Random): ItemOption? {
        if (!allowed(item, action)) return null
        val r = range(item.rarity, item.level)
        fun value() = random.nextInt(r.first, r.last + 1)
        return when (action) {
            OptionAction.ADD -> ItemOption(StatType.entries[random.nextInt(StatType.entries.size)], value())
            OptionAction.CHANGE_STAT -> {
                val current = item.option!!
                val others = StatType.entries - current.stat
                ItemOption(others[random.nextInt(others.size)], current.value)
            }
            OptionAction.REROLL_VALUE -> item.option!!.copy(value = value())
        }
    }
}
