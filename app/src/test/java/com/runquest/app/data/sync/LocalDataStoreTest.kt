package com.runquest.app.data.sync

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.EggEntity
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.db.StopVisitEntity
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.domain.CharacterStats
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.Drop
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalDataStoreTest {
    private lateinit var source: AppDatabase
    private lateinit var target: AppDatabase

    @Before
    fun setUp() {
        source = TestData.inMemoryDb()
        target = TestData.inMemoryDb()
        kotlinx.coroutines.runBlocking {
            source.addHero(name = "원본")
            target.addHero(name = "대상")
        }
    }

    @After
    fun tearDown() {
        source.close()
        target.close()
    }

    @Test
    fun snapshotReplaceAllRoundTripRelinksItems() = runBlocking {
        val repo = RunRepository(source)
        repeat(2) { i ->
            repo.saveRun(
                CompletedRun(
                    startedAt = 1_000L + i, endedAt = 2_000L + i, distanceMeters = 1_500.0, activeMillis = 600_000,
                    segments = listOf(listOf(LatLng(37.5, 127.0), LatLng(37.501, 127.0))),
                    rejectedPoints = 0, flaggedDistanceMeters = 0.0,
                    drops = listOf(Drop.NewItem("boots", Rarity.EPIC, 2, CharacterStats(0, 9, 6, 0))),
                ),
            )
        }
        val snapshot = LocalDataStore(source).snapshot()
        assertEquals(2, snapshot.runs.size)

        // 대상 DB 에 이미 있던 데이터는 지워지고 스냅샷으로 바뀐다
        RunRepository(target).saveRun(
            CompletedRun(0, 1, 100.0, 60_000, emptyList(), 0, 0.0),
        )
        val store = LocalDataStore(target)
        store.replaceAll(snapshot)

        val runs = target.runDao().getAll()
        assertEquals(snapshot.runs.map { it.run.uuid }.toSet(), runs.map { it.uuid }.toSet())
        val items = target.itemDao().getAll()
        assertEquals(2, items.size)
        // 아이템의 sourceRunId 가 새 DB 의 러닝 id 로 다시 연결된다
        items.forEach { item ->
            val run = runs.single { it.uuid == item.sourceRunUuid }
            assertEquals(run.id, item.sourceRunId)
        }
        // 캐릭터도 바뀌고, 러닝·아이템이 새 DB 의 캐릭터 id 로 다시 연결된다
        val heroes = target.heroDao().getAll()
        assertEquals(listOf("원본"), heroes.map { it.name })
        assertEquals(snapshot.heroes.single().totalXp, heroes.single().totalXp)
        assertTrue(runs.all { it.heroId == heroes.single().id })
        assertTrue(items.all { it.heroId == heroes.single().id })
        assertEquals(heroes.single().id, target.characterDao().get()?.activeHeroId)
        assertEquals(2, target.runDao().getPoints(runs.first().id).size)

        store.clearAll()
        assertTrue(target.runDao().getAll().isEmpty())
        assertTrue(target.itemDao().getAll().isEmpty())
        assertNotEquals(null, source.characterDao().get()) // 원본은 그대로
    }

    @Test
    fun snapshotRoundTripKeepsPetsAndEggsButNotStopVisits() = runBlocking {
        val sourceHero = source.heroDao().getAll().single()
        source.petDao().insert(
            PetEntity(heroId = sourceHero.id, species = "STAR_OWL", rarity = "EPIC", level = 7, enhanceLevel = 3, companion = true, acquiredAt = 11),
        )
        source.petDao().insertEggs(listOf(EggEntity(heroId = sourceHero.id, rarity = "RARE", progressMeters = 1_234.5, acquiredAt = 12)))
        target.stopVisitDao().insertAll(listOf(StopVisitEntity("node/1", "2026-12-06", 1)))

        // 기기마다 다른 캐릭터 id 대신 캐릭터 uuid 로 연결한다
        val snapshot = LocalDataStore(source).snapshot()
        assertEquals(sourceHero.uuid, snapshot.pets.single().heroUuid)
        assertEquals(sourceHero.uuid, snapshot.eggs.single().heroUuid)

        val store = LocalDataStore(target)
        store.replaceAll(snapshot)
        val heroId = target.heroDao().getAll().single().id
        val pet = target.petDao().getByHero(heroId).single()
        assertEquals(snapshot.pets.single().pet.copy(id = pet.id, heroId = heroId), pet)
        assertEquals(pet.id, target.petDao().getCompanion(heroId)?.id)
        val egg = target.petDao().getEggsByHero(heroId).single()
        assertEquals(snapshot.eggs.single().egg.copy(id = egg.id, heroId = heroId), egg)
        // 거점 방문 기록은 클라우드에 없으므로 내려받아도 남긴다 (오늘 받은 거점을 다시 받지 않게)
        assertEquals(listOf("node/1"), target.stopVisitDao().stopIdsOn("2026-12-06"))

        // 로그아웃·계정 삭제 때는 모두 지운다
        store.clearAll()
        assertTrue(target.petDao().getAll().isEmpty())
        assertTrue(target.petDao().getAllEggs().isEmpty())
        assertTrue(target.stopVisitDao().stopIdsOn("2026-12-06").isEmpty())
    }
}
