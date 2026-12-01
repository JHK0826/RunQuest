package com.runquest.app.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.RunEntity
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.Combat
import com.runquest.app.domain.Dungeons
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class DungeonRepositoryTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val now = LocalDateTime.of(2026, 12, 1, 20, 0).atZone(zone).toInstant()
    private lateinit var db: AppDatabase
    private lateinit var cloud: RecordingCloudSync
    private lateinit var repo: DungeonRepository
    private var heroId = 0L

    @Before
    fun setUp() = runBlocking {
        db = TestData.inMemoryDb()
        cloud = RecordingCloudSync()
        repo = DungeonRepository(db, cloud, Random(1)) { zone }
        heroId = db.addHero()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun run(day: Int, hour: Int, meters: Double, hero: Long? = heroId) {
        val end = LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()
        db.runDao().insert(RunEntity(startedAt = end - 3_600_000, endedAt = end, distanceMeters = meters, activeMillis = 3_600_000, xpEarned = 0, paceMultiplier = 1.0, rejectedPoints = 0, flaggedDistanceMeters = 0.0, heroId = hero))
    }

    @Test
    fun enterFightsWithTodaysDistanceTimesCombatPowerOncePerDay() = runBlocking {
        val hero = db.heroDao().get(heroId)!!
        val power = Combat.compute(hero.cls, 1, ClassGrowth.baseStats(hero.cls, 1)).combatPower
        run(day = 30, hour = 9, meters = 50_000.0) // 어제 기록은 빼고
        run(day = 1, hour = 7, meters = 6_000.0)
        val other = db.addHero(name = "둘째")
        run(day = 1, hour = 9, meters = 4_000.0, hero = other) // 다른 캐릭터로 달린 오늘 거리도 더한다
        db.characterDao().upsert(db.characterDao().get()!!.copy(activeHeroId = heroId))
        assertNull(repo.observeToday { now }.first())

        val battle = repo.enter(now)!!
        assertEquals(10_000.0, battle.distanceMeters, 0.0)
        assertEquals(power, battle.combatPower)
        assertEquals(Dungeons.damage(10_000.0, power), battle.damage)
        assertEquals(battle.clearedCount, repo.observeToday { now }.first())

        // 보상은 입장한 캐릭터에게 바로 저장
        val after = db.heroDao().get(heroId)!!
        assertEquals(hero.stones + battle.reward.stones, after.stones)
        assertEquals(hero.gold + battle.reward.gold, after.gold)
        assertEquals(battle.reward.items.size, db.itemDao().getAll().size)
        assertTrue("questCompleted:${Dungeons.ENTRY_QUEST_ID}:${Dungeons.dayKey(now, zone)}" in cloud.calls || "characterChanged" in cloud.calls)

        // 오늘은 다시 못 들어간다. 더 달려도 마찬가지
        run(day = 1, hour = 19, meters = 20_000.0)
        assertNull(repo.enter(now))
        assertEquals(after.stones, db.heroDao().get(heroId)!!.stones)

        // 내일은 다시 열린다
        val tomorrow = now.plusSeconds(24 * 3600)
        assertNull(repo.observeToday { tomorrow }.first())
        assertEquals(0.0, repo.enter(tomorrow)!!.distanceMeters, 0.0) // 내일 기록은 아직 없음
    }

    @Test
    fun clearingAllGatesGivesEquipmentToEnteringHero() = runBlocking {
        run(day = 1, hour = 7, meters = 200_000.0)
        val battle = repo.enter(now)!!
        assertTrue(battle.allCleared)
        val item = db.itemDao().getAll().single()
        assertEquals(heroId, item.heroId)
        assertEquals(1 + 1 + 2 + 2 + 3 + 4, db.heroDao().get(heroId)!!.stones)
        assertTrue(cloud.calls.any { it.startsWith("itemsChanged:") })
    }
}
