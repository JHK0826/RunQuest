package com.runquest.app.domain

import org.junit.Assert.assertEquals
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
        assertTrue(Raid.bossFor(week) != Raid.bossFor(Raid.weekKey(now.plusSeconds(7 * 86_400), zone)))
        assertEquals(6, Raid.bosses.map { it.id }.distinct().size)
        assertEquals("W2026-47", Raid.lastWeekKey(now, zone)) // 이번 주 W2026-48 의 지난주
        assertEquals(LocalDateTime.of(2026, 11, 30, 0, 0).atZone(zone).toInstant(), Raid.weekEnd(now, zone))
    }

    @Test
    fun `피해는 이번 주 총 거리 × 지금 전투력 - 지난주 기록 제외`() {
        assertEquals(1_250L, Raid.damage(2_500.0, 500))
        assertEquals(0L, Raid.damage(0.0, 500))
        val runs = listOf(RaidRunInput(at(20), 9_000.0), RaidRunInput(at(23), 3_000.0), RaidRunInput(at(24), 2_000.0))
        assertEquals(5_000.0, Raid.weekDistance(runs, now, zone), 0.0)
        assertEquals(2, Raid.weekRunCount(runs, now, zone))
        assertEquals(2_500L, Raid.weekDamage(runs, 500, now, zone)) // 5km × 500
        assertEquals(3_000L, Raid.weekDamage(runs, 600, now, zone)) // 전투력이 오르면 이번 주 피해도 오른다
        val hit = Raid.hit(runs, 1_000.0, 500, now, zone)!!
        assertEquals(6_000.0, hit.weekDistanceMeters, 0.0)
        assertEquals(3_000L, hit.weekDamage)
        assertEquals(Raid.bossFor(Raid.weekKey(now, zone)), hit.boss)
        assertNull(Raid.hit(runs, 0.0, 500, now, zone))
    }

    @Test
    fun `순위 보상 등급 - 1위, 2~3위, 4~10위, 상위 50퍼센트, 참여`() {
        assertEquals(RaidTier.CHAMPION, Raid.tier(1, 1, 10))
        assertEquals(RaidTier.TOP3, Raid.tier(3, 40, 10))
        assertEquals(RaidTier.TOP10, Raid.tier(10, 40, 10))
        assertEquals(RaidTier.UPPER_HALF, Raid.tier(20, 40, 10))
        assertEquals(RaidTier.UPPER_HALF, Raid.tier(11, 21, 10)) // 21명의 절반 올림 = 11
        assertEquals(RaidTier.PARTICIPANT, Raid.tier(21, 40, 10))
        assertNull(Raid.tier(1, 1, 0)) // 피해 없음
    }

    @Test
    fun `보상 - 골드 레벨 보정, 등급별 장비`() {
        assertEquals(2_000, Raid.rewardGold(RaidTier.CHAMPION, 1))
        assertEquals(450, Raid.rewardGold(RaidTier.PARTICIPANT, 11)) // 300 × 1.5
        val champion = Raid.reward(RaidTier.CHAMPION, 20, Random(1))
        assertEquals(Rarity.LEGENDARY, champion.item!!.rarity)
        assertEquals(20, champion.item!!.level)
        assertEquals(Rarity.UNCOMMON, Raid.reward(RaidTier.UPPER_HALF, 5, Random(1)).item!!.rarity)
        assertNull(Raid.reward(RaidTier.PARTICIPANT, 5, Random(1)).item)
    }
}
