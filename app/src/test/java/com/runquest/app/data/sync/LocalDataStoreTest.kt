package com.runquest.app.data.sync

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.TestData
import com.runquest.app.data.db.AppDatabase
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
        assertEquals(snapshot.character?.totalXp, target.characterDao().get()?.totalXp)
        assertEquals(2, target.runDao().getPoints(runs.first().id).size)

        store.clearAll()
        assertTrue(target.runDao().getAll().isEmpty())
        assertTrue(target.itemDao().getAll().isEmpty())
        assertNotEquals(null, source.characterDao().get()) // 원본은 그대로
    }
}
