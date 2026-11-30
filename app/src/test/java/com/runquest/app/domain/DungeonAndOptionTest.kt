package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class DungeonAndOptionTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = LocalDateTime.of(2026, 11, 25, 18, 0).atZone(zone).toInstant()
    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 11, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `관문 6개 - 누적 2_5·5·7_5·10·13·16km, 체력은 관문 길이 × 기준 전투력`() {
        assertEquals(listOf(2.5, 5.0, 7.5, 10.0, 13.0, 16.0), (1..6).map { Dungeons.cumulativeKm(it) })
        assertEquals(250, Dungeons.gateHp(Dungeons.gates[0], 100)) // 2.5km × Lv.1 기준 100
        assertEquals(100, Dungeons.rewardGold(Dungeons.gates[0], 1))
        assertEquals(150, Dungeons.rewardGold(Dungeons.gates[0], 11)) // × 1.5
        assertEquals(LocalDateTime.of(2026, 11, 26, 0, 0).atZone(zone).toInstant(), Dungeons.status(emptyList(), 1, now, zone).endsAt)
    }

    @Test
    fun `오늘 기록의 피해를 더해 1관문부터 순서대로 민다 - 어제 기록 제외, 기준 전투력은 오늘 첫 러닝 값`() {
        val runs = listOf(
            DungeonRunInput(at(24, 9), damage = 99_999, referencePower = 100), // 어제
            DungeonRunInput(at(25, 7), damage = 400, referencePower = 100),
            DungeonRunInput(at(25, 12), damage = 300, referencePower = 500), // 레벨이 올라도 오늘은 첫 값(100)
        )
        val s = Dungeons.status(runs, level = 30, now = now, zone = zone)
        assertEquals(100, s.referencePower)
        assertEquals(700, s.totalDamage) // 1관문 250 + 2관문 250 + 3관문에 200
        assertEquals(2, s.clearedCount)
        assertEquals("⭕⭕❌❌❌❌", s.marks)
        assertEquals(3, s.current!!.gate.number)
        assertEquals(200, s.current!!.damage)
        assertEquals(2, s.runCount)
        // 아직 달리지 않았으면 지금 레벨로 체력 계산
        assertEquals(Dungeons.referencePower(30), Dungeons.status(emptyList(), 30, now, zone).referencePower)
    }

    @Test
    fun `러닝으로 새로 돌파한 관문만 보상, 6관문은 장비`() {
        val earlier = listOf(DungeonRunInput(at(25, 7), damage = 400, referencePower = 100)) // 1관문 돌파
        val hit = Dungeons.hit(earlier, damage = 400, level = 1, now = now, zone = zone, random = Random(1))!!
        assertEquals(listOf(2, 3), hit.newlyCleared.map { it.number }) // 누적 800: 2관문(500)·3관문(750) 돌파
        assertEquals(1 + 2, hit.reward.stones)
        assertEquals(150 + 200, hit.reward.gold)
        assertTrue(hit.reward.items.isEmpty())
        assertEquals("⭕⭕⭕❌❌❌", hit.after.marks)
        assertEquals("⭕❌❌❌❌❌", hit.before.marks)

        val all = Dungeons.hit(emptyList(), damage = 10_000, level = 1, now = now, zone = zone, random = Random(1))!!
        assertTrue(all.after.allCleared)
        assertEquals(1 + 1 + 2 + 2 + 3 + 4, all.reward.stones)
        assertEquals(1, all.reward.items.size)
        assertTrue(all.reward.items.single().rarity.ordinal >= Rarity.RARE.ordinal)
        // 다 돌파한 뒤에는 보상 없음
        val after = listOf(DungeonRunInput(at(25, 7), 10_000, 100))
        assertTrue(Dungeons.hit(after, 500, 1, now, zone, Random(1))!!.newlyCleared.isEmpty())
        assertNull(Dungeons.hit(emptyList(), 0, 1, now, zone, Random(1)))
    }

    private fun item(rarity: Rarity = Rarity.RARE, level: Int = 13, option: ItemOption? = null) =
        Item(1, "broadsword", rarity, level, CharacterStats(10, 0, 2, 0), enhanceLevel = 1, option = option)

    @Test
    fun `추가 옵션 수치 범위와 비용`() {
        assertEquals(1..4, ItemOptions.range(Rarity.COMMON, 1))
        assertEquals(7..29, ItemOptions.range(Rarity.LEGENDARY, 13)) // 배율 4.5 × 1.6 = 7.2 → 7 ~ 28.8 → 29
        assertEquals(120, ItemOptions.goldCost(item())) // 희귀 강화 기본 비용
    }

    @Test
    fun `옵션 부여·옵션 변경·수치 변경`() {
        val random = Random(5)
        val plain = item()
        assertTrue(ItemOptions.allowed(plain, OptionAction.ADD))
        assertFalse(ItemOptions.allowed(plain, OptionAction.CHANGE_STAT))
        assertNull(ItemOptions.roll(plain, OptionAction.REROLL_VALUE, random))
        repeat(200) {
            val added = ItemOptions.roll(plain, OptionAction.ADD, random)!!
            assertTrue(added.value in ItemOptions.range(plain.rarity, plain.level))
        }
        val withOption = item(option = ItemOption(StatType.STRENGTH, 5))
        assertFalse(ItemOptions.allowed(withOption, OptionAction.ADD))
        repeat(50) {
            val changed = ItemOptions.roll(withOption, OptionAction.CHANGE_STAT, random)!!
            assertNotEquals(StatType.STRENGTH, changed.stat) // 다른 능력치로
            assertEquals(5, changed.value) // 수치는 그대로
            val rerolled = ItemOptions.roll(withOption, OptionAction.REROLL_VALUE, random)!!
            assertEquals(StatType.STRENGTH, rerolled.stat) // 능력치는 그대로
            assertTrue(rerolled.value in ItemOptions.range(Rarity.RARE, 13))
        }
        // 추가 옵션은 강화와 상관없이 최종 능력치에 더해진다
        assertEquals(Enhancement.apply(CharacterStats(10, 0, 2, 0), 1) + CharacterStats(5, 0, 0, 0), withOption.stats)
    }
}
