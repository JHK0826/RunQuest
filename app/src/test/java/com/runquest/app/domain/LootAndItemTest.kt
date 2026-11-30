package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LootAndItemTest {

    private fun item(rarity: Rarity = Rarity.COMMON, enhance: Int = 0, equipped: Boolean = false, templateId: String = "broadsword") =
        Item(1, templateId, rarity, level = 1, rolledStats = CharacterStats(10, 0, 5, 0), enhanceLevel = enhance, equipped = equipped)

    /** nextDouble() 이 항상 [value] 를 돌려주는 가짜 Random */
    private class FixedRandom(private val value: Double) : Random() {
        override fun nextBits(bitCount: Int): Int = 0
        override fun nextDouble(): Double = value
    }

    @Test
    fun `카탈로그 22종 - 부위별 1개 이상, id 중복 없음`() {
        assertEquals(22, ItemCatalog.all.size)
        assertEquals(ItemCatalog.all.size, ItemCatalog.all.map { it.id }.toSet().size)
        EquipmentSlot.entries.forEach { slot -> assertTrue(ItemCatalog.all.any { it.slot == slot }) }
    }

    @Test
    fun `드롭 비율 - 골드 55 아이템 30 꽝 15`() {
        val roller = RandomLootRoller(Random(42))
        val n = 100_000
        val drops = List(n) { roller.roll(1) }
        val gold = drops.count { it is Drop.Gold } / n.toDouble()
        val items = drops.count { it is Drop.NewItem } / n.toDouble()
        val none = drops.count { it == null } / n.toDouble()
        assertEquals(0.55, gold, 0.01)
        assertEquals(0.30, items, 0.01)
        assertEquals(0.15, none, 0.01)
    }

    @Test
    fun `등급 분포 - 60 25 10 4 1`() {
        val roller = RandomLootRoller(Random(7))
        val n = 100_000
        val counts = HashMap<Rarity, Int>()
        repeat(n) { val r = roller.rollRarity(); counts[r] = (counts[r] ?: 0) + 1 }
        Rarity.entries.forEach { r ->
            assertEquals("${r.label} 비율", r.weight / 100.0, (counts[r] ?: 0) / n.toDouble(), 0.01)
        }
    }

    @Test
    fun `골드량 범위와 레벨 보정`() {
        val roller = RandomLootRoller(Random(1))
        val lv1 = List(2_000) { roller.goldAmount(1) }
        assertTrue(lv1.all { it in 10..30 })
        val lv11 = List(2_000) { roller.goldAmount(11) } // ×2.0
        assertTrue(lv11.all { it in 20..60 })
    }

    @Test
    fun `아이템 능력치 - 등급 배율, 레벨 보정, 최소 1, 기본값 없는 능력치는 0`() {
        val template = ItemCatalog.get("broadsword")!! // 힘 4, 민첩 1
        val common = ItemFactory.rollStats(template, Rarity.COMMON, 1, FixedRandom(0.5))
        assertEquals(CharacterStats(4, 0, 1, 0), common)
        val legend = ItemFactory.rollStats(template, Rarity.LEGENDARY, 1, FixedRandom(0.5))
        assertEquals(18, legend.strength) // 4 × 4.5
        assertEquals(0, legend.endurance)
        val legendLv21 = ItemFactory.rollStats(template, Rarity.LEGENDARY, 21, FixedRandom(0.5))
        assertEquals(36, legendLv21.strength) // 4 × 4.5 × 2.0
    }

    @Test
    fun `랜덤 편차는 ±10퍼센트 이내`() {
        val template = ItemCatalog.get("gem_necklace")!! // 의지 5
        val random = Random(3)
        repeat(1_000) {
            val w = ItemFactory.rollStats(template, Rarity.EPIC, 1, random).willpower // 기준 15
            assertTrue(w in 13..17)
        }
    }

    @Test
    fun `강화 비용과 성공 확률`() {
        assertEquals(30, Enhancement.cost(Rarity.COMMON, 0))
        assertEquals(500 * 10, Enhancement.cost(Rarity.LEGENDARY, 9))
        assertEquals(1.0, Enhancement.successRate(1), 1e-9)
        assertEquals(1.0, Enhancement.successRate(3), 1e-9)
        assertEquals(0.9, Enhancement.successRate(4), 1e-9)
        assertEquals(0.3, Enhancement.successRate(10), 1e-9)
        assertEquals(0.0, Enhancement.successRate(11), 1e-9)
    }

    @Test
    fun `강화 시도 - 성공 실패 최대`() {
        assertEquals(EnhanceResult.SUCCESS, Enhancement.attempt(item(enhance = 0), FixedRandom(0.99)))
        assertEquals(EnhanceResult.SUCCESS, Enhancement.attempt(item(enhance = 3), FixedRandom(0.89))) // +4: 90%
        assertEquals(EnhanceResult.FAILURE, Enhancement.attempt(item(enhance = 3), FixedRandom(0.95)))
        assertEquals(EnhanceResult.MAX_LEVEL, Enhancement.attempt(item(enhance = 10), FixedRandom(0.0)))
    }

    @Test
    fun `강화 단계마다 능력치 10퍼센트 증가`() {
        assertEquals(CharacterStats(10, 0, 5, 0), item(enhance = 0).stats)
        assertEquals(CharacterStats(15, 0, 8, 0), item(enhance = 5).stats) // 10×1.5, 5×1.5=7.5→8
        assertEquals(CharacterStats(20, 0, 10, 0), item(enhance = 10).stats)
    }

    @Test
    fun `판매가와 표시 이름`() {
        assertEquals(20, item(Rarity.COMMON).sellPrice)
        assertEquals(800 * 3, item(Rarity.LEGENDARY, enhance = 4).sellPrice) // ×(1 + 0.5×4)
        assertEquals("희귀 나무 장검 +3", item(Rarity.RARE, enhance = 3).displayName)
        assertEquals("일반 나무 장검", item().displayName)
    }

    @Test
    fun `이름은 착용 레벨 구간의 재질과 종류`() {
        fun named(templateId: String, level: Int) = item(templateId = templateId).copy(level = level)
        // 구간: 10 단위 Lv.1 · 10 · 20 · 30 · 40
        assertEquals(
            listOf(1, 1, 10, 10, 20, 20, 30, 30, 40, 40),
            listOf(1, 9, 10, 19, 20, 29, 30, 39, 40, 99).map { named("broadsword", it).requiredLevel },
        )
        assertEquals(
            listOf("나무 장검", "구리 장검", "사철 장검", "철 장검", "강철 장검"),
            ItemTiers.minLevels.map { named("broadsword", it).name },
        )
        assertEquals(
            listOf("나무 흉갑", "가죽 흉갑", "사슬 흉갑", "철 흉갑", "판금 흉갑"),
            ItemTiers.minLevels.map { named("breastplate", it).name },
        )
        assertEquals(
            listOf("나무 부적", "구리 부적", "철 부적", "은 부적", "금 부적"),
            ItemTiers.minLevels.map { named("gem_necklace", it).name },
        )
        assertEquals("희귀 철 진주 귀고리", Drop.NewItem("pearl_earring", Rarity.RARE, 25, CharacterStats.ZERO).displayName)
        // 종류 이름에는 재질이 들어가지 않는다 (재질은 앞에 붙는다)
        val materials = EquipmentSlot.entries.flatMap(ItemTiers::materials).toSet()
        ItemCatalog.all.forEach { t -> assertTrue(t.name, materials.none { t.name.contains(it) }) }
    }

    @Test
    fun `장비 합계와 전투력`() {
        val items = listOf(
            item(equipped = true),
            item(equipped = true, templateId = "breastplate").copy(id = 2, rolledStats = CharacterStats(1, 6, 0, 0)),
            item(equipped = false).copy(id = 3, rolledStats = CharacterStats(99, 99, 99, 99)),
        )
        val bonus = Equipment.totalBonus(items)
        assertEquals(CharacterStats(11, 6, 5, 0), bonus)
        assertEquals(11 * 4 + 6 * 3 + 5 * 3, bonus.combatPower)
        assertEquals(setOf(EquipmentSlot.WEAPON, EquipmentSlot.ARMOR), Equipment.bySlot(items).keys)
        assertEquals(CharacterStats(21, 16, 15, 10), CharacterStats(10, 10, 10, 10) + bonus)
    }
}
