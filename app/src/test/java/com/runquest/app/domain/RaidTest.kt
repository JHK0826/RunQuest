package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class RaidTest {
    private val zone = ZoneId.of("Asia/Seoul")
    /** 2026-11-25(수) 12:00 → 이번 주는 11-23(월) 0시부터 */
    private val now = LocalDateTime.of(2026, 11, 25, 12, 0).atZone(zone).toInstant()
    private fun at(day: Int, hour: Int = 9) = LocalDateTime.of(2026, 11, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `보스는 주마다 돌아가며 나오고 같은 주에는 같다`() {
        val week = Raid.weekKey(now, zone)
        assertEquals(Raid.bossFor(week), Raid.bossFor(Raid.weekKey(now.plusSeconds(86_400), zone)))
        val nextWeek = Raid.weekKey(now.plusSeconds(7 * 86_400), zone)
        assertTrue(Raid.bossFor(week) != Raid.bossFor(nextWeek))
        assertEquals(6, Raid.bosses.map { it.id }.distinct().size)
    }

    @Test
    fun `체력은 레벨 기준 전투력 × 보스 거리, 피해는 거리 × 전투력`() {
        val boss = Raid.bosses.first() // 12km
        assertEquals(100, Raid.referencePower(1))
        assertEquals(1_200, Raid.maxHp(boss, 1))
        assertEquals(12 * 460, Raid.maxHp(boss, 10))
        assertEquals(1_250, Raid.damage(2_500.0, 500))
        assertEquals(0, Raid.damage(0.0, 500))
        assertEquals(330, Raid.rewardGold(1))
    }

    @Test
    fun `이번 주 상태 - 지난주 기록은 빼고, 최대 체력은 이번 주 첫 공격 때 값`() {
        val runs = listOf(
            RaidRunInput(at(20), damage = 9_999, bossHp = 5_000, kill = true), // 지난주 (금)
            RaidRunInput(at(23), damage = 400, bossHp = 1_800, kill = false),
            RaidRunInput(at(24), damage = 300, bossHp = 2_400, kill = false), // 레벨이 올라 다르게 저장돼도 첫 값 사용
        )
        val s = Raid.status(runs, level = 30, now = now, zone = zone)
        assertEquals(1_800, s.maxHp)
        assertEquals(700, s.damage)
        assertEquals(1_100, s.hpLeft)
        assertEquals(2, s.runCount)
        assertFalse(s.defeated)
        assertEquals(LocalDateTime.of(2026, 11, 30, 0, 0).atZone(zone).toInstant(), s.endsAt)
        // 아직 싸우지 않았으면 지금 레벨로
        assertEquals(Raid.maxHp(s.boss, 30), Raid.status(emptyList(), 30, now, zone).maxHp)
    }

    @Test
    fun `처치하면 골드와 희귀 이상 장비, 처치한 주에는 더 싸우지 않는다`() {
        val earlier = listOf(RaidRunInput(at(23), damage = 1_700, bossHp = 1_800, kill = false))
        val small = Raid.hit(earlier, 50.0, 1_000, level = 1, now = now, zone = zone, random = Random(1))!!
        assertEquals(50, small.damage)
        assertFalse(small.killed)
        assertEquals(0, small.rewardGold)
        assertNull(small.rewardItem)

        val big = Raid.hit(earlier, 500.0, 1_000, level = 1, now = now, zone = zone, random = Random(1))!!
        assertTrue(big.killed)
        assertEquals(100, big.hpBefore)
        assertEquals(0, big.hpAfter)
        assertEquals(330, big.rewardGold)
        assertTrue(big.rewardItem!!.rarity.ordinal >= Rarity.RARE.ordinal)

        val afterKill = earlier + RaidRunInput(at(24), 500, 1_800, kill = true)
        assertTrue(Raid.status(afterKill, 1, now, zone).defeated)
        assertNull(Raid.hit(afterKill, 5_000.0, 1_000, 1, now, zone, Random(1)))
        assertNull(Raid.hit(emptyList(), 0.0, 1_000, 1, now, zone, Random(1))) // 거리 0
    }

    @Test
    fun `처치 보상 장비 등급 분포 - 희귀 10 영웅 4 전설 1`() {
        val random = Random(42)
        val counts = (1..30_000).map { Raid.rewardItem(10, random).rarity }.groupBy { it }.mapValues { it.value.size }
        assertEquals(setOf(Rarity.RARE, Rarity.EPIC, Rarity.LEGENDARY), counts.keys)
        assertEquals(10.0 / 15, counts.getValue(Rarity.RARE) / 30_000.0, 0.02)
        assertEquals(1.0 / 15, counts.getValue(Rarity.LEGENDARY) / 30_000.0, 0.01)
        assertNotNull(Raid.rewardItem(10, random).template)
    }
}
