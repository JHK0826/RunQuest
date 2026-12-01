package com.runquest.app.data.repository

import androidx.room.withTransaction
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.Combat
import com.runquest.app.domain.DungeonBattle
import com.runquest.app.domain.Dungeons
import com.runquest.app.domain.Equipment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/**
 * 일일 던전 입장. 하루 한 번(계정 공통), 오늘 달린 거리(모든 캐릭터) × 입장한 캐릭터의 지금 전투력으로 전투하고,
 * 돌파한 관문의 보상을 그 캐릭터에게 준다. 입장 기록은 퀘스트 완료([Dungeons.ENTRY_QUEST_ID], 오늘 키)로 남겨 동기화한다.
 */
class DungeonRepository(
    private val db: AppDatabase,
    private val cloudSync: CloudSync = NoOpCloudSync,
    private val random: Random = Random.Default,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val progressDao = db.progressDao()
    private val heroDao = db.heroDao()
    private val itemDao = db.itemDao()
    private val runDao = db.runDao()
    private val active = ActiveHeroSource(db)

    /** 오늘 입장했으면 돌파한 관문 수, 아직이면 null */
    fun observeToday(now: () -> Instant = { Instant.now() }): Flow<Int?> = progressDao.observeQuestCompletions().map { list ->
        val key = Dungeons.dayKey(now(), zone())
        list.firstOrNull { it.questId == Dungeons.ENTRY_QUEST_ID && it.periodKey == key }?.rewardXp
    }

    /** 전투한다. 오늘 이미 입장했거나 캐릭터가 없으면 null. 보상은 이 트랜잭션에서 바로 저장한다(연출 중 앱을 꺼도 유지). */
    suspend fun enter(now: Instant = Instant.now()): DungeonBattle? {
        val result = db.withTransaction {
            val key = Dungeons.dayKey(now, zone())
            if (progressDao.getQuestCompletions().any { it.questId == Dungeons.ENTRY_QUEST_ID && it.periodKey == key }) return@withTransaction null
            val hero = active.get() ?: return@withTransaction null
            val equipped = itemDao.getEquippedByHero(hero.id).map { it.toItem() }
            val power = Combat.compute(hero.cls, hero.level, ClassGrowth.baseStats(hero.cls, hero.level) + Equipment.totalBonus(equipped)).combatPower
            val meters = Dungeons.todayMeters(runDao.getAll().map { it.endedAt to it.distanceMeters }, now, zone())
            val battle = Dungeons.battle(meters, power, hero.level, random)
            progressDao.insertQuestCompletions(listOf(QuestCompletionEntity(Dungeons.ENTRY_QUEST_ID, key, now.toEpochMilli(), battle.clearedCount)))
            heroDao.update(hero.copy(gold = hero.gold + battle.reward.gold, stones = hero.stones + battle.reward.stones))
            val itemIds = battle.reward.items.map { d ->
                val s = d.stats
                val entity = ItemEntity(
                    templateId = d.templateId, rarity = d.rarity.name, level = d.level,
                    strength = s.strength, endurance = s.endurance, agility = s.agility, willpower = s.willpower, intelligence = s.intelligence,
                    affix = d.affix?.id, acquiredAt = now.toEpochMilli(), heroId = hero.id,
                )
                itemDao.insertAll(listOf(entity))
                itemDao.getAll().first { it.uuid == entity.uuid }.id
            }
            Triple(battle, key, itemIds)
        } ?: return null
        val (battle, key, itemIds) = result
        cloudSync.questCompleted(Dungeons.ENTRY_QUEST_ID, key)
        if (itemIds.isNotEmpty()) cloudSync.itemsChanged(itemIds)
        cloudSync.characterChanged() // 골드·부여석
        return battle
    }
}
