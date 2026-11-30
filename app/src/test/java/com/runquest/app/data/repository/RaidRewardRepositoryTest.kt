package com.runquest.app.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.domain.Raid
import com.runquest.app.domain.RaidTier
import com.runquest.app.domain.Rarity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

@RunWith(AndroidJUnit4::class)
class RaidRewardRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var cloud: RecordingCloudSync

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        cloud = RecordingCloudSync()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun claimGivesGoldAndItemToActiveHeroOncePerWeek() = runBlocking {
        val heroId = db.addHero()
        val repo = RaidRewardRepository(db, cloud, Random(3))
        assertFalse(repo.claimed("W2026-48"))

        val reward = repo.claim("W2026-48", RaidTier.TOP3, now = 1_000)!!

        assertEquals(Rarity.EPIC, reward.item!!.rarity)
        assertEquals(reward.gold.toLong(), db.heroDao().get(heroId)!!.gold)
        val item = db.itemDao().getAll().single()
        assertEquals(heroId, item.heroId)
        assertEquals("EPIC", item.rarity)
        assertTrue(repo.claimed("W2026-48"))
        assertTrue(db.progressDao().getQuestCompletions().any { it.questId == Raid.REWARD_QUEST_ID && it.periodKey == "W2026-48" })
        assertTrue("itemsChanged:[${item.id}]" in cloud.calls)

        // 같은 주는 다시 받을 수 없다
        assertNull(repo.claim("W2026-48", RaidTier.CHAMPION))
        assertEquals(1, db.itemDao().getAll().size)
        // 다른 주는 받을 수 있다 (참여 보상은 골드만)
        val next = repo.claim("W2026-49", RaidTier.PARTICIPANT)!!
        assertNull(next.item)
        assertEquals((reward.gold + next.gold).toLong(), db.heroDao().get(heroId)!!.gold)
    }
}
