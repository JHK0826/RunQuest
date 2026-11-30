package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class DungeonAndOptionTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = LocalDateTime.of(2026, 11, 25, 18, 0).atZone(zone).toInstant()
    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 11, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `던전은 날마다 돌아가며 열리고 체력은 던전 거리 × 기준 전투력`() {
        val today = LocalDate.of(2026, 11, 25)
        assertNotEquals(Dungeons.forDay(today), Dungeons.forDay(today.plusDays(1)))
        assertEquals(Dungeons.forDay(today), Dungeons.forDay(today.plusDays(Dungeons.all.size.toLong())))
        val goblin = Dungeons.all.first() // 3km
        assertEquals(300, Dungeons.maxHp(goblin, 1)) // 3 × 100
        assertEquals(110, Dungeons.rewardGold(1))
        assertEquals(LocalDateTime.of(2026, 11, 26, 0, 0).atZone(zone).toInstant(), Dungeons.status(emptyList(), 1, now, zone).endsAt)
    }

    @Test
    fun `오늘 상태 - 어제 기록·던전과 싸우지 않은 러닝 제외, 체력은 오늘 첫 공격 때 값`() {
        val runs = listOf(
            DungeonRunInput(at(24, 9), damage = 9_999, bossHp = 500, clear = true), // 어제
            DungeonRunInput(at(25, 7), damage = 200, bossHp = 600, clear = false),
            DungeonRunInput(at(25, 12), damage = 150, bossHp = 900, clear = false), // 레벨이 올라도 첫 값
            DungeonRunInput(at(25, 13), damage = 999, bossHp = 0, clear = false), // 던전과 싸우지 않음
        )
        val s = Dungeons.status(runs, level = 20, now = now, zone = zone)
        assertEquals(600, s.maxHp)
        assertEquals(350, s.damage)
        assertEquals(250, s.hpLeft)
        assertEquals(2, s.runCount)
        assertFalse(s.cleared)
    }

    @Test
    fun `클리어하면 부여석과 골드, 클리어한 날은 더 싸우지 않는다`() {
        val earlier = listOf(DungeonRunInput(at(25, 7), damage = 250, bossHp = 300, clear = false))
        val small = Dungeons.hit(earlier, 20, level = 1, now = now, zone = zone)!!
        assertFalse(small.cleared)
        assertEquals(0, small.rewardStones)
        val big = Dungeons.hit(earlier, 80, level = 1, now = now, zone = zone)!!
        assertTrue(big.cleared)
        assertEquals(50, big.hpBefore)
        assertEquals(big.dungeon.stones, big.rewardStones)
        assertEquals(110, big.rewardGold)
        val afterClear = earlier + DungeonRunInput(at(25, 8), 80, 300, clear = true)
        assertNull(Dungeons.hit(afterClear, 500, 1, now, zone))
        assertNull(Dungeons.hit(emptyList(), 0, 1, now, zone))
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
