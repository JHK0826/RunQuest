package com.runquest.app.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.FixedRandom
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.domain.EnhanceResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ItemRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var cloud: RecordingCloudSync

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        cloud = RecordingCloudSync()
        heroId = kotlinx.coroutines.runBlocking { db.addHero() }
    }

    private var heroId = 0L
    private suspend fun hero() = db.heroDao().get(heroId)!!

    @After
    fun tearDown() = db.close()

    private fun item(templateId: String, rarity: String = "COMMON", enhance: Int = 0, equipped: Boolean = false) = ItemEntity(
        templateId = templateId, rarity = rarity, level = 1, strength = 3, endurance = 0, agility = 1, willpower = 0,
        enhanceLevel = enhance, equipped = equipped, acquiredAt = 1, heroId = heroId,
    )

    private suspend fun ids() = db.itemDao().getAll().associate { it.templateId to it.id }

    @Test
    fun equipReplacesItemInSameSlotOnly() = runBlocking {
        db.itemDao().insertAll(listOf(item("broadsword", equipped = true), item("battle_axe"), item("gloves", equipped = true)))
        val repo = ItemRepository(db, cloud)
        val ids = ids()

        repo.equip(ids.getValue("battle_axe"))

        val byTemplate = db.itemDao().getAll().associateBy { it.templateId }
        assertTrue(byTemplate.getValue("battle_axe").equipped)
        assertFalse(byTemplate.getValue("broadsword").equipped) // 같은 부위(무기) 해제
        assertTrue(byTemplate.getValue("gloves").equipped) // 다른 부위는 유지
        assertEquals(listOf("itemsChanged:${listOf(ids.getValue("broadsword"), ids.getValue("battle_axe")).sorted()}"), cloud.calls)
    }

    @Test
    fun sellAddsGoldAndRefusesEquippedItem() = runBlocking {
        db.itemDao().insertAll(listOf(item("gloves", rarity = "RARE", enhance = 2), item("boots", equipped = true)))
        val repo = ItemRepository(db, cloud)
        val ids = ids()

        assertEquals(0, repo.sell(ids.getValue("boots"))) // 장착 중
        assertEquals(240, repo.sell(ids.getValue("gloves"))) // 120 × (1 + 0.5 × 2)

        assertEquals(240L, hero().gold)
        assertEquals(listOf("boots"), db.itemDao().getAll().map { it.templateId })
        assertEquals(1, cloud.calls.count { it.startsWith("itemDeleted:") })
    }

    @Test
    fun enhanceChargesGoldAndAppliesResult() = runBlocking {
        db.itemDao().insertAll(listOf(item("gloves", enhance = 3)))
        val id = ids().getValue("gloves")
        // 일반 등급 +3 → +4: 비용 30 × 4 = 120, 성공 확률 90%

        assertEquals(EnhanceResult.NOT_ENOUGH_GOLD, ItemRepository(db, cloud, FixedRandom(0.0)).enhance(id))

        db.heroDao().update(hero().copy(gold = 300))
        assertEquals(EnhanceResult.FAILURE, ItemRepository(db, cloud, FixedRandom(0.95)).enhance(id))
        assertEquals(180L, hero().gold)
        assertEquals(3, db.itemDao().get(id)!!.enhanceLevel) // 실패해도 단계 유지

        assertEquals(EnhanceResult.SUCCESS, ItemRepository(db, cloud, FixedRandom(0.1)).enhance(id))
        assertEquals(60L, hero().gold)
        assertEquals(4, db.itemDao().get(id)!!.enhanceLevel)
    }
}
