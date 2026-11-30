package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperienceTest {

    @Test
    fun `페이스 구간별 배율`() {
        assertEquals(2.0, ExperienceCalculator.bandFor(250.0).multiplier, 0.0)
        assertEquals(1.6, ExperienceCalculator.bandFor(300.0).multiplier, 0.0)
        assertEquals(1.3, ExperienceCalculator.bandFor(330.0).multiplier, 0.0) // 경계값은 다음 구간
        assertEquals(1.0, ExperienceCalculator.bandFor(480.0).multiplier, 0.0)
        assertEquals(0.5, ExperienceCalculator.bandFor(700.0).multiplier, 0.0)
        assertEquals(0.5, ExperienceCalculator.bandFor(null).multiplier, 0.0)
    }

    @Test
    fun `5km 를 30분에 달리면 6분 페이스로 650 XP`() {
        val xp = ExperienceCalculator.calculate(5_000.0, 30 * 60_000L)
        assertEquals(360.0, xp.paceSecPerKm!!, 1e-6)
        assertEquals(500, xp.baseXp)
        assertEquals(650, xp.totalXp)
    }

    @Test
    fun `거리가 0 이면 경험치 0`() {
        assertEquals(0, ExperienceCalculator.calculate(0.0, 60_000).totalXp)
    }

    @Test
    fun `레벨 누적 경험치 표`() {
        assertEquals(0, LevelSystem.totalXpForLevel(1))
        assertEquals(100, LevelSystem.totalXpForLevel(2))
        assertEquals(250, LevelSystem.totalXpForLevel(3))
        assertEquals(450, LevelSystem.totalXpForLevel(4))
    }

    @Test
    fun `경험치로 레벨 계산`() {
        assertEquals(LevelInfo(1, 0, 100), LevelSystem.levelInfo(0))
        assertEquals(LevelInfo(1, 99, 100), LevelSystem.levelInfo(99))
        assertEquals(LevelInfo(2, 0, 150), LevelSystem.levelInfo(100))
        assertEquals(LevelInfo(3, 50, 200), LevelSystem.levelInfo(300))
    }

    @Test
    fun `최대 레벨`() {
        val info = LevelSystem.levelInfo(Long.MAX_VALUE / 2)
        assertEquals(LevelSystem.MAX_LEVEL, info.level)
        assertTrue(info.isMaxLevel)
    }

    @Test
    fun `칭호`() {
        // 칭호 = 단계 + 직업
        assertEquals("견습 기사", LevelSystem.tierFor(1).title(CharacterClass.KNIGHT))
        assertEquals("초보 궁수", LevelSystem.tierFor(5).title(CharacterClass.ARCHER))
        assertEquals("전설의 마법사", LevelSystem.tierFor(99).title(CharacterClass.MAGE))
        // 단계 번호(캐릭터 그림 선택)와 다음 칭호
        assertEquals(listOf(0, 0, 1, 1, 2, 4, 5, 5), listOf(1, 4, 5, 9, 10, 49, 50, 99).map(LevelSystem::tierIndex))
        assertEquals("초보", LevelSystem.nextTier(1)?.rank)
        assertEquals("전설의", LevelSystem.nextTier(49)?.rank)
        assertEquals(null, LevelSystem.nextTier(50))
    }

    @Test
    fun `포맷터`() {
        assertEquals("1.23", Formatters.km(1234.5))
        assertEquals("02:05", Formatters.duration(125_000))
        assertEquals("1:02:03", Formatters.duration(3_723_000))
        assertEquals("5'30\"", Formatters.pace(330.0))
        assertEquals("-'--\"", Formatters.pace(null))
    }

    @Test
    fun `하버사인 거리`() {
        // 서울시청 → 광화문 약 1.06km 수준이 아닌, 위도 0.01도 ≈ 1112m
        assertEquals(1112.0, GeoUtils.distanceMeters(37.0, 127.0, 37.01, 127.0), 1.0)
    }
}
