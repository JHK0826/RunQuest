package com.runquest.app.domain

import com.runquest.app.domain.social.RankingEntry
import com.runquest.app.domain.social.RankingHero
import com.runquest.app.domain.social.RankingKind
import com.runquest.app.domain.social.RankingRun
import com.runquest.app.domain.social.Rankings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class RankingsTest {
    private val zone = ZoneId.of("Asia/Seoul")
    /** 2026-12-02(수) 18:00 */
    private val now = LocalDateTime.of(2026, 12, 2, 18, 0).atZone(zone).toInstant()
    private fun at(month: Int, day: Int, hour: Int = 9) = LocalDateTime.of(2026, month, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `보드 키 - 기간과 직업`() {
        assertEquals("dist_D2026-12-02_ARCHER", Rankings.boardKey(RankingKind.DAILY_DISTANCE, CharacterClass.ARCHER, now, zone))
        assertEquals("dist_W2026-49_ALL", Rankings.boardKey(RankingKind.WEEKLY_DISTANCE, null, now, zone))
        assertEquals("dist_M2026-12_MAGE", Rankings.boardKey(RankingKind.MONTHLY_DISTANCE, CharacterClass.MAGE, now, zone))
        assertEquals("power_ALL", Rankings.boardKey(RankingKind.COMBAT_POWER, null, now, zone))
        assertEquals("level_PRIEST", Rankings.boardKey(RankingKind.LEVEL, CharacterClass.PRIEST, now, zone))
        assertNull(Rankings.periodKey(RankingKind.LEVEL, now, zone))
        // 지금 기간의 보드: 거리 3종은 기간마다 다르고, 전투력·레벨은 하나씩 → (3 + 2) × (전체 + 6직업) = 35
        assertEquals(35, Rankings.allBoardKeys(now, zone).size)
    }

    @Test
    fun `올릴 값 - 거리는 기간·직업별 합계, 전투력·레벨은 최고값, 캐릭터 없는 직업은 건드리지 않음`() {
        val heroes = listOf(RankingHero(CharacterClass.ARCHER, 13, 544), RankingHero(CharacterClass.MAGE, 5, 300), RankingHero(CharacterClass.ARCHER, 20, 500))
        val runs = listOf(
            RankingRun(CharacterClass.ARCHER, at(12, 2), 5_000.0), // 오늘
            RankingRun(CharacterClass.MAGE, at(12, 1), 3_000.0), // 이번 주(월)
            RankingRun(CharacterClass.ARCHER, at(11, 28), 7_000.0), // 지난주 토 (11월)
            RankingRun(null, at(12, 2), 1_000.0), // 캐릭터를 알 수 없는 러닝은 전체에만
        )
        val up = Rankings.uploads(heroes, runs, now, zone).associateBy { it.boardKey }
        assertEquals(6_000.0, up.getValue("dist_D2026-12-02_ALL").value!!, 0.0)
        assertEquals(5_000.0, up.getValue("dist_D2026-12-02_ARCHER").value!!, 0.0)
        assertNull(up.getValue("dist_D2026-12-02_MAGE").value) // 오늘 마법사 기록 없음 → 지운다
        assertEquals(9_000.0, up.getValue("dist_W2026-49_ALL").value!!, 0.0)
        assertEquals(9_000.0, up.getValue("dist_M2026-12_ALL").value!!, 0.0) // 11월 기록 제외
        assertEquals(544.0, up.getValue("power_ARCHER").value!!, 0.0) // 궁수 중 최고 전투력
        assertEquals(20.0, up.getValue("level_ARCHER").value!!, 0.0) // 궁수 중 최고 레벨
        assertEquals(20, up.getValue("power_ALL").level)
        assertEquals("ARCHER", up.getValue("power_ALL").characterClass)
        assertTrue(up.keys.none { it.endsWith("_KNIGHT") }) // 기사 캐릭터 없음
        assertEquals(5 * 3, up.size) // 전체 + 궁수 + 마법사
        assertTrue(Rankings.uploads(emptyList(), runs, now, zone).isEmpty())
    }

    @Test
    fun clearedBoardsAfterHeroReset() {
        // 기사를 초기화했고 다른 기사가 없음 → 기사 보드 5종만
        val knight = Rankings.clearedBoardKeys(CharacterClass.KNIGHT, listOf(CharacterClass.ARCHER), now, zone)
        assertEquals(
            listOf("dist_M2026-12_KNIGHT", "dist_W2026-49_KNIGHT", "dist_D2026-12-02_KNIGHT", "power_KNIGHT", "level_KNIGHT"),
            knight,
        )
        // 같은 직업 캐릭터가 아직 남아 있으면(예전 버전의 중복) 지우지 않는다
        assertTrue(Rankings.clearedBoardKeys(CharacterClass.KNIGHT, listOf(CharacterClass.KNIGHT), now, zone).isEmpty())
        // 마지막 캐릭터였으면 그 직업과 전체 보드
        val last = Rankings.clearedBoardKeys(CharacterClass.MAGE, emptyList(), now, zone)
        assertEquals(10, last.size)
        assertTrue(last.all { it.endsWith("_MAGE") || it.endsWith("_ALL") })
    }

    @Test
    fun `순위 - 값 내림차순, 같은 값은 같은 순위`() {
        val e = listOf(
            RankingEntry("a", "A", 1, 100.0, updatedAt = 3),
            RankingEntry("b", "B", 1, 300.0, updatedAt = 1),
            RankingEntry("c", "C", 1, 100.0, updatedAt = 2),
            RankingEntry("d", "D", 1, 50.0),
        )
        val r = Rankings.rank(e)
        assertEquals(listOf("b", "c", "a", "d"), r.map { it.entry.uid })
        assertEquals(listOf(1, 2, 2, 4), r.map { it.rank })
    }
}
