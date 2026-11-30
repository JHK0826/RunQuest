package com.runquest.app.data.repository

import androidx.room.withTransaction
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.EnhanceResult
import com.runquest.app.domain.Enhancement
import com.runquest.app.domain.Item
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.random.Random

/** 인벤토리: 장착·해제·판매·강화. 골드 변동과 아이템 변경은 한 트랜잭션으로 처리한다. */
class ItemRepository(
    private val db: AppDatabase,
    private val cloudSync: CloudSync = NoOpCloudSync,
    private val random: Random = Random.Default,
) {
    private val itemDao = db.itemDao()
    private val heroDao = db.heroDao()
    private val active = ActiveHeroSource(db)

    /** 지금 캐릭터의 아이템 */
    fun observeItems(): Flow<List<Item>> =
        active.follow(emptyList()) { heroId -> itemDao.observeByHero(heroId).map { list -> list.map { it.toItem() } } }

    fun observeItemsFromRun(runId: Long): Flow<List<Item>> =
        itemDao.observeByRun(runId).map { list -> list.map { it.toItem() } }

    /** 같은 부위에 장착된 아이템을 해제하고 [id] 를 장착한다. */
    suspend fun equip(id: Long) {
        val changed = db.withTransaction {
            val target = itemDao.get(id) ?: return@withTransaction emptyList()
            val slot = target.toItem().slot ?: return@withTransaction emptyList()
            val heroId = target.heroId ?: return@withTransaction emptyList()
            val sameSlot = itemDao.getEquippedByHero(heroId).filter { it.id != id && it.toItem().slot == slot }.map { it.id }
            if (sameSlot.isNotEmpty()) itemDao.unequip(sameSlot)
            itemDao.update(target.copy(equipped = true))
            sameSlot + id
        }
        cloudSync.itemsChanged(changed)
    }

    suspend fun unequip(id: Long) {
        itemDao.unequip(listOf(id))
        cloudSync.itemsChanged(listOf(id))
    }

    /** 아이템을 팔고 받은 골드를 반환한다. 장착 중이면 팔지 않고 0 을 반환한다. */
    suspend fun sell(id: Long): Int {
        val (price, uuid) = db.withTransaction {
            val entity = itemDao.get(id) ?: return@withTransaction 0 to null
            if (entity.equipped) return@withTransaction 0 to null
            val hero = entity.heroId?.let { heroDao.get(it) } ?: return@withTransaction 0 to null
            val price = entity.toItem().sellPrice
            itemDao.delete(id)
            heroDao.update(hero.copy(gold = hero.gold + price))
            price to entity.uuid
        }
        uuid?.let { cloudSync.itemDeleted(it) }
        return price
    }

    /** 골드를 내고 강화를 시도한다. 실패해도 골드는 소모되고 강화 단계는 유지된다. */
    suspend fun enhance(id: Long): EnhanceResult {
        val result = enhanceLocally(id)
        if (result == EnhanceResult.SUCCESS || result == EnhanceResult.FAILURE) cloudSync.itemsChanged(listOf(id))
        return result
    }

    private suspend fun enhanceLocally(id: Long): EnhanceResult = db.withTransaction {
        val entity = itemDao.get(id) ?: return@withTransaction EnhanceResult.FAILURE
        val item = entity.toItem()
        if (item.isMaxEnhanced) return@withTransaction EnhanceResult.MAX_LEVEL
        val hero = entity.heroId?.let { heroDao.get(it) } ?: return@withTransaction EnhanceResult.FAILURE
        val cost = item.enhanceCost
        if (hero.gold < cost) return@withTransaction EnhanceResult.NOT_ENOUGH_GOLD

        val result = Enhancement.attempt(item, random)
        heroDao.update(hero.copy(gold = hero.gold - cost))
        if (result == EnhanceResult.SUCCESS) itemDao.update(entity.copy(enhanceLevel = entity.enhanceLevel + 1))
        result
    }
}
