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
        assertEquals(LocalDateTime.of(2026, 11, 26, 0, 0).atZone(zone).toInstant(), Dungeons.nextOpen(now, zone))
    }

    @Test
    fun `오늘 거리는 오늘 끝난 러닝만 더한다`() {
        val runs = listOf(at(24, 23) to 9_000.0, at(25, 7) to 3_000.0, at(25, 12) to 1_500.0, at(25, 20) to 5_000.0) // 어제, 오늘 2번, 아직 안 온 시각
        assertEquals(4_500.0, Dungeons.todayMeters(runs, now, zone), 0.0)
    }

    @Test
    fun `전투 - 거리 × 전투력으로 1관문부터 순서대로 깎고 돌파한 관문 보상을 모두 준다`() {
        // Lv.1 기준 100: 관문 체력 250·250·250·250·300·300
        val b = Dungeons.battle(todayMeters = 7_000.0, combatPower = 100, level = 1, random = Random(1))
        assertEquals(700, b.damage)
        assertEquals(2, b.clearedCount)
        assertEquals("⭕⭕❌❌❌❌", b.marks)
        assertEquals(200, b.gates[2].damage) // 3관문에서 멈춤
        assertEquals(2.8f, b.filledSegments, 0.001f)
        assertEquals(1 + 1, b.reward.stones)
        assertEquals(100 + 150, b.reward.gold)
        assertTrue(b.reward.items.isEmpty())
        assertEquals(b.gates, Dungeons.preview(7_000.0, 100, 1)) // 예상과 같다

        val all = Dungeons.battle(16_000.0, 100, 1, Random(1))
        assertTrue(all.allCleared)
        assertEquals(1 + 1 + 2 + 2 + 3 + 4, all.reward.stones)
        assertTrue(all.reward.items.single().rarity.ordinal >= Rarity.RARE.ordinal)

        val none = Dungeons.battle(0.0, 100, 1, Random(1))
        assertEquals(0, none.clearedCount)
        assertEquals(0, none.reward.gold)
        assertFalse(none.allCleared)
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
