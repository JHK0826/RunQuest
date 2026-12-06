package com.runquest.app.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.db.ActiveRunEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.EggEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.db.RunEntity
import com.runquest.app.data.db.RunPointEntity
import com.runquest.app.data.db.RunSplitEntity
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.Rarity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 캐릭터 저장소: 직업마다 캐릭터 1명, 캐릭터 초기화(캐릭터와 그 데이터를 모두 지움) */
@RunWith(AndroidJUnit4::class)
class CharacterRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var cloud: RecordingCloudSync
    private lateinit var repo: CharacterRepository

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        cloud = RecordingCloudSync()
        repo = CharacterRepository(db, cloud)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun onlyOneHeroPerClass() = runBlocking {
        val knight = repo.createHero("기사1", CharacterClass.KNIGHT, Appearance())
        assertNotNull(knight)
        assertNull("같은 직업은 만들 수 없다", repo.createHero("기사2", CharacterClass.KNIGHT, Appearance()))
        assertNotNull("다른 직업은 만들 수 있다", repo.createHero("궁수", CharacterClass.ARCHER, Appearance()))
        assertEquals(listOf("KNIGHT", "ARCHER"), db.heroDao().getAll().map { it.characterClass })
    }

    /** 러닝(경로·구간 포함)·아이템·펫·알을 [hero] 에게 하나씩 준다 */
    private suspend fun giveData(hero: Long) {
        val runId = db.runDao().insert(
            RunEntity(
                startedAt = 0, endedAt = 1_000, distanceMeters = 1_000.0, activeMillis = 1_000, xpEarned = 10,
                paceMultiplier = 1.0, rejectedPoints = 0, flaggedDistanceMeters = 0.0, heroId = hero,
            ),
        )
        db.runDao().insertPoints(listOf(RunPointEntity(runId = runId, segment = 0, seq = 0, latitude = 37.5, longitude = 127.0)))
        db.runDao().insertSplits(listOf(RunSplitEntity(runId, 0, 1_000.0, 300_000)))
        db.itemDao().insertAll(
            listOf(
                ItemEntity(
                    templateId = "sword", rarity = Rarity.RARE.name, level = 3, strength = 5, endurance = 0, agility = 0, willpower = 0,
                    acquiredAt = 0, sourceRunId = runId, heroId = hero,
                ),
            ),
        )
        db.petDao().insert(PetEntity(heroId = hero, species = PetSpecies.ROCK_BEAR.name, rarity = Rarity.COMMON.name, level = 1, acquiredAt = 0))
        db.petDao().insertEggs(listOf(EggEntity(heroId = hero, rarity = Rarity.EPIC.name, acquiredAt = 0)))
    }

    @Test
    fun resetDeletesHeroAndAllItsDataOnly() = runBlocking {
        val knight = db.addHero(CharacterClass.KNIGHT, "기사")
        val archer = db.addHero(CharacterClass.ARCHER, "궁수") // 지금 캐릭터
        giveData(knight)
        giveData(archer)
        db.progressDao().insertQuestCompletions(listOf(QuestCompletionEntity("daily_run", "D1", 1_000, 50)))
        val knightUuid = db.heroDao().get(knight)!!.uuid

        assertTrue(repo.deleteHero(knight))

        assertNull(db.heroDao().get(knight))
        assertTrue(db.runDao().getByHero(knight).isEmpty())
        assertTrue(db.runDao().getSplitsByHero(knight).isEmpty())
        assertEquals("다른 캐릭터의 기록은 그대로", 1, db.runDao().getAll().size)
        assertEquals("경로도 지운다(남은 러닝 1개의 경로만)", 1, db.runDao().getAll().sumOf { db.runDao().getPoints(it.id).size })
        assertEquals(1, db.runDao().getAllSplits().size)
        assertEquals(listOf(archer), db.itemDao().getAll().map { it.heroId })
        assertEquals(listOf(archer), db.petDao().getAll().map { it.heroId })
        assertEquals(listOf(archer), db.petDao().getAllEggs().map { it.heroId })
        assertEquals("퀘스트(계정 공통)는 그대로", 1, db.progressDao().getQuestCompletions().size)
        assertEquals("지금 캐릭터는 그대로", archer, repo.activeHero()?.id)
        assertEquals(listOf("heroDeleted:$knightUuid:runs=1:items=1:pets=1:eggs=1"), cloud.calls)

        // 지운 직업은 다시 만들 수 있다 (1레벨부터)
        val again = repo.createHero("새 기사", CharacterClass.KNIGHT, Appearance())
        assertNotNull(again)
        assertEquals(0L, db.heroDao().get(again!!)!!.totalXp)
    }

    @Test
    fun resettingActiveHeroSelectsMostRecentOtherHero() = runBlocking {
        val knight = db.addHero(CharacterClass.KNIGHT, "기사")
        val mage = db.addHero(CharacterClass.MAGE, "마법사")
        val priest = db.addHero(CharacterClass.PRIEST, "사제") // 지금 캐릭터
        db.heroDao().update(db.heroDao().get(knight)!!.copy(lastPlayedAt = 9_000))
        db.heroDao().update(db.heroDao().get(mage)!!.copy(lastPlayedAt = 5_000))

        assertTrue(repo.deleteHero(priest))
        assertEquals("가장 최근에 달린 캐릭터로", knight, repo.activeHero()?.id)
        assertEquals(knight, db.characterDao().get()!!.activeHeroId)

        // 마지막 캐릭터까지 지우면 캐릭터가 없다 (앱은 캐릭터 만들기 화면을 띄운다)
        assertTrue(repo.deleteHero(knight))
        assertTrue(repo.deleteHero(mage))
        assertTrue(db.heroDao().getAll().isEmpty())
        assertNull(db.characterDao().get()!!.activeHeroId)
        assertNull(repo.activeHero())
    }

    @Test
    fun cannotResetDuringRunOrUnknownHero() = runBlocking {
        val knight = db.addHero(CharacterClass.KNIGHT, "기사")
        db.activeRunDao().upsertState(
            ActiveRunEntity(
                startedAtWallClock = 0, activeMillis = 0, distanceMeters = 0.0, rejectedPoints = 0, flaggedDistanceMeters = 0.0,
                noStepFlaggedMeters = 0.0, playerLevel = 1, steps = null, splits = "", loot = "", updatedAt = 0,
            ),
        )
        assertFalse("진행 중인 러닝이 있으면 지우지 않는다", repo.deleteHero(knight))
        assertNotNull(db.heroDao().get(knight))
        db.activeRunDao().deleteState()
        assertFalse(repo.deleteHero(knight + 100))
        assertTrue(cloud.calls.isEmpty())
    }

    @Test
    fun existingDuplicateClassHeroesCanBeCleanedUp() = runBlocking {
        // 예전 버전에서 같은 직업(기사)을 두 명 만든 계정
        val first = db.addHero(CharacterClass.KNIGHT, "기사1")
        val second = db.addHero(CharacterClass.KNIGHT, "기사2")
        assertNull("중복이 남아 있는 동안 기사를 더 만들 수 없다", repo.createHero("기사3", CharacterClass.KNIGHT, Appearance()))
        assertTrue(repo.deleteHero(second))
        assertEquals(listOf(first), db.heroDao().getAll().map { it.id })
        assertNull("하나만 남아도 같은 직업은 만들 수 없다", repo.createHero("기사3", CharacterClass.KNIGHT, Appearance()))
    }
}
