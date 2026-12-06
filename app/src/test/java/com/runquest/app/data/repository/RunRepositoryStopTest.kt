package com.runquest.app.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.EggEntity
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.db.StopVisitEntity
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.Drop
import com.runquest.app.domain.Loadout
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopVisit
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

/** 러닝 저장: 거점 보상(골드·알), 알 적립·부화, 거점 방문 기록, 동행 펫 전투력 */
@RunWith(AndroidJUnit4::class)
class RunRepositoryStopTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private lateinit var db: AppDatabase
    private lateinit var cloud: RecordingCloudSync
    private lateinit var repo: RunRepository
    private var heroId = 0L

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        cloud = RecordingCloudSync()
        repo = RunRepository(db, cloud, Random(3)) { zone }
        heroId = runBlocking { db.addHero() }
    }

    @After
    fun tearDown() = db.close()

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun visit(id: String, gold: Int, egg: Rarity? = null, atMeters: Double = 500.0) =
        StopVisit(id, "거점 $id", StopKind.PARK, gold, egg, atMeters)

    /** [meters] 를 달리며 [visits] 거점을 지난 러닝. 거점 보상은 드롭에도 들어 있다(TrackingSession 과 같음). */
    private fun run(endedAt: Long, meters: Double, vararg visits: StopVisit) = CompletedRun(
        startedAt = endedAt - 30 * 60_000L,
        endedAt = endedAt,
        distanceMeters = meters,
        activeMillis = 30 * 60_000L,
        segments = listOf(listOf(LatLng(37.5, 127.0), LatLng(37.51, 127.0))),
        rejectedPoints = 0,
        flaggedDistanceMeters = 0.0,
        drops = listOf(Drop.Gold(10)) + visits.flatMap { v -> listOfNotNull(Drop.Gold(v.gold), v.egg?.let { Drop.Egg(it) }) },
        stopVisits = visits.toList(),
    )

    @Test
    fun stopRewardsAreSavedAndEggsCountFromWhereTheyWereFound() = runBlocking {
        val end = at(6, 9)
        val outcome = repo.saveRun(run(end, 3_000.0, visit("node/1", 30, Rarity.RARE, atMeters = 800.0), visit("way/2", 25)))

        // 거점 골드도 러닝 골드에 들어간다 (일반 드롭 10 + 30 + 25)
        val saved = db.runDao().getAll().single()
        assertEquals(65, saved.goldEarned)
        assertEquals(65L, db.heroDao().get(heroId)!!.gold)
        assertEquals(listOf("node/1", "way/2"), outcome.stopVisits.map { it.stopId })
        assertEquals(listOf(Rarity.RARE), outcome.eggsFound)
        assertTrue(outcome.hatched.isEmpty())

        // 알은 얻은 지점(800 m) 이후의 거리부터 센다
        val egg = db.petDao().getEggsByHero(heroId).single()
        assertEquals("RARE", egg.rarity)
        assertEquals(2_200.0, egg.progressMeters, 0.0)
        assertEquals(end, egg.acquiredAt)

        // 하루 한 번 판정용 방문 기록 (현지 날짜)
        assertEquals(setOf("node/1", "way/2"), db.stopVisitDao().stopIdsOn("2026-12-06").toSet())
        assertTrue(cloud.calls.contains("runSaved:${saved.id}"))
        assertFalse(cloud.calls.any { it.startsWith("eggsDeleted") })
    }

    @Test
    fun eggsGrowWithEveryRunAndHatchIntoPets() = runBlocking {
        db.petDao().insertEggs(
            listOf(
                EggEntity(heroId = heroId, rarity = "COMMON", progressMeters = 1_500.0, acquiredAt = 1),
                EggEntity(heroId = heroId, rarity = "LEGENDARY", progressMeters = 0.0, acquiredAt = 2),
            ),
        )
        val end = at(6, 10)
        val outcome = repo.saveRun(run(end, 600.0))

        // 일반 알(2 km)은 1.5 + 0.6 km 로 부화하고, 전설 알(10 km)은 0.6 km 자란다
        val pet = outcome.hatched.single()
        assertEquals(Rarity.COMMON, pet.rarity)
        assertEquals(outcome.levelAfter, pet.level)
        assertEquals(0, pet.enhanceLevel)
        assertEquals(end, pet.acquiredAt)
        assertEquals(listOf(pet), db.petDao().getByHero(heroId).map { it.toPet() })
        val left = db.petDao().getEggsByHero(heroId).single()
        assertEquals("LEGENDARY", left.rarity)
        assertEquals(600.0, left.progressMeters, 0.0)
        assertTrue(cloud.calls.contains("eggsDeleted:1")) // 부화한 알은 클라우드에서도 지운다
    }

    @Test
    fun eggFoundEarlyInLongRunHatchesInTheSameRun() = runBlocking {
        // 500 m 지점에서 얻은 일반 알(2 km)은 남은 2.1 km 로 바로 부화한다
        val outcome = repo.saveRun(run(at(6, 11), 2_600.0, visit("node/3", 20, Rarity.COMMON, atMeters = 500.0)))
        assertEquals(listOf(Rarity.COMMON), outcome.hatched.map { it.rarity })
        assertTrue(db.petDao().getEggsByHero(heroId).isEmpty())
        assertEquals(1, db.petDao().getByHero(heroId).size)
    }

    @Test
    fun onlyTheRunningHerosEggsGrow() = runBlocking {
        db.petDao().insertEggs(listOf(EggEntity(heroId = heroId, rarity = "COMMON", progressMeters = 1_900.0, acquiredAt = 1)))
        val other = db.addHero(name = "둘째") // 지금 캐릭터가 된다
        repo.saveRun(run(at(6, 12), 500.0))
        assertEquals(1_900.0, db.petDao().getEggsByHero(heroId).single().progressMeters, 0.0)
        assertTrue(db.petDao().getByHero(heroId).isEmpty())
        assertTrue(db.petDao().getByHero(other).isEmpty())
    }

    @Test
    fun stopVisitsAreKeptForTwoDaysOnly() = runBlocking {
        db.stopVisitDao().insertAll(
            listOf(StopVisitEntity("node/old", "2026-12-04", 1), StopVisitEntity("node/yesterday", "2026-12-05", 2)),
        )
        repo.saveRun(run(at(6, 0, 30), 1_000.0, visit("node/1", 20)))
        assertTrue(db.stopVisitDao().stopIdsOn("2026-12-04").isEmpty())
        assertEquals(listOf("node/yesterday"), db.stopVisitDao().stopIdsOn("2026-12-05"))
        assertEquals(listOf("node/1"), db.stopVisitDao().stopIdsOn("2026-12-06"))

        // 같은 날 같은 거점 기록이 또 와도 저장은 실패하지 않는다
        repo.saveRun(run(at(6, 18), 1_000.0, visit("node/1", 20)))
        assertEquals(listOf("node/1"), db.stopVisitDao().stopIdsOn("2026-12-06"))
    }

    @Test
    fun companionPetRaisesWorldBossPower() = runBlocking {
        val hero = db.heroDao().get(heroId)!!
        val pet = PetEntity(heroId = heroId, species = PetSpecies.ROCK_BEAR.name, rarity = "EPIC", level = 10, companion = true, acquiredAt = 0)
        db.petDao().insert(pet)
        val raid = repo.saveRun(run(at(6, 9), 1_000.0)).raid!!
        assertEquals(Loadout.combatPower(hero.cls, hero.level, emptyList(), pet.toPet()), raid.combatPower)
        assertTrue(raid.combatPower > Loadout.combatPower(hero.cls, hero.level, emptyList()))
    }
}
