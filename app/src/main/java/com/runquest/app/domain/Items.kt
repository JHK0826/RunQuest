package com.runquest.app.domain

import kotlin.math.roundToInt
import kotlin.random.Random

enum class EquipmentSlot(val label: String) {
    WEAPON("무기"),
    ARMOR("방어구"),
    SHOES("신발"),
    GLOVES("장갑"),
    NECKLACE("목걸이"),
    EARRING("귀고리"),
}

/**
 * 아이템 등급.
 * @param weight 드롭 시 등급 추첨 가중치(%)
 * @param statMultiplier 능력치 배율
 * @param sellBase 판매 기본가(골드)
 * @param enhanceBase 강화 기본 비용(골드)
 * 표시 색은 테마(ui/theme/Theme.kt 의 AppColors.rarity)에서 라이트·다크별로 정한다.
 */
enum class Rarity(
    val label: String,
    val weight: Int,
    val statMultiplier: Double,
    val sellBase: Int,
    val enhanceBase: Int,
) {
    COMMON("일반", 60, 1.0, 20, 30),
    UNCOMMON("고급", 25, 1.4, 50, 60),
    RARE("희귀", 10, 2.0, 120, 120),
    EPIC("영웅", 4, 3.0, 300, 250),
    LEGENDARY("전설", 1, 4.5, 800, 500),
}

/**
 * 아이템 종류(도감). 실제로 드롭되는 아이템은 이 템플릿에 등급·레벨·능력치가 붙은 [Item] 이다.
 * @param name 재질을 뺀 종류 이름(예: 장검). 아이템 이름은 착용 레벨 구간의 재질을 앞에 붙인다([ItemTiers]).
 */
data class ItemTemplate(
    val id: String,
    val name: String,
    val slot: EquipmentSlot,
    /** UI 에서 drawable 리소스로 바꾸는 키 */
    val iconKey: String,
    val baseStats: CharacterStats,
)

object ItemCatalog {
    private fun t(id: String, name: String, slot: EquipmentSlot, str: Int = 0, end: Int = 0, agi: Int = 0, wil: Int = 0, int: Int = 0) =
        ItemTemplate(id, name, slot, iconKey = id, baseStats = CharacterStats(str, end, agi, wil, int))

    val all: List<ItemTemplate> = listOf(
        t("broadsword", "장검", EquipmentSlot.WEAPON, str = 4, agi = 1),
        t("battle_axe", "도끼", EquipmentSlot.WEAPON, str = 5, end = 1),
        t("plain_dagger", "단검", EquipmentSlot.WEAPON, str = 1, agi = 4),
        t("wizard_staff", "지팡이", EquipmentSlot.WEAPON, int = 4, wil = 1),
        t("bow_arrow", "활", EquipmentSlot.WEAPON, str = 2, agi = 3),
        t("spiked_mace", "메이스", EquipmentSlot.WEAPON, str = 4, end = 2),
        t("breastplate", "흉갑", EquipmentSlot.ARMOR, str = 1, end = 5),
        t("leather_armor", "경갑", EquipmentSlot.ARMOR, end = 3, agi = 2),
        t("scale_mail", "갑옷", EquipmentSlot.ARMOR, end = 4, wil = 1),
        t("running_shoe", "신발", EquipmentSlot.SHOES, end = 1, agi = 4),
        t("boots", "장화", EquipmentSlot.SHOES, end = 3, agi = 2),
        t("gloves", "장갑", EquipmentSlot.GLOVES, str = 2, agi = 2),
        t("winter_gloves", "완갑", EquipmentSlot.GLOVES, end = 2, wil = 2),
        t("gauntlet", "건틀릿", EquipmentSlot.GLOVES, str = 3, end = 2),
        t("primitive_necklace", "목걸이", EquipmentSlot.NECKLACE, str = 1, wil = 3),
        t("heart_necklace", "하트 목걸이", EquipmentSlot.NECKLACE, end = 2, wil = 3),
        t("gem_pendant", "펜던트", EquipmentSlot.NECKLACE, agi = 1, int = 4),
        t("gem_necklace", "부적", EquipmentSlot.NECKLACE, int = 2, wil = 3),
        t("earrings", "귀고리", EquipmentSlot.EARRING, agi = 2, wil = 2),
        t("drop_earrings", "물방울 귀고리", EquipmentSlot.EARRING, agi = 1, wil = 3),
        t("pearl_earring", "진주 귀고리", EquipmentSlot.EARRING, end = 1, int = 3),
        t("crystal_earrings", "수정 귀고리", EquipmentSlot.EARRING, agi = 3, wil = 2),
    )

    private val byId = all.associateBy { it.id }

    fun get(id: String): ItemTemplate? = byId[id]
}

/**
 * 착용 레벨 구간. 아이템은 떨어질 때의 캐릭터 레벨로 구간이 정해지고, 구간마다 재질(이름·아이콘)이 좋아진다.
 * 착용 레벨은 10 단위로 고정(Lv.1·10·20·30·40)이다. 등급(일반~전설)은 재질과 따로 뽑히고, 이름 앞말과 테두리 색으로 보인다.
 */
object ItemTiers {
    /** 구간별 착용 레벨 */
    val minLevels = listOf(1, 10, 20, 30, 40)

    private val weaponMaterials = listOf("나무", "구리", "사철", "철", "강철")
    private val armorMaterials = listOf("나무", "가죽", "사슬", "철", "판금") // 방어구·신발·장갑
    private val jewelMaterials = listOf("나무", "구리", "철", "은", "금") // 목걸이·귀고리

    /** 0 = Lv.1~9, 1 = Lv.10~19, 2 = Lv.20~29, 3 = Lv.30~39, 4 = Lv.40 이상 */
    fun index(level: Int): Int = minLevels.indexOfLast { level >= it }.coerceAtLeast(0)

    /** 구간의 착용 레벨 */
    fun requiredLevel(level: Int): Int = minLevels[index(level)]

    fun materials(slot: EquipmentSlot): List<String> = when (slot) {
        EquipmentSlot.WEAPON -> weaponMaterials
        EquipmentSlot.NECKLACE, EquipmentSlot.EARRING -> jewelMaterials
        else -> armorMaterials
    }

    fun material(slot: EquipmentSlot, level: Int): String = materials(slot)[index(level)]

    /** 재질 + 종류 (예: 사슬 흉갑) */
    fun itemName(template: ItemTemplate, level: Int): String = "${material(template.slot, level)} ${template.name}"
}

/** 보유 중인 아이템 1개 */
data class Item(
    val id: Long,
    val templateId: String,
    val rarity: Rarity,
    /** 드롭될 때의 캐릭터 레벨 */
    val level: Int,
    /** 드롭될 때 정해진 능력치 (강화 전) */
    val rolledStats: CharacterStats,
    val enhanceLevel: Int = 0,
    val equipped: Boolean = false,
    val acquiredAt: Long = 0L,
    val sourceRunId: Long? = null,
    /** 방어구·장신구의 수식어 (추가 능력치). 무기와 v0.4 이하 아이템은 null */
    val affix: ItemAffix? = null,
    /** 잠금: 잠긴 아이템은 판매(일괄 판매 포함)할 수 없다 */
    val locked: Boolean = false,
    /** 옵션 부여석으로 붙인 추가 옵션 */
    val option: ItemOption? = null,
) {
    val template: ItemTemplate? get() = ItemCatalog.get(templateId)
    val slot: EquipmentSlot? get() = template?.slot

    /** 착용 레벨(구간의 시작 레벨). 아이템은 늘 그때의 캐릭터 레벨로 떨어지므로 착용 제한에 걸리지 않는다. */
    val requiredLevel: Int get() = ItemTiers.requiredLevel(level)

    /** 재질 + 종류 (예: 구리 장검). 목록 칸처럼 좁은 곳에 쓴다. */
    val name: String get() = template?.let { ItemTiers.itemName(it, level) } ?: "알 수 없는 아이템"

    /** 수식어 + 재질 + 종류 (예: 힘과 지력의 사슬 흉갑) */
    val fullName: String get() = affix?.let { "${it.label} $name" } ?: name

    /** 수식어의 추가 능력치 */
    val affixBonus: CharacterStats get() = affix?.bonus(rarity, level) ?: CharacterStats.ZERO

    /** 최종 능력치 = 강화가 반영된 기본 능력치 + 수식어 추가 능력치 + 추가 옵션 */
    val stats: CharacterStats get() = Enhancement.apply(rolledStats, enhanceLevel) + affixBonus + (option?.bonus ?: CharacterStats.ZERO)

    /** 등급 + 수식어 + 재질 + 종류 + 강화 (예: 희귀 힘과 지력의 사슬 흉갑 +3) */
    val displayName: String
        get() = buildString {
            append(rarity.label).append(' ').append(fullName)
            if (enhanceLevel > 0) append(" +").append(enhanceLevel)
        }

    val sellPrice: Int get() = (rarity.sellBase * (1 + 0.5 * enhanceLevel)).roundToInt()
    val isMaxEnhanced: Boolean get() = enhanceLevel >= Enhancement.MAX_LEVEL
    val enhanceCost: Int get() = Enhancement.cost(rarity, enhanceLevel)
    val enhanceSuccessRate: Double get() = Enhancement.successRate(enhanceLevel + 1)
}

object ItemFactory {
    /** 능력치 = 기본값 × 등급 배율 × (1 + 0.05 × (레벨 − 1)) × 랜덤(0.9~1.1), 반올림, 기본값이 있는 능력치는 최소 1 */
    fun rollStats(template: ItemTemplate, rarity: Rarity, level: Int, random: Random): CharacterStats {
        val levelFactor = 1 + 0.05 * (level.coerceAtLeast(1) - 1)
        fun roll(base: Int): Int {
            if (base == 0) return 0
            val v = base * rarity.statMultiplier * levelFactor * random.nextDouble(0.9, 1.1)
            return v.roundToInt().coerceAtLeast(1)
        }
        val b = template.baseStats
        return CharacterStats(roll(b.strength), roll(b.endurance), roll(b.agility), roll(b.willpower), roll(b.intelligence))
    }
}

enum class EnhanceResult { SUCCESS, FAILURE, MAX_LEVEL, NOT_ENOUGH_GOLD }

object Enhancement {
    const val MAX_LEVEL = 10

    /** 현재 [currentLevel] 에서 다음 단계로 강화하는 비용 */
    fun cost(rarity: Rarity, currentLevel: Int): Int = rarity.enhanceBase * (currentLevel + 1)

    /** [targetLevel] 로 올라갈 성공 확률. +1~+3 은 100%, 이후 단계마다 10%p 씩 감소 (+10: 30%) */
    fun successRate(targetLevel: Int): Double = when {
        targetLevel <= 3 -> 1.0
        targetLevel > MAX_LEVEL -> 0.0
        else -> 1.0 - 0.1 * (targetLevel - 3)
    }

    /** 강화 단계마다 능력치 +10% (반올림) */
    fun apply(stats: CharacterStats, level: Int): CharacterStats {
        if (level <= 0) return stats
        val f = 1 + 0.1 * level
        fun up(v: Int) = (v * f).roundToInt()
        return CharacterStats(up(stats.strength), up(stats.endurance), up(stats.agility), up(stats.willpower), up(stats.intelligence))
    }

    /**
     * 강화를 시도한다. 골드 확인과 차감은 호출 측에서 한다.
     * 실패해도 강화 단계는 떨어지지 않고 아이템도 사라지지 않는다.
     */
    fun attempt(item: Item, random: Random): EnhanceResult = roll(item.enhanceLevel, random)

    /** [currentLevel] 에서 한 단계 강화를 시도한다 (장비·펫 공통). */
    fun roll(currentLevel: Int, random: Random): EnhanceResult {
        if (currentLevel >= MAX_LEVEL) return EnhanceResult.MAX_LEVEL
        return if (random.nextDouble() < successRate(currentLevel + 1)) EnhanceResult.SUCCESS else EnhanceResult.FAILURE
    }
}

object Equipment {
    /** 장착 중인 아이템의 능력치 합계 */
    fun totalBonus(items: List<Item>): CharacterStats =
        items.filter { it.equipped }.fold(CharacterStats.ZERO) { acc, item -> acc + item.stats }

    /** 부위별 장착 아이템 */
    fun bySlot(items: List<Item>): Map<EquipmentSlot, Item> =
        items.filter { it.equipped }.mapNotNull { item -> item.slot?.let { it to item } }.toMap()
}
