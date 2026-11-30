package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AffixAndInventoryTest {

    private var nextId = 1L
    private fun item(
        templateId: String,
        rarity: Rarity = Rarity.COMMON,
        stats: CharacterStats = CharacterStats(0, 0, 0, 0),
        equipped: Boolean = false,
        locked: Boolean = false,
        affix: String? = null,
        acquiredAt: Long = nextId,
    ) = Item(nextId++, templateId, rarity, level = 1, rolledStats = stats, equipped = equipped, acquiredAt = acquiredAt, affix = ItemAffix.fromId(affix), locked = locked)

    @Test
    fun `수식어 이름 - 1개는 '힘의', 2개는 받침에 따라 '과·와'`() {
        assertEquals(5, ItemAffix.singles.size)
        assertEquals(10, ItemAffix.duals.size)
        assertEquals("힘의", ItemAffix.fromId("STRENGTH")!!.label)
        assertEquals("힘과 지력의", ItemAffix.fromId("STRENGTH+INTELLIGENCE")!!.label)
        assertEquals("의지와 지구력의", ItemAffix.fromId("WILLPOWER+ENDURANCE")!!.label)
        assertEquals("민첩과 의지의", ItemAffix.fromId("AGILITY+WILLPOWER")!!.label)
        assertTrue(ItemAffix.all.all { ItemAffix.fromId(it.id) == it }) // 저장 ID 왕복
        assertNull(ItemAffix.fromId(null))
        assertNull(ItemAffix.fromId(""))
    }

    @Test
    fun `수식어 추가 능력치 - 1개 3, 2개 각 2에 등급·레벨 보정`() {
        assertEquals(CharacterStats(3, 0, 0, 0), ItemAffix.fromId("STRENGTH")!!.bonus(Rarity.COMMON, 1))
        val dual = ItemAffix.fromId("STRENGTH+INTELLIGENCE")!!.bonus(Rarity.LEGENDARY, 41) // 2 × 4.5 × 3.0 = 27
        assertEquals(CharacterStats(27, 0, 0, 0, 27), dual)
    }

    @Test
    fun `수식어는 방어구·장신구에만, 일반은 1개짜리, 전설은 2개짜리`() {
        val random = Random(7)
        repeat(200) {
            assertNull(ItemAffix.roll(EquipmentSlot.WEAPON, Rarity.LEGENDARY, random))
            ItemAffix.SLOTS.forEach { slot ->
                assertEquals(1, ItemAffix.roll(slot, Rarity.COMMON, random)!!.stats.size)
                assertEquals(2, ItemAffix.roll(slot, Rarity.LEGENDARY, random)!!.stats.size)
            }
        }
        // 드롭된 방어구·장신구에는 항상 수식어가 붙는다
        val roller = RandomLootRoller(Random(3))
        repeat(500) {
            val drop = roller.newItem(5)
            val slot = drop.template!!.slot
            if (slot == EquipmentSlot.WEAPON) assertNull(drop.affix) else assertNotNull(drop.affix)
        }
    }

    @Test
    fun `수식어가 붙은 아이템 - 이름과 최종 능력치`() {
        val chest = Item(1, "breastplate", Rarity.RARE, level = 20, rolledStats = CharacterStats(2, 10, 0, 0), enhanceLevel = 2, affix = ItemAffix.fromId("STRENGTH+INTELLIGENCE"))
        assertEquals("힘과 지력의 사슬 흉갑", chest.fullName)
        assertEquals("희귀 힘과 지력의 사슬 흉갑 +2", chest.displayName)
        assertEquals("사슬 흉갑", chest.name)
        // 강화(+20%)는 기본 능력치에만: 힘 2→2, 지구력 10→12, 수식어 2 × 2.0 × 1.95 = 7.8 → 8
        assertEquals(CharacterStats(2 + 8, 12, 0, 0, 8), chest.stats)
        val drop = Drop.NewItem("breastplate", Rarity.RARE, 20, CharacterStats(2, 10, 0, 0), ItemAffix.fromId("STRENGTH"))
        assertEquals("희귀 힘의 사슬 흉갑", drop.displayName)
    }

    @Test
    fun `체크포인트에 수식어 저장, 예전 형식도 읽기`() {
        val loot = listOf(LootRecord(Drop.NewItem("gloves", Rarity.EPIC, 7, CharacterStats(1, 2, 3, 4, 5), ItemAffix.fromId("AGILITY+WILLPOWER")), 500.0))
        assertEquals(loot, CheckpointCodec.decodeLoot(CheckpointCodec.encodeLoot(loot)))
        val old = CheckpointCodec.decodeLoot("I|gloves|EPIC|7|1,2,3,4,5|500.0")
        assertNull((old.single().drop as Drop.NewItem).affix)
    }

    @Test
    fun `전투력 상승량 - 같은 부위 장착 아이템과 바꿔 계산, 장착 중이면 0`() {
        val worn = item("broadsword", stats = CharacterStats(4, 0, 1, 0), equipped = true)
        val better = item("battle_axe", stats = CharacterStats(20, 2, 0, 0))
        val worse = item("plain_dagger", stats = CharacterStats(1, 0, 1, 0))
        val ring = item("earrings", stats = CharacterStats(0, 0, 0, 0), affix = "STRENGTH")
        val calc = InventoryCalculator(CharacterClass.WARRIOR, 10, listOf(worn, better, worse, ring))
        assertEquals(0, calc.powerDelta(worn))
        assertTrue(calc.powerDelta(better) > 0)
        assertTrue(calc.powerDelta(worse) < 0)
        assertTrue(calc.powerDelta(ring) > 0) // 빈 부위 + 수식어 힘 +3
        val equippedAfter = Combat.compute(
            CharacterClass.WARRIOR, 10, ClassGrowth.baseStats(CharacterClass.WARRIOR, 10) + better.stats,
        ).combatPower
        assertEquals(equippedAfter - calc.currentPower, calc.powerDelta(better))
    }

    @Test
    fun `정렬 - 등급순·전투력 상승순·최신순`() {
        val common = item("battle_axe", Rarity.COMMON, CharacterStats(30, 0, 0, 0), acquiredAt = 1)
        val legendaryWeak = item("plain_dagger", Rarity.LEGENDARY, CharacterStats(0, 0, 1, 0), acquiredAt = 2)
        val rareMid = item("broadsword", Rarity.RARE, CharacterStats(10, 0, 0, 0), acquiredAt = 3)
        val calc = InventoryCalculator(CharacterClass.KNIGHT, 5, listOf(common, legendaryWeak, rareMid))
        assertEquals(listOf(legendaryWeak, rareMid, common), calc.sorted(InventorySort.RARITY))
        assertEquals(listOf(common, rareMid, legendaryWeak), calc.sorted(InventorySort.POWER))
        assertEquals(listOf(rareMid, legendaryWeak, common), calc.sorted(InventorySort.NEWEST))
    }

    @Test
    fun `일괄 판매 대상 - 고른 등급, 장착·잠금 제외`() {
        val a = item("gloves", Rarity.COMMON)
        val b = item("boots", Rarity.COMMON, equipped = true)
        val c = item("earrings", Rarity.COMMON, locked = true)
        val d = item("broadsword", Rarity.UNCOMMON)
        val e = item("plain_dagger", Rarity.EPIC)
        val all = listOf(a, b, c, d, e)
        assertEquals(listOf(a), InventoryCalculator.bulkSellTargets(all, setOf(Rarity.COMMON)))
        assertEquals(listOf(a, d), InventoryCalculator.bulkSellTargets(all, setOf(Rarity.COMMON, Rarity.UNCOMMON)))
        assertTrue(InventoryCalculator.bulkSellTargets(all, emptySet()).isEmpty())
    }

    private fun levelItem(rarity: Rarity, level: Int, enhance: Int = 0, equipped: Boolean = false, locked: Boolean = false, acquiredAt: Long = nextId) =
        Item(nextId++, "gloves", rarity, level = level, rolledStats = CharacterStats(1, 0, 0, 0), enhanceLevel = enhance, equipped = equipped, locked = locked, acquiredAt = acquiredAt)

    @Test
    fun `합성 묶음 - 같은 등급·같은 착용 레벨 구간, 장착·잠금·전설 제외`() {
        val items = (1..8).map { levelItem(Rarity.COMMON, 3) } + levelItem(Rarity.COMMON, 9) + // 일반 Lv.1 구간 9개
            levelItem(Rarity.COMMON, 10) + // 일반 Lv.10 구간 (다른 묶음)
            levelItem(Rarity.COMMON, 4, equipped = true) + levelItem(Rarity.COMMON, 5, locked = true) + // 재료 아님
            levelItem(Rarity.UNCOMMON, 2) + levelItem(Rarity.LEGENDARY, 2)
        val groups = Synthesis.groups(items)
        assertEquals(listOf(Rarity.UNCOMMON to 0, Rarity.COMMON to 1, Rarity.COMMON to 0), groups.map { it.rarity to it.tierIndex })
        val commonLv1 = groups.last()
        assertEquals(9, commonLv1.candidates.size)
        assertTrue(commonLv1.canSynthesize)
        assertEquals(Rarity.UNCOMMON, commonLv1.result)
        assertEquals(1, commonLv1.requiredLevel)
        assertTrue(!groups.first().canSynthesize) // 고급 1개뿐
        assertEquals(null, Synthesis.next(Rarity.LEGENDARY))
    }

    @Test
    fun `자동 넣기 - 넣은 재료의 묶음을 채우고, 비어 있으면 9개를 모은 가장 낮은 등급부터`() {
        val commons = (1..10).map { levelItem(Rarity.COMMON, 12, acquiredAt = 100L + it) } // Lv.10 구간
        val enhancedCommon = levelItem(Rarity.COMMON, 12, enhance = 2, acquiredAt = 1)
        val rares = (1..9).map { levelItem(Rarity.RARE, 3, acquiredAt = 200L + it) }
        val fewUncommon = (1..3).map { levelItem(Rarity.UNCOMMON, 3) }
        val all = commons + enhancedCommon + rares + fewUncommon

        val auto = Synthesis.autoFill(all, emptyList())
        assertEquals(commons.take(9), auto) // 일반이 희귀보다 먼저, 강화한 것은 뒤로, 오래된 것부터
        // 넣은 재료(희귀 1개)가 있으면 그 묶음에서 채운다
        assertEquals(rares.toSet(), Synthesis.autoFill(all, listOf(rares[4])).toSet())
        // 모자란 묶음은 있는 만큼만
        assertEquals(3, Synthesis.autoFill(all, listOf(fewUncommon[0])).size)
        assertTrue(Synthesis.autoFill(emptyList(), emptyList()).isEmpty())
    }

    @Test
    fun `합성 조건 검사와 결과 - 고른 종류·부위, 다음 등급, 재료 최고 레벨`() {
        val rares = (1..9).map { levelItem(Rarity.RARE, 20 + it) }
        assertNull(Synthesis.problem(rares))
        assertNotNull(Synthesis.problem(rares.drop(1))) // 8개
        assertNotNull(Synthesis.problem(rares.drop(1) + levelItem(Rarity.COMMON, 25))) // 등급 섞임
        assertNotNull(Synthesis.problem(rares.drop(1) + levelItem(Rarity.RARE, 10))) // 구간 섞임
        assertNotNull(Synthesis.problem(rares.drop(1) + levelItem(Rarity.RARE, 25, locked = true))) // 잠김
        assertNotNull(Synthesis.problem(rares.drop(1) + rares[1])) // 같은 아이템 두 번

        val bow = Synthesis.craft(rares, Random(1), templateId = "bow_arrow")!!
        assertEquals("bow_arrow", bow.templateId)
        assertEquals(Rarity.EPIC, bow.rarity)
        assertEquals(29, bow.level) // 같은 Lv.20 구간 안의 최고 레벨
        assertNull(bow.affix) // 무기에는 수식어 없음
        repeat(30) { seed ->
            val shoes = Synthesis.craft(rares, Random(seed), slot = EquipmentSlot.SHOES)!!
            assertEquals(EquipmentSlot.SHOES, shoes.template!!.slot)
            assertNotNull(shoes.affix)
        }
        assertEquals(ItemCatalog.all, Synthesis.resultCandidates(null, null))
        assertNull(Synthesis.craft(rares.drop(1), Random(1)))
    }
}
