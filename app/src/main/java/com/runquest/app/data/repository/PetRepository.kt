package com.runquest.app.data.repository

import androidx.room.withTransaction
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.EnhanceResult
import com.runquest.app.domain.Enhancement
import com.runquest.app.domain.Egg
import com.runquest.app.domain.Pet
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.PetSynthesis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.random.Random

/**
 * 펫과 알: 동행·강화·합성. 골드 변동과 펫 변경은 한 트랜잭션으로 처리한다.
 * 알 적립·부화는 러닝을 저장할 때 [RunRepository] 가 한다.
 */
class PetRepository(
    private val db: AppDatabase,
    private val cloudSync: CloudSync = NoOpCloudSync,
    private val random: Random = Random.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val petDao = db.petDao()
    private val heroDao = db.heroDao()
    private val active = ActiveHeroSource(db)

    /** 지금 캐릭터의 펫 (최신순) */
    fun observePets(): Flow<List<Pet>> =
        active.follow(emptyList()) { heroId -> petDao.observeByHero(heroId).map { list -> list.map { it.toPet() } } }

    /** 지금 캐릭터의 알 (얻은 순) */
    fun observeEggs(): Flow<List<Egg>> =
        active.follow(emptyList()) { heroId -> petDao.observeEggsByHero(heroId).map { list -> list.map { it.toEgg() } } }

    /** 지금 캐릭터의 동행 펫 (없으면 null) */
    fun observeCompanion(): Flow<Pet?> = active.follow(null) { heroId -> petDao.observeCompanion(heroId).map { it?.toPet() } }

    /** [id] 를 동행시킨다. 같은 캐릭터의 다른 동행 펫은 해제한다. */
    suspend fun setCompanion(id: Long) {
        val changed = db.withTransaction {
            val target = petDao.get(id) ?: return@withTransaction emptyList()
            val heroId = target.heroId ?: return@withTransaction emptyList()
            val before = petDao.companionIds(heroId)
            petDao.clearCompanion(heroId)
            petDao.update(target.copy(companion = true))
            (before + id).distinct()
        }
        if (changed.isNotEmpty()) cloudSync.petsChanged(changed)
    }

    /** 지금 캐릭터의 동행을 해제한다 */
    suspend fun clearCompanion() {
        val changed = db.withTransaction {
            val heroId = active.get()?.id ?: return@withTransaction emptyList()
            petDao.companionIds(heroId).also { petDao.clearCompanion(heroId) }
        }
        if (changed.isNotEmpty()) cloudSync.petsChanged(changed)
    }

    /** 골드를 내고 강화를 시도한다. 실패해도 골드는 소모되고 강화 단계는 유지된다 (장비와 같은 규칙). */
    suspend fun enhance(id: Long): EnhanceResult {
        val (result, paid) = db.withTransaction {
            val entity = petDao.get(id) ?: return@withTransaction EnhanceResult.FAILURE to false
            val pet = entity.toPet()
            if (pet.isMaxEnhanced) return@withTransaction EnhanceResult.MAX_LEVEL to false
            val hero = entity.heroId?.let { heroDao.get(it) } ?: return@withTransaction EnhanceResult.FAILURE to false
            val cost = pet.enhanceCost
            if (hero.gold < cost) return@withTransaction EnhanceResult.NOT_ENOUGH_GOLD to false
            val result = Enhancement.roll(pet.enhanceLevel, random)
            heroDao.update(hero.copy(gold = hero.gold - cost))
            if (result == EnhanceResult.SUCCESS) petDao.update(entity.copy(enhanceLevel = entity.enhanceLevel + 1))
            result to true
        }
        if (paid) cloudSync.petsChanged(listOf(id)) // 펫 + 캐릭터(골드)
        return result
    }

    /**
     * 고른 재료 3마리를 합쳐 다음 등급 펫 1마리를 만든다. 재료가 지금 캐릭터의 것인지, 합성 조건에 맞는지는 트랜잭션 안에서 다시 확인한다.
     * @param species 결과 종 (재료의 종 중 하나, null 이면 6종 중 무작위)
     * @return 새로 만든 펫. 재료가 맞지 않으면 null
     */
    suspend fun synthesize(materialIds: List<Long>, species: PetSpecies? = null): Pet? {
        val result = db.withTransaction {
            val hero = active.get() ?: return@withTransaction null
            val entities = petDao.getByIds(materialIds.distinct()).filter { it.heroId == hero.id }
            val crafted = PetSynthesis.craft(entities.map { it.toPet() }, random, species, now()) ?: return@withTransaction null
            petDao.deleteByIds(entities.map { it.id })
            val id = petDao.insert(PetEntity.from(crafted, hero.id))
            petDao.get(id)!!.toPet() to entities.map { it.uuid }
        } ?: return null
        val (saved, usedUuids) = result
        cloudSync.petsDeleted(usedUuids)
        cloudSync.petsChanged(listOf(saved.id))
        return saved
    }
}
