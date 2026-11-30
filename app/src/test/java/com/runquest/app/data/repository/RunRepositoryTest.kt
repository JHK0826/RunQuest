package com.runquest.app.data.repository

import com.runquest.app.domain.Dungeons
import org.junit.Assert.assertFalse
import com.runquest.app.domain.Raid
import com.runquest.app.domain.Combat
import com.runquest.app.domain.ClassGrowth
import org.junit.Assert.assertNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.domain.BodyProfile
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.Drop
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.RecordKind
import com.runquest.app.domain.Sex
import com.runquest.app.domain.Split
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class RunRepositoryTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private lateinit var db: AppDatabase
    private lateinit var cloud: RecordingCloudSync
    private lateinit var repo: RunRepository

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        cloud = RecordingCloudSync()
        repo = RunRepository(db, cloud) { zone }
        kotlinx.coroutines.runBlocking { db.addHero() }
    }

    @After
    fun tearDown() = db.close()

    private fun completedRun(): CompletedRun {
        val end = LocalDateTime.of(2026, 11, 23, 9, 0).atZone(zone).toInstant().toEpochMilli()
        return CompletedRun(
            startedAt = end - 11 * 60_000L,
            endedAt = end,
            distanceMeters = 2_000.0,
            activeMillis = 11 * 60_000L, // 5'30" → ×1.3 → 260 XP
            segments = listOf(listOf(LatLng(37.5, 127.0), LatLng(37.51, 127.0)), listOf(LatLng(37.52, 127.0))),
            rejectedPoints = 1,
            flaggedDistanceMeters = 0.0,
            drops = listOf(Drop.Gold(20), Drop.NewItem("gloves", Rarity.RARE, 1, CharacterStats(4, 0, 4, 0)), Drop.Gold(15)),
            splits = listOf(Split(0, 1000.0, 330_000), Split(1, 1000.0, 330_000)),
            steps = 1_870,
        )
    }

    @Test
    fun saveRunPersistsRunRewardsItemsAndGold() = runBlocking {
        db.characterDao().upsert(CharacterEntity().withProfile(BodyProfile(175.0, 70.0, 1996, Sex.MALE)))

        val outcome = repo.saveRun(completedRun())

        val run = db.runDao().getAll().single()
        assertEquals(260, run.xpEarned)
        assertEquals(35, run.goldEarned)
        assertEquals(1, run.itemsFound)
        assertNotNull(run.caloriesKcal)
        assertEquals(2, repo.getRoute(run.id).size) // 경로 구간 2개 보존
        assertEquals(3, db.runDao().getPoints(run.id).size)
        assertEquals(completedRun().splits, repo.getSplits(run.id))
        assertEquals(1_870, run.steps)

        val item = db.itemDao().getAll().single()
        assertEquals(run.id, item.sourceRunId)
        assertEquals(run.uuid, item.sourceRunUuid)
        assertEquals("RARE", item.rarity)

        // 워밍업(30) + 스피드(50) 퀘스트 보상, 첫 러닝 업적
        val character = db.heroDao().getAll().single() // 경험치·골드는 러닝한 캐릭터에 쌓인다
        assertEquals(outcome.totalXpAfter, character.totalXp)
        assertEquals(260L + 80L, character.totalXp)
        assertEquals(35L, character.gold)
        assertEquals(setOf("daily_warmup", "daily_speed"), db.progressDao().getQuestCompletions().map { it.questId }.toSet())
        assertTrue(db.progressDao().getAchievements().any { it.id == "first_run" })

        assertEquals(listOf("runSaved:${run.id}"), cloud.calls)
    }

    @Test
    fun withdrawingBodyInfoConsentClearsProfileAndStopsCalories() = runBlocking {
        db.characterDao().upsert(CharacterEntity().withProfile(BodyProfile(175.0, 70.0, 1996, Sex.MALE)))
        val characters = CharacterRepository(db, cloud)

        characters.clearProfile()

        assertNull(db.characterDao().get()!!.toProfile())
        assertTrue("characterChanged" in cloud.calls) // 클라우드에서도 지운다
        repo.saveRun(completedRun())
        assertNull(db.runDao().getAll().single().caloriesKcal) // 신체 정보가 없으면 칼로리를 계산하지 않는다
    }

    @Test
    fun worldBossUsesWeeklyDistanceTimesCombatPower() = runBlocking {
        val hero = db.heroDao().getAll().single()
        val power = Combat.compute(hero.cls, 1, ClassGrowth.baseStats(hero.cls, 1)).combatPower

        val first = repo.saveRun(completedRun()).raid!!
        assertEquals(2_000.0, first.weekDistanceMeters, 0.0)
        assertEquals((2.0 * power).toLong(), first.weekDamage)

        // 다른 캐릭터로 달린 거리도 이번 주 총 거리에 더해진다
        db.addHero(name = "둘째")
        val second = repo.saveRun(completedRun().copy(startedAt = completedRun().startedAt + 3_600_000, endedAt = completedRun().endedAt + 3_600_000)).raid!!
        assertEquals(4_000.0, second.weekDistanceMeters, 0.0)
    }

    @Test
    fun dailyDungeonPushesGatesInOrderAndRewardsNewlyClearedGatesOnce() = runBlocking {
        val hero = db.heroDao().getAll().single()
        val power = Combat.compute(hero.cls, 1, ClassGrowth.baseStats(hero.cls, 1)).combatPower
        val ref = Dungeons.referencePower(1)

        val first = repo.saveRun(completedRun()).dungeon!! // 2km × 전투력
        assertEquals((2.0 * power).toInt(), first.damage)
        assertEquals((2.0 * power).toInt() >= Dungeons.gateHp(Dungeons.gates[0], ref), first.newlyCleared.isNotEmpty())
        val saved = db.runDao().getAll().single()
        assertEquals(first.damage, saved.dungeonDamage)
        assertEquals(ref, saved.dungeonRefPower)
        assertEquals(first.after.clearedCount, saved.dungeonGates)

        // 오늘 피해를 6관문 직전까지 채워 두고 한 번 더 달리면 남은 관문 돌파 → 부여석·골드·장비
        db.runDao().update(saved.copy(dungeonDamage = Dungeons.gates.sumOf { Dungeons.gateHp(it, ref) } - 1))
        val stonesBefore = db.heroDao().get(hero.id)!!.stones
        val last = repo.saveRun(completedRun().copy(startedAt = completedRun().startedAt + 3_600_000, endedAt = completedRun().endedAt + 3_600_000)).dungeon!!
        assertEquals(listOf(6), last.newlyCleared.map { it.number })
        assertTrue(last.after.allCleared)
        assertEquals(stonesBefore + 4, db.heroDao().get(hero.id)!!.stones)
        val lastRun = db.runDao().getAll().maxBy { it.endedAt }
        assertEquals(6, lastRun.dungeonGates)
        assertEquals(2, lastRun.itemsFound) // 드롭 1 + 6관문 보상 장비 1

        // 다 돌파한 날에는 관문 보상이 더 없다
        val again = repo.saveRun(completedRun().copy(startedAt = completedRun().startedAt + 7_200_000, endedAt = completedRun().endedAt + 7_200_000)).dungeon!!
        assertTrue(again.newlyCleared.isEmpty())
        assertEquals(0, again.reward.stones)
    }

    @Test
    fun questRewardIsNotGrantedTwiceInSamePeriod() = runBlocking {
        repo.saveRun(completedRun())
        val second = repo.saveRun(completedRun().copy(startedAt = completedRun().startedAt + 1))
        assertTrue(second.completedQuests.none { it.id == "daily_warmup" })
        assertEquals(2, db.runDao().getAll().size)
    }

    @Test
    fun fasterRunReportsNewRecordsAndStatsFlowSeesAllRuns() = runBlocking {
        val first = repo.saveRun(completedRun())
        assertTrue(first.newRecords.isEmpty()) // 첫 러닝은 기록 알림 없음

        // 더 길고 빠른 러닝: 최장 거리·최고 1km 갱신
        val faster = completedRun().copy(
            startedAt = completedRun().startedAt + 3_600_000,
            endedAt = completedRun().endedAt + 3_600_000,
            distanceMeters = 3_000.0,
            activeMillis = 15 * 60_000L,
            splits = listOf(Split(0, 1000.0, 300_000), Split(1, 1000.0, 280_000), Split(2, 1000.0, 320_000)),
        )
        val outcome = repo.saveRun(faster)
        val kinds = outcome.newRecords.map { it.record.kind }.toSet()
        assertEquals(setOf(RecordKind.LONGEST, RecordKind.FASTEST_1K), kinds)
        assertEquals(330_000.0, outcome.newRecords.single { it.record.kind == RecordKind.FASTEST_1K }.previous!!.value, 0.0)

        val inputs = repo.observeRecordInputs().first()
        assertEquals(2, inputs.size)
        assertEquals(3, inputs.first { it.distanceMeters == 3_000.0 }.splits.size)
    }

    @Test
    fun deleteRunRemovesPointsAndNotifiesCloud() = runBlocking {
        repo.saveRun(completedRun())
        val run = db.runDao().getAll().single()
        cloud.calls.clear()

        repo.deleteRun(run.id)

        assertTrue(db.runDao().getAll().isEmpty())
        assertTrue(db.runDao().getPoints(run.id).isEmpty()) // CASCADE
        assertEquals(1, db.itemDao().getAll().size) // 아이템은 남는다
        assertEquals(listOf("runDeleted:${run.uuid}"), cloud.calls)
    }
}
