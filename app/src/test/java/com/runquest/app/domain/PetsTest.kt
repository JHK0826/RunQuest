package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 펫 능력치·알 부화·펫 합성·동행 펫 전투력 */
class PetsTest {

    private fun pet(
        id: Long,
        species: PetSpecies = PetSpecies.WIND_FOX,
        rarity: Rarity = Rarity.COMMON,
        level: Int = 1,
        enhance: Int = 0,
        companion: Boolean = false,
        acquiredAt: Long = id,
    ) = Pet(id, species, rarity, level, enhance, companion, acquiredAt)

    @Test
    fun `펫 능력치는 종 기본값 x 등급 배율 x 레벨 보정 x 강화`() {
        assertEquals(CharacterStats(5, 1, 0, 0, 0), pet(1, PetSpecies.ROCK_BEAR).stats)
        // 희귀 ×2.0
        assertEquals(CharacterStats(10, 2, 0, 0, 0), pet(1, PetSpecies.ROCK_BEAR, Rarity.RARE).stats)
        // Lv.21 → ×(1 + 0.05 × 20) = ×2.0
        assertEquals(CharacterStats(10, 2, 0, 0, 0), pet(1, PetSpecies.ROCK_BEAR, level = 21).stats)
        // 강화 +5 → ×1.5 (반올림)
        assertEquals(CharacterStats(15, 3, 0, 0, 0), pet(1, PetSpecies.ROCK_BEAR, Rarity.RARE, enhance = 5).stats)
        // 전설 Lv.40: 5 × 4.5 × 2.95 = 66.4 → 66, 1 × 4.5 × 2.95 = 13.3 → 13
        assertEquals(CharacterStats(0, 0, 0, 13, 66), pet(1, PetSpecies.STAR_OWL, Rarity.LEGENDARY, level = 40).stats)
    }

    @Test
    fun `종마다 주로 올려 주는 능력치가 다르고 구름토끼는 고르게 올린다`() {
        val mains = PetSpecies.entries.mapNotNull { it.mainStat }
        assertEquals("주 능력치가 겹치지 않아야 한다", mains.size, mains.distinct().size)
        assertEquals(StatType.entries.toSet(), mains.toSet())
        for (species in PetSpecies.entries) {
            val stats = pet(1, species, Rarity.EPIC, level = 10).stats
            val main = species.mainStat
            if (main == null) {
                assertEquals("균형", species.mainLabel)
                assertEquals(1, StatType.entries.map { stats[it] }.distinct().size)
            } else {
                assertEquals(species.label, StatType.entries.maxBy { stats[it] }, main)
            }
        }
    }

    @Test
    fun `알은 등급별 거리를 달리면 부화한다`() {
        assertEquals(listOf(2_000.0, 3_000.0, 5_000.0, 7_000.0, 10_000.0), Rarity.entries.map(EggRules::hatchMeters))
        val egg = Egg(1, Rarity.UNCOMMON, progressMeters = 1_000.0)
        assertEquals(2_000.0, egg.remainingMeters, 0.0)
        assertEquals(1.0 / 3, egg.progress, 1e-9)

        val result = Hatchery.advance(listOf(egg, Egg(2, Rarity.COMMON, 500.0), Egg(3, Rarity.LEGENDARY)), 2_000.0)
        assertEquals(listOf(1L, 2L), result.hatching.map { it.id }) // 3,000 ≥ 3,000 / 2,500 ≥ 2,000
        assertEquals(listOf(3L), result.growing.map { it.id })
        assertEquals(2_000.0, result.growing.single().progressMeters, 0.0)
    }

    @Test
    fun `부화하면 무작위 종, 알 등급, 지금 레벨의 펫이 나온다`() {
        val random = Random(7)
        val pets = (1..600).map { Hatchery.hatch(Egg(it.toLong(), Rarity.RARE), level = 12, random = random, now = 99L) }
        assertEquals(PetSpecies.entries.toSet(), pets.map { it.species }.toSet())
        assertTrue(pets.all { it.rarity == Rarity.RARE && it.level == 12 && it.enhanceLevel == 0 && !it.companion && it.acquiredAt == 99L })
        // 6종이 고르게 (각 100 ± 40)
        pets.groupBy { it.species }.values.forEach { assertTrue("${it.size}", it.size in 60..140) }
    }

    @Test
    fun `알 등급은 50 30 14 5 1 비율로 나온다`() {
        val random = Random(11)
        val n = 100_000
        val counts = (1..n).map { EggRules.rollRarity(random) }.groupBy { it }.mapValues { it.value.size }
        for (rarity in Rarity.entries) {
            val share = (counts[rarity] ?: 0) * 100.0 / n
            assertEquals(rarity.name, EggRules.weight(rarity).toDouble(), share, 0.6)
        }
    }

    @Test
    fun `합성 조건 - 같은 등급 3마리, 동행·전설 제외`() {
        val a = pet(1); val b = pet(2); val c = pet(3)
        assertNull(PetSynthesis.problem(listOf(a, b, c)))
        assertEquals("펫 3마리를 넣어 주세요.", PetSynthesis.problem(listOf(a, b)))
        assertEquals("펫 3마리를 넣어 주세요.", PetSynthesis.problem(listOf(a, b, b)))
        assertEquals("동행 중인 펫은 재료로 쓸 수 없어요.", PetSynthesis.problem(listOf(a, b, c.copy(companion = true))))
        assertEquals("같은 등급끼리만 합성할 수 있어요.", PetSynthesis.problem(listOf(a, b, c.copy(rarity = Rarity.RARE))))
        val legend = (1L..3L).map { pet(it, rarity = Rarity.LEGENDARY) }
        assertEquals("전설 펫은 더 합성할 수 없어요.", PetSynthesis.problem(legend))
        assertNull(PetSynthesis.craft(legend, Random(1)))
    }

    @Test
    fun `합성 결과 - 다음 등급, 재료 중 최고 레벨, 강화 0, 고른 종`() {
        val materials = listOf(
            pet(1, PetSpecies.ROCK_BEAR, level = 3, enhance = 4),
            pet(2, PetSpecies.WIND_FOX, level = 9),
            pet(3, PetSpecies.WIND_FOX, level = 5),
        )
        assertEquals(listOf(PetSpecies.ROCK_BEAR, PetSpecies.WIND_FOX), PetSynthesis.speciesChoices(materials))
        val crafted = PetSynthesis.craft(materials, Random(1), species = PetSpecies.ROCK_BEAR, now = 5L)!!
        assertEquals(Pet(0, PetSpecies.ROCK_BEAR, Rarity.UNCOMMON, level = 9, enhanceLevel = 0, companion = false, acquiredAt = 5L), crafted)
        // 재료에 없는 종은 고를 수 없다
        assertNull(PetSynthesis.craft(materials, Random(1), species = PetSpecies.STAR_OWL))
        // 고르지 않으면 6종 중 무작위
        val random = Random(3)
        val species = (1..300).mapNotNull { PetSynthesis.craft(materials, random)?.species }.toSet()
        assertEquals(PetSpecies.entries.toSet(), species)
    }

    @Test
    fun `자동 넣기는 고른 펫을 두고 강화가 낮고 오래된 순으로 채운다`() {
        val pets = listOf(
            pet(1, enhance = 2, acquiredAt = 1),
            pet(2, acquiredAt = 5),
            pet(3, acquiredAt = 3),
            pet(4, companion = true, acquiredAt = 0),
            pet(5, rarity = Rarity.RARE, acquiredAt = 0),
            pet(6, acquiredAt = 9),
        )
        assertEquals(listOf(3L, 2L, 6L), PetSynthesis.autoFill(pets, Rarity.COMMON).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), PetSynthesis.autoFill(pets, Rarity.COMMON, chosen = listOf(pets[0])).map { it.id })
        val groups = PetSynthesis.groups(pets)
        assertEquals(Rarity.entries - Rarity.LEGENDARY, groups.map { it.rarity })
        assertTrue(groups.first { it.rarity == Rarity.COMMON }.canSynthesize)
        assertEquals(4, groups.first { it.rarity == Rarity.COMMON }.candidates.size) // 동행 제외
        assertEquals(Rarity.EPIC, groups.first { it.rarity == Rarity.RARE }.result)
    }

    @Test
    fun `펫 강화는 장비와 같은 규칙`() {
        val p = pet(1, rarity = Rarity.RARE, enhance = 3)
        assertEquals(Enhancement.cost(Rarity.RARE, 3), p.enhanceCost)
        assertEquals(0.9, p.enhanceSuccessRate, 1e-9)
        assertEquals(EnhanceResult.MAX_LEVEL, Enhancement.roll(Enhancement.MAX_LEVEL, Random(1)))
        assertEquals(EnhanceResult.SUCCESS, Enhancement.roll(0, Random(1))) // +1 은 100%
        assertTrue(pet(1, enhance = 10).isMaxEnhanced)
        assertEquals("희귀 바람여우 +3", p.displayName)
        assertEquals("일반 바람여우", pet(2).displayName)
    }

    @Test
    fun `동행 펫 능력치는 캐릭터 전투력에 더해진다`() {
        val companion = pet(1, PetSpecies.ROCK_BEAR, Rarity.EPIC, level = 10, companion = true)
        val items = emptyList<Item>()
        val without = Loadout.combatPower(CharacterClass.WARRIOR, 10, items)
        val with = Loadout.combatPower(CharacterClass.WARRIOR, 10, items, companion)
        assertTrue("$without → $with", with > without)
        assertEquals(
            Combat.compute(CharacterClass.WARRIOR, 10, ClassGrowth.baseStats(CharacterClass.WARRIOR, 10) + companion.stats).combatPower,
            with,
        )
        // 인벤토리 계산도 같은 전투력
        assertEquals(with, InventoryCalculator(CharacterClass.WARRIOR, 10, items, extra = companion.stats).currentPower)
        assertEquals(companion.stats, PetStats.companionBonus(listOf(pet(2), companion)))
        assertEquals(CharacterStats.ZERO, PetStats.companionBonus(listOf(pet(2))))
    }

    @Test
    fun `펫 종 이름으로 다시 찾는다`() {
        PetSpecies.entries.forEach { assertEquals(it, PetSpecies.fromName(it.name)) }
        assertNull(PetSpecies.fromName("DRAGON"))
        assertNotNull(StopKind.fromName("PARK"))
    }
}
