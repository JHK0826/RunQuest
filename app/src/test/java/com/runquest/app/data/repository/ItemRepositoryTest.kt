package com.runquest.app.data.repository

import com.runquest.app.domain.OptionResult
import com.runquest.app.domain.OptionAction
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import com.runquest.app.domain.Rarity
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

    private fun item(templateId: String, rarity: String = "COMMON", enhance: Int = 0, equipped: Boolean = false, locked: Boolean = false, hero: Long? = heroId) = ItemEntity(
        templateId = templateId, rarity = rarity, level = 1, strength = 3, endurance = 0, agility = 1, willpower = 0,
        enhanceLevel = enhance, equipped = equipped, acquiredAt = 1, heroId = hero, locked = locked,
    )

    @Test
    fun sellAllSellsChosenRaritiesExceptEquippedLockedAndOtherHeroes() = runBlocking {
        val other = db.addHero(name = "다른 캐릭터")
        db.characterDao().upsert((db.characterDao().get() ?: com.runquest.app.data.db.CharacterEntity()).copy(activeHeroId = heroId))
        db.itemDao().insertAll(
            listOf(
                item("gloves"), item("boots", rarity = "UNCOMMON"), item("earrings", locked = true),
                item("broadsword", equipped = true), item("plain_dagger", rarity = "EPIC"), item("battle_axe", hero = other),
            ),
        )
        val repo = ItemRepository(db, cloud)

        val sale = repo.sellAll(setOf(Rarity.COMMON, Rarity.UNCOMMON))

        assertEquals(2, sale.count) // 일반 장갑 + 고급 장화
        assertEquals(20 + 50, sale.gold)
        assertEquals(70L, hero().gold)
        assertEquals(setOf("earrings", "broadsword", "plain_dagger", "battle_axe"), db.itemDao().getAll().map { it.templateId }.toSet())
        assertEquals(2, cloud.calls.count { it.startsWith("itemDeleted:") })
    }

    @Test
    fun synthesizeTurnsChosenNineItemsIntoChosenKindOfNextRarity() = runBlocking {
        val other = db.addHero(name = "다른 캐릭터")
        db.characterDao().upsert(db.characterDao().get()!!.copy(activeHeroId = heroId))
        val materials = (1..9).map { item("gloves").copy(level = 10 + it % 5, acquiredAt = it.toLong()) }
        db.itemDao().insertAll(materials + item("boots").copy(level = 12, locked = true) + item("gauntlet").copy(level = 3) + item("gloves", hero = other).copy(level = 12))
        val repo = ItemRepository(db, cloud)
        val all = db.itemDao().getAll()
        val nine = all.filter { it.templateId == "gloves" && it.heroId == heroId }.map { it.id }
        val locked = all.first { it.templateId == "boots" }.id
        val othersGloves = all.first { it.heroId == other }.id

        // 잠긴 장비·다른 구간·다른 캐릭터 장비가 섞이면 합성하지 않는다
        assertNull(repo.synthesize(nine.drop(1) + locked))
        assertNull(repo.synthesize(nine.drop(1) + othersGloves))
        assertEquals(12, db.itemDao().getAll().size)

        val crafted = repo.synthesize(nine, templateId = "boots")!!

        assertEquals(Rarity.UNCOMMON, crafted.rarity)
        assertEquals("boots", crafted.templateId)
        assertEquals(10, crafted.requiredLevel)
        assertEquals(14, crafted.level)
        assertNotNull(crafted.affix) // 장화(신발)에는 수식어
        val left = db.itemDao().getAll()
        assertEquals(4, left.size) // 잠긴 장화 + Lv.1 건틀릿 + 다른 캐릭터 장갑 + 새 아이템
        assertEquals(heroId, left.first { it.id == crafted.id }.heroId)
        assertEquals(9, cloud.calls.count { it.startsWith("itemDeleted:") })
        assertEquals("itemsChanged:[${crafted.id}]", cloud.calls.last())
    }

    @Test
    fun applyOptionSpendsStoneAndGoldAndChangesOnlyWhatWasAsked() = runBlocking {
        db.itemDao().insertAll(listOf(item("gloves", rarity = "RARE")))
        val repo = ItemRepository(db, cloud, kotlin.random.Random(9))
        val id = ids().getValue("gloves")

        // 부여석이 없으면 실패
        db.heroDao().update(hero().copy(gold = 1_000))
        assertEquals(OptionResult.NOT_ENOUGH_STONES, repo.applyOption(id, OptionAction.ADD).first)
        db.heroDao().update(hero().copy(stones = 3, gold = 100))
        assertEquals(OptionResult.NOT_ENOUGH_GOLD, repo.applyOption(id, OptionAction.ADD).first) // 희귀는 120G
        assertEquals(OptionResult.NOT_ALLOWED, repo.applyOption(id, OptionAction.CHANGE_STAT).first) // 옵션이 없음
        db.heroDao().update(hero().copy(gold = 1_000))

        val (r1, added) = repo.applyOption(id, OptionAction.ADD)
        assertEquals(OptionResult.SUCCESS, r1)
        assertEquals(added, db.itemDao().get(id)!!.toItem().option)
        assertEquals(2, hero().stones)
        assertEquals(880L, hero().gold)
        assertEquals(OptionResult.NOT_ALLOWED, repo.applyOption(id, OptionAction.ADD).first) // 이미 있음

        val (_, changed) = repo.applyOption(id, OptionAction.CHANGE_STAT)
        assertEquals(added!!.value, changed!!.value)
        assertTrue(changed.stat != added.stat)
        val (_, rerolled) = repo.applyOption(id, OptionAction.REROLL_VALUE)
        assertEquals(changed.stat, rerolled!!.stat)
        assertEquals(0, hero().stones)
        assertEquals(640L, hero().gold)
        assertEquals(OptionResult.NOT_ENOUGH_STONES, repo.applyOption(id, OptionAction.REROLL_VALUE).first)
        assertEquals(3, cloud.calls.count { it == "itemsChanged:[$id]" })
    }

    @Test
    fun lockedItemCannotBeSoldUntilUnlocked() = runBlocking {
        db.itemDao().insertAll(listOf(item("gloves")))
        val repo = ItemRepository(db, cloud)
        val id = ids().getValue("gloves")

        repo.setLocked(id, true)
        assertEquals(0, repo.sell(id))
        assertTrue(db.itemDao().get(id)!!.locked)

        repo.setLocked(id, false)
        assertEquals(20, repo.sell(id))
        assertEquals(listOf("itemsChanged:[$id]", "itemsChanged:[$id]"), cloud.calls.take(2)) // 잠금·해제도 클라우드에 반영
        assertTrue(cloud.calls.last().startsWith("itemDeleted:"))
    }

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
