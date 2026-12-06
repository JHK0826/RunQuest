package com.runquest.app.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.FixedRandom
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.PetEntity
import com.runquest.app.domain.EnhanceResult
import com.runquest.app.domain.Enhancement
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.Rarity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/** 펫 저장소: 동행(캐릭터마다 1마리), 강화(장비와 같은 규칙), 합성(같은 등급 3마리 → 다음 등급) */
@RunWith(AndroidJUnit4::class)
class PetRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var cloud: RecordingCloudSync
    private lateinit var repo: PetRepository
    private var heroId = 0L

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        cloud = RecordingCloudSync()
        repo = PetRepository(db, cloud, Random(1), now = { 5_000L })
        heroId = runBlocking { db.addHero() }
    }

    @After
    fun tearDown() = db.close()

    private suspend fun addPet(
        species: PetSpecies = PetSpecies.WIND_FOX,
        rarity: Rarity = Rarity.COMMON,
        level: Int = 1,
        enhance: Int = 0,
        companion: Boolean = false,
        hero: Long = heroId,
    ): Long = db.petDao().insert(
        PetEntity(
            heroId = hero, species = species.name, rarity = rarity.name, level = level,
            enhanceLevel = enhance, companion = companion, acquiredAt = 0,
        ),
    )

    private suspend fun select(id: Long) = db.characterDao().upsert(db.characterDao().get()!!.copy(activeHeroId = id))

    private suspend fun setGold(gold: Long) = db.heroDao().update(db.heroDao().get(heroId)!!.copy(gold = gold))

    @Test
    fun companionIsOnePerHeroAndFollowsActiveHero() = runBlocking {
        val other = db.addHero(name = "둘째") // 지금 캐릭터가 된다
        val othersPet = addPet(companion = true, hero = other)
        select(heroId)
        val a = addPet()
        val b = addPet(PetSpecies.ROCK_BEAR)

        // 다른 캐릭터의 펫은 보이지 않는다
        assertEquals(setOf(a, b), repo.observePets().first().map { it.id }.toSet())
        assertNull(repo.observeCompanion().first())

        repo.setCompanion(a)
        repo.setCompanion(b)
        assertEquals(b, repo.observeCompanion().first()?.id)
        assertEquals(listOf(b), db.petDao().getByHero(heroId).filter { it.companion }.map { it.id })
        assertTrue("다른 캐릭터의 동행 펫은 그대로", db.petDao().get(othersPet)!!.companion)
        // 동행이 바뀐 펫을 모두 올린다 (해제된 펫 포함)
        assertEquals(listOf("petsChanged:[$a]", "petsChanged:[$a, $b]"), cloud.calls)

        repo.clearCompanion()
        assertNull(repo.observeCompanion().first())
        repo.clearCompanion() // 동행 펫이 없으면 아무것도 올리지 않는다
        assertEquals(listOf("petsChanged:[$a]", "petsChanged:[$a, $b]", "petsChanged:[$b]"), cloud.calls)
    }

    @Test
    fun enhanceSpendsGoldAndFollowsEquipmentRules() = runBlocking {
        val id = addPet(rarity = Rarity.RARE)
        setGold(1_000)
        assertEquals(EnhanceResult.SUCCESS, repo.enhance(id)) // +1 은 100%
        assertEquals(1, db.petDao().get(id)!!.enhanceLevel)
        assertEquals(1_000L - Enhancement.cost(Rarity.RARE, 0), db.heroDao().get(heroId)!!.gold)
        assertEquals(listOf("petsChanged:[$id]"), cloud.calls)

        // 골드가 모자라면 아무것도 바꾸지 않는다
        setGold(0)
        assertEquals(EnhanceResult.NOT_ENOUGH_GOLD, repo.enhance(id))
        assertEquals(1, db.petDao().get(id)!!.enhanceLevel)
        assertEquals(1, cloud.calls.size)

        assertEquals(EnhanceResult.MAX_LEVEL, repo.enhance(addPet(enhance = Enhancement.MAX_LEVEL)))

        // 실패해도 골드는 쓰고 단계는 그대로 (+10 성공 확률 30%)
        val unlucky = PetRepository(db, cloud, FixedRandom(0.99))
        val nine = addPet(enhance = 9)
        setGold(100_000)
        assertEquals(EnhanceResult.FAILURE, unlucky.enhance(nine))
        assertEquals(9, db.petDao().get(nine)!!.enhanceLevel)
        assertEquals(100_000L - Enhancement.cost(Rarity.COMMON, 9), db.heroDao().get(heroId)!!.gold)
    }

    @Test
    fun synthesizeTurnsThreeIntoOneOfTheNextRarity() = runBlocking {
        val ids = listOf(
            addPet(PetSpecies.ROCK_BEAR, level = 3, enhance = 4),
            addPet(PetSpecies.WIND_FOX, level = 9),
            addPet(PetSpecies.WIND_FOX, level = 5),
        )
        val pet = repo.synthesize(ids, PetSpecies.ROCK_BEAR)!!
        assertEquals(PetSpecies.ROCK_BEAR, pet.species)
        assertEquals(Rarity.UNCOMMON, pet.rarity)
        assertEquals(9, pet.level) // 재료 중 최고 레벨
        assertEquals(0, pet.enhanceLevel) // 강화는 0 부터
        assertEquals(5_000L, pet.acquiredAt)
        assertEquals(listOf(pet), db.petDao().getByHero(heroId).map { it.toPet() })
        assertEquals(listOf("petsDeleted:3", "petsChanged:[${pet.id}]"), cloud.calls)
    }

    @Test
    fun synthesizeRejectsInvalidMaterials() = runBlocking {
        val a = addPet()
        val b = addPet()
        val companion = addPet(companion = true)
        val rare = addPet(rarity = Rarity.RARE)
        val other = db.addHero(name = "둘째")
        val othersPet = addPet(hero = other)
        select(heroId)
        val owl = addPet(PetSpecies.STAR_OWL)

        assertNull(repo.synthesize(listOf(a, b, companion))) // 동행 중인 펫
        assertNull(repo.synthesize(listOf(a, b, rare))) // 등급이 다름
        assertNull(repo.synthesize(listOf(a, b, othersPet))) // 다른 캐릭터의 펫
        assertNull(repo.synthesize(listOf(a, b, b))) // 같은 펫 두 번
        assertNull(repo.synthesize(listOf(a, b, owl), PetSpecies.ROCK_BEAR)) // 재료에 없는 종
        assertEquals(6, db.petDao().getAll().size) // 아무것도 지우지 않았다
        assertTrue(cloud.calls.isEmpty())
    }
}
