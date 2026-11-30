package com.runquest.app.domain

import com.runquest.app.domain.model.RunSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class QuestAndRewardTest {
    private val zone = ZoneId.of("Asia/Seoul")

    private fun at(y: Int, mo: Int, d: Int, h: Int = 8) =
        LocalDateTime.of(y, mo, d, h, 0).atZone(zone).toInstant()

    private fun run(id: Long, y: Int, mo: Int, d: Int, meters: Double, minutes: Int, xp: Int = 0, kcal: Double = 0.0): RunSummary {
        val start = at(y, mo, d).toEpochMilli()
        return RunSummary(id, start, start + minutes * 60_000L, meters, minutes * 60_000L, xp, kcal)
    }

    private fun quest(id: String) = QuestCatalog.all.first { it.id == id }

    @Test
    fun `기간 키`() {
        val mon = at(2026, 11, 23) // 2026-11-23 은 월요일
        assertEquals("D2026-11-23", QuestEngine.periodKey(QuestPeriod.DAILY, mon, zone))
        assertEquals("W2026-48", QuestEngine.periodKey(QuestPeriod.WEEKLY, mon, zone))
        assertEquals("W2026-48", QuestEngine.periodKey(QuestPeriod.WEEKLY, at(2026, 11, 29, 23), zone))
    }

    @Test
    fun `일일 퀘스트는 오늘 기록만 집계`() {
        val runs = listOf(run(1, 2026, 11, 22, 5_000.0, 30), run(2, 2026, 11, 23, 600.0, 4))
        val p = QuestEngine.progress(quest("daily_warmup"), runs, at(2026, 11, 23, 12), zone)
        assertEquals(600.0, p.current, 0.0)
        assertFalse(p.completed)
    }

    @Test
    fun `주간 퀘스트는 월요일부터 집계`() {
        val runs = listOf(
            run(1, 2026, 11, 22, 900.0, 6), // 지난 주 일요일 — 제외
            run(2, 2026, 11, 23, 800.0, 5),
            run(3, 2026, 11, 25, 700.0, 5),
            run(4, 2026, 11, 26, 300.0, 3), // 500m 미만 — 횟수 제외
        )
        val p = QuestEngine.progress(quest("weekly_3runs"), runs, at(2026, 11, 27), zone)
        assertEquals(2.0, p.current, 0.0)
    }

    @Test
    fun `페이스 퀘스트`() {
        val fast = listOf(run(1, 2026, 11, 23, 2_000.0, 12)) // 6'00"
        val slow = listOf(run(1, 2026, 11, 23, 2_000.0, 16)) // 8'00"
        val q = quest("daily_speed")
        assertTrue(QuestEngine.progress(q, fast, at(2026, 11, 23, 12), zone).completed)
        assertFalse(QuestEngine.progress(q, slow, at(2026, 11, 23, 12), zone).completed)
    }

    @Test
    fun `연속 일수`() {
        val runs = listOf(
            run(1, 2026, 11, 1, 1.0, 1), run(2, 2026, 11, 2, 1.0, 1), run(3, 2026, 11, 2, 1.0, 1),
            run(4, 2026, 11, 3, 1.0, 1), run(5, 2026, 11, 5, 1.0, 1),
        )
        assertEquals(3, PlayerRecords.longestStreak(runs, zone))
    }

    @Test
    fun `러닝 종료 보상 - 퀘스트 완료 레벨업 업적`() {
        val now = at(2026, 11, 23, 9)
        val newRun = run(1, 2026, 11, 23, 2_000.0, 11) // 2km, 5'30" → ×1.3 → 260 XP
        val runXp = ExperienceCalculator.calculate(newRun.distanceMeters, newRun.activeMillis)
        val outcome = RewardCalculator.compute(
            runXp = runXp,
            totalXpBefore = 0,
            allRuns = listOf(newRun),
            completedQuestKeys = emptySet(),
            unlockedAchievements = emptySet(),
            now = now,
            zone = zone,
        )
        assertEquals(260, outcome.runXp.totalXp)
        // 워밍업(30) + 스피드(50). 15분 미만이므로 daily_15min 은 미완료
        assertEquals(setOf("daily_warmup", "daily_speed"), outcome.completedQuests.map { it.id }.toSet())
        assertEquals(80, outcome.questXp)
        assertEquals(340, outcome.totalXpAfter)
        assertEquals(1, outcome.levelBefore)
        assertEquals(3, outcome.levelAfter) // 250 ≤ 340 < 450
        assertTrue(outcome.leveledUp)
        assertEquals(setOf("first_run", "pace_6"), outcome.newAchievements.map { it.id }.toSet())
    }

    @Test
    fun `같은 기간에 이미 받은 퀘스트 보상은 중복 지급하지 않음`() {
        val now = at(2026, 11, 23, 9)
        val runs = listOf(run(1, 2026, 11, 23, 1_500.0, 12), run(2, 2026, 11, 23, 1_000.0, 9))
        val outcome = RewardCalculator.compute(
            runXp = ExperienceCalculator.calculate(1_000.0, 9 * 60_000L),
            totalXpBefore = 500,
            allRuns = runs,
            completedQuestKeys = setOf("daily_warmup" to "D2026-11-23"),
            unlockedAchievements = setOf("first_run"),
            now = now,
            zone = zone,
        )
        assertFalse(outcome.completedQuests.any { it.id == "daily_warmup" })
        // 누적 21분 → daily_15min 새로 완료
        assertTrue(outcome.completedQuests.any { it.id == "daily_15min" })
        assertFalse(outcome.newAchievements.any { it.id == "first_run" })
    }

    @Test
    fun `직업별 능력치 성장과 세부 스테이터스`() {
        // 기본 4, 레벨마다 주 스탯 +3 · 부 스탯 +1 · 지구력 +1
        assertEquals(CharacterStats(strength = 64, endurance = 24, agility = 24, willpower = 4, intelligence = 4),
            ClassGrowth.baseStats(CharacterClass.KNIGHT, 20))
        assertEquals(CharacterStats(strength = 4, endurance = 5, agility = 4, willpower = 5, intelligence = 7),
            ClassGrowth.baseStats(CharacterClass.MAGE, 1))
        assertEquals(CharacterStats(strength = 24, endurance = 24, agility = 64, willpower = 4, intelligence = 4),
            ClassGrowth.baseStats(CharacterClass.ROGUE, 20))
        // 기사 Lv.20: 공격력 64×4+24, 방어력 (24×2+64)×1.25(철벽), 체력 100+240+400
        val knight = Combat.compute(CharacterClass.KNIGHT, 20, ClassGrowth.baseStats(CharacterClass.KNIGHT, 20))
        assertEquals(280, knight.attack)
        assertEquals(140, knight.defense)
        assertEquals(740, knight.health)
        assertEquals(0.048, knight.critRate, 1e-9)
        assertEquals(1.82, knight.critDamage, 1e-9)
        assertEquals(645, knight.combatPower) // 280×1.03936 + 140×2 + 74
        // 패시브: 궁수 치명타 확률 +10%p, 전사 공격력 +15%, 사제 체력 +30%
        val archer = Combat.compute(CharacterClass.ARCHER, 20, ClassGrowth.baseStats(CharacterClass.ARCHER, 20))
        assertEquals(0.128 + 0.10, archer.critRate, 1e-9)
        assertEquals(322, Combat.compute(CharacterClass.WARRIOR, 20, ClassGrowth.baseStats(CharacterClass.WARRIOR, 20)).attack)
        assertEquals(962, Combat.compute(CharacterClass.PRIEST, 20, ClassGrowth.baseStats(CharacterClass.PRIEST, 20)).health)
        // 치명타 확률 상한 50% (+패시브), 장비가 공격력을 올린다
        assertEquals(0.5, Combat.compute(CharacterClass.ROGUE, 99, CharacterStats(0, 0, 900, 0)).critRate, 1e-9)
        val weapon = CharacterStats(strength = 10, endurance = 0, agility = 0, willpower = 0)
        assertEquals(320, Combat.compute(CharacterClass.KNIGHT, 20, ClassGrowth.baseStats(CharacterClass.KNIGHT, 20) + weapon).attack)
    }

    @Test
    fun `칼로리 퀘스트는 기간 내 소모량을 합산`() {
        val runs = listOf(
            run(1, 2026, 11, 22, 3_000.0, 20, kcal = 300.0), // 지난 주 일요일 — 오늘·이번 주 제외
            run(2, 2026, 11, 23, 1_000.0, 7, kcal = 120.0),
            run(3, 2026, 11, 24, 1_000.0, 7, kcal = 90.0),
        )
        val now = at(2026, 11, 24, 12)
        val daily = QuestEngine.progress(quest("daily_200kcal"), runs, now, zone)
        assertEquals(90.0, daily.current, 0.0)
        assertFalse(daily.completed)
        val weekly = QuestEngine.progress(quest("weekly_1200kcal"), runs, now, zone)
        assertEquals(210.0, weekly.current, 0.0)
    }

    @Test
    fun `칼로리 업적과 보상 결과`() {
        val now = at(2026, 11, 23, 9)
        val newRun = run(1, 2026, 11, 23, 6_000.0, 40, kcal = 520.0)
        val outcome = RewardCalculator.compute(
            runXp = ExperienceCalculator.calculate(newRun.distanceMeters, newRun.activeMillis),
            totalXpBefore = 0,
            allRuns = listOf(newRun),
            completedQuestKeys = emptySet(),
            unlockedAchievements = emptySet(),
            now = now,
            zone = zone,
            caloriesKcal = 520.0,
        )
        assertEquals(520.0, outcome.caloriesKcal!!, 0.0)
        assertTrue(outcome.completedQuests.any { it.id == "daily_200kcal" })
        assertTrue(outcome.newAchievements.any { it.id == "kcal_single_500" })
        assertFalse(outcome.newAchievements.any { it.id == "kcal_total_10k" })
    }

    @Test
    fun `보상 결과에 전리품 전달`() {
        val newRun = run(1, 2026, 11, 23, 1_000.0, 7)
        val drops = listOf(
            Drop.Gold(15),
            Drop.NewItem("gloves", Rarity.RARE, 12, CharacterStats(4, 0, 4, 0)),
            Drop.Gold(20),
        )
        val outcome = RewardCalculator.compute(
            runXp = ExperienceCalculator.calculate(newRun.distanceMeters, newRun.activeMillis),
            totalXpBefore = 0,
            allRuns = listOf(newRun),
            completedQuestKeys = emptySet(),
            unlockedAchievements = emptySet(),
            now = at(2026, 11, 23, 9),
            zone = zone,
            drops = drops,
        )
        assertEquals(35, outcome.goldEarned)
        assertEquals(1, outcome.itemsFound.size)
        assertEquals("희귀 가죽 장갑", outcome.itemsFound[0].displayName)
    }
}

