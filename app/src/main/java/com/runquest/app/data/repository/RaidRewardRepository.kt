package com.runquest.app.data.repository

import androidx.room.withTransaction
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.Raid
import com.runquest.app.domain.RaidReward
import com.runquest.app.domain.RaidTier
import kotlin.random.Random

/**
 * 월드보스 주간 순위 보상. 주마다 한 번만 받고, 받은 기록은 퀘스트 완료(questId = [Raid.REWARD_QUEST_ID], 기간 = 주 키)로
 * 남겨 클라우드에 함께 동기화한다. 보상은 받는 순간의 지금 캐릭터에게 들어간다.
 */
class RaidRewardRepository(
    private val db: AppDatabase,
    private val cloudSync: CloudSync = NoOpCloudSync,
    private val random: Random = Random.Default,
) {
    private val progressDao = db.progressDao()
    private val heroDao = db.heroDao()
    private val itemDao = db.itemDao()
    private val active = ActiveHeroSource(db)

    suspend fun claimed(weekKey: String): Boolean =
        progressDao.getQuestCompletions().any { it.questId == Raid.REWARD_QUEST_ID && it.periodKey == weekKey }

    /** [weekKey] 주의 [tier] 보상을 받는다. 이미 받았거나 캐릭터가 없으면 null. */
    suspend fun claim(weekKey: String, tier: RaidTier, now: Long = System.currentTimeMillis()): RaidReward? {
        val result = db.withTransaction {
            if (claimed(weekKey)) return@withTransaction null
            val hero = active.get() ?: return@withTransaction null
            val reward = Raid.reward(tier, hero.level, random)
            progressDao.insertQuestCompletions(listOf(QuestCompletionEntity(Raid.REWARD_QUEST_ID, weekKey, now, 0)))
            heroDao.update(hero.copy(gold = hero.gold + reward.gold))
            val itemId = reward.item?.let { d ->
                val s = d.stats
                val entity = ItemEntity(
                    templateId = d.templateId, rarity = d.rarity.name, level = d.level,
                    strength = s.strength, endurance = s.endurance, agility = s.agility, willpower = s.willpower, intelligence = s.intelligence,
                    affix = d.affix?.id, acquiredAt = now, heroId = hero.id,
                )
                itemDao.insertAll(listOf(entity))
                itemDao.getAll().first { it.uuid == entity.uuid }.id
            }
            reward to itemId
        } ?: return null
        val (reward, itemId) = result
        cloudSync.questCompleted(Raid.REWARD_QUEST_ID, weekKey)
        if (itemId != null) cloudSync.itemsChanged(listOf(itemId)) else cloudSync.characterChanged() // 골드
        return reward
    }
}
