package com.runquest.app.data.repository

import com.runquest.app.domain.OptionResult
import com.runquest.app.domain.OptionAction
import com.runquest.app.domain.ItemOptions
import com.runquest.app.domain.ItemOption
import androidx.room.withTransaction
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.EnhanceResult
import com.runquest.app.domain.Enhancement
import com.runquest.app.domain.InventoryCalculator
import com.runquest.app.domain.Item
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.Synthesis
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.data.db.ItemEntity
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

    /** 아이템을 팔고 받은 골드를 반환한다. 장착 중이거나 잠겨 있으면 팔지 않고 0 을 반환한다. */
    suspend fun sell(id: Long): Int {
        val (price, uuid) = db.withTransaction {
            val entity = itemDao.get(id) ?: return@withTransaction 0 to null
            if (entity.equipped || entity.locked) return@withTransaction 0 to null
            val hero = entity.heroId?.let { heroDao.get(it) } ?: return@withTransaction 0 to null
            val price = entity.toItem().sellPrice
            itemDao.delete(id)
            heroDao.update(hero.copy(gold = hero.gold + price))
            price to entity.uuid
        }
        uuid?.let { cloudSync.itemDeleted(it) }
        return price
    }

    /** 일괄 판매 결과 */
    data class BulkSale(val count: Int, val gold: Int)

    /**
     * 지금 캐릭터의 아이템 중 고른 등급이면서 장착·잠금이 아닌 것을 모두 판다.
     * 대상 판정은 트랜잭션 안에서 다시 하므로, 화면에서 본 뒤 잠그거나 장착한 아이템은 팔리지 않는다.
     */
    suspend fun sellAll(rarities: Set<Rarity>): BulkSale {
        if (rarities.isEmpty()) return BulkSale(0, 0)
        val (sale, uuids) = db.withTransaction {
            val hero = active.get() ?: return@withTransaction BulkSale(0, 0) to emptyList()
            val entities = itemDao.getAll().filter { it.heroId == hero.id }
            val targets = InventoryCalculator.bulkSellTargets(entities.map { it.toItem() }, rarities).map { it.id }.toSet()
            val sold = entities.filter { it.id in targets }
            if (sold.isEmpty()) return@withTransaction BulkSale(0, 0) to emptyList()
            val gold = sold.sumOf { it.toItem().sellPrice }
            itemDao.deleteByIds(sold.map { it.id })
            heroDao.update(hero.copy(gold = hero.gold + gold))
            BulkSale(sold.size, gold) to sold.map { it.uuid }
        }
        if (uuids.isNotEmpty()) cloudSync.itemsDeleted(uuids)
        return sale
    }

    /**
     * 고른 재료 9개를 합쳐 다음 등급 아이템 1개를 만든다. 재료가 지금 캐릭터의 것인지, 합성 조건에 맞는지는 트랜잭션 안에서 다시 확인한다.
     * @param slot 결과 부위 (null 이면 아무 부위)
     * @param templateId 결과 종류 (null 이면 [slot] 안에서 무작위)
     * @return 새로 만든 아이템. 재료가 맞지 않으면 null
     */
    suspend fun synthesize(materialIds: List<Long>, slot: EquipmentSlot? = null, templateId: String? = null): Item? {
        val result = db.withTransaction {
            val hero = active.get() ?: return@withTransaction null
            val entities = itemDao.getByIds(materialIds.distinct()).filter { it.heroId == hero.id }
            val crafted = Synthesis.craft(entities.map { it.toItem() }, random, slot, templateId) ?: return@withTransaction null
            itemDao.deleteByIds(entities.map { it.id })
            val s = crafted.stats
            val entity = ItemEntity(
                templateId = crafted.templateId, rarity = crafted.rarity.name, level = crafted.level,
                strength = s.strength, endurance = s.endurance, agility = s.agility, willpower = s.willpower, intelligence = s.intelligence,
                affix = crafted.affix?.id, acquiredAt = System.currentTimeMillis(), heroId = hero.id,
            )
            itemDao.insertAll(listOf(entity))
            val saved = itemDao.getAll().first { it.uuid == entity.uuid }
            saved to entities.map { it.uuid }
        } ?: return null
        val (saved, usedUuids) = result
        cloudSync.itemsDeleted(usedUuids)
        cloudSync.itemsChanged(listOf(saved.id))
        return saved.toItem()
    }

    /**
     * 옵션 부여석 1개와 골드를 내고 추가 옵션을 붙이거나 바꾼다.
     * @return 결과와 바뀐 뒤의 옵션 (실패하면 옵션은 null)
     */
    suspend fun applyOption(id: Long, action: OptionAction): Pair<OptionResult, ItemOption?> {
        val result = db.withTransaction {
            val entity = itemDao.get(id) ?: return@withTransaction OptionResult.NOT_ALLOWED to null
            val item = entity.toItem()
            if (!ItemOptions.allowed(item, action)) return@withTransaction OptionResult.NOT_ALLOWED to null
            val hero = entity.heroId?.let { heroDao.get(it) } ?: return@withTransaction OptionResult.NOT_ALLOWED to null
            val cost = ItemOptions.goldCost(item)
            if (hero.stones < ItemOptions.STONE_COST) return@withTransaction OptionResult.NOT_ENOUGH_STONES to null
            if (hero.gold < cost) return@withTransaction OptionResult.NOT_ENOUGH_GOLD to null
            val option = ItemOptions.roll(item, action, random) ?: return@withTransaction OptionResult.NOT_ALLOWED to null
            heroDao.update(hero.copy(stones = hero.stones - ItemOptions.STONE_COST, gold = hero.gold - cost))
            itemDao.update(entity.withOption(option))
            OptionResult.SUCCESS to option
        }
        if (result.first == OptionResult.SUCCESS) cloudSync.itemsChanged(listOf(id)) // 아이템 + 캐릭터(골드·부여석)
        return result
    }

    /** 잠그거나 푼다. 잠긴 아이템은 판매할 수 없다. */
    suspend fun setLocked(id: Long, locked: Boolean) {
        itemDao.setLocked(id, locked)
        cloudSync.itemsChanged(listOf(id))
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
