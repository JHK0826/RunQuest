package com.runquest.app.domain

import kotlin.math.roundToInt
import kotlin.random.Random

/** 러닝 중 떨어지는 보상 */
sealed interface Drop {
    data class Gold(val amount: Int) : Drop

    /** 펫 알 (거점 보상). 달린 거리가 쌓이면 부화한다([Hatchery]). */
    data class Egg(val rarity: Rarity) : Drop

    data class NewItem(
        val templateId: String,
        val rarity: Rarity,
        val level: Int,
        val stats: CharacterStats,
        /** 방어구·장신구의 수식어 */
        val affix: ItemAffix? = null,
    ) : Drop {
        val template: ItemTemplate? get() = ItemCatalog.get(templateId)

        /** 수식어 + 재질 + 종류 (예: 힘의 사슬 흉갑) */
        val name: String
            get() {
                val base = template?.let { ItemTiers.itemName(it, level) } ?: "아이템"
                return affix?.let { "${it.label} $base" } ?: base
            }
        val displayName: String get() = "${rarity.label} $name"
    }
}

object LootConfig {
    /** 유효 거리 이만큼마다 1회 추첨 */
    const val INTERVAL_METERS = 500.0
    const val GOLD_CHANCE = 0.55
    const val ITEM_CHANCE = 0.30 // 나머지 15% 는 꽝
    val GOLD_RANGE = 10..30

    /** 레벨 보정: [base] × (1 + 0.1 × (레벨 − 1)), 반올림. 러닝 드롭과 거점 골드가 같은 식을 쓴다. */
    fun levelScaled(base: Int, level: Int): Int = (base * (1 + 0.1 * (level.coerceAtLeast(1) - 1))).roundToInt()
}

/** 드롭 추첨기. 테스트에서 결과를 고정할 수 있도록 인터페이스로 둔다. */
fun interface LootRoller {
    fun roll(level: Int): Drop?
}

class RandomLootRoller(private val random: Random = Random.Default) : LootRoller {

    override fun roll(level: Int): Drop? {
        val r = random.nextDouble()
        return when {
            r < LootConfig.GOLD_CHANCE -> Drop.Gold(goldAmount(level))
            r < LootConfig.GOLD_CHANCE + LootConfig.ITEM_CHANCE -> newItem(level)
            else -> null
        }
    }

    /** 골드 = 랜덤(10~30) × (1 + 0.1 × (레벨 − 1)) */
    fun goldAmount(level: Int): Int =
        LootConfig.levelScaled(random.nextInt(LootConfig.GOLD_RANGE.first, LootConfig.GOLD_RANGE.last + 1), level)

    fun rollRarity(): Rarity {
        val total = Rarity.entries.sumOf { it.weight }
        var pick = random.nextInt(total)
        for (rarity in Rarity.entries) {
            if (pick < rarity.weight) return rarity
            pick -= rarity.weight
        }
        return Rarity.COMMON
    }

    fun newItem(level: Int): Drop.NewItem {
        val template = ItemCatalog.all[random.nextInt(ItemCatalog.all.size)]
        val rarity = rollRarity()
        return Drop.NewItem(
            template.id, rarity, level, ItemFactory.rollStats(template, rarity, level, random),
            ItemAffix.roll(template.slot, rarity, random),
        )
    }
}
