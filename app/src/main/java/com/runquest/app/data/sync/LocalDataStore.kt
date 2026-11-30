package com.runquest.app.data.sync

import androidx.room.withTransaction
import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.db.RunEntity
import com.runquest.app.data.db.toPointEntities
import com.runquest.app.data.db.toSegments
import com.runquest.app.data.db.toSplitEntities
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.Split
import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.sync.DataSummary

/** 러닝 1회 + 경로 + 1km 구간 + 달린 캐릭터의 uuid (기기마다 id 가 달라 클라우드에는 uuid 로 저장) */
data class RunRecord(
    val run: RunEntity,
    val segments: List<List<LatLng>>,
    val splits: List<Split> = emptyList(),
    val heroUuid: String? = null,
)

/** 아이템 + 가진 캐릭터의 uuid */
data class ItemRecord(val item: ItemEntity, val heroUuid: String?)

/** 로컬 DB 전체 (클라우드 업로드·다운로드 단위) */
data class LocalSnapshot(
    val character: CharacterEntity?,
    val runs: List<RunRecord>,
    val items: List<ItemRecord>,
    val quests: List<QuestCompletionEntity>,
    val achievements: List<AchievementEntity>,
    val heroes: List<HeroEntity> = emptyList(),
    /** 지금 고른 캐릭터의 uuid */
    val activeHeroUuid: String? = null,
)

/** 동기화에 필요한 로컬 DB 읽기·쓰기 모음 */
class LocalDataStore(private val db: AppDatabase) {
    private val runDao = db.runDao()
    private val itemDao = db.itemDao()
    private val characterDao = db.characterDao()
    private val progressDao = db.progressDao()
    private val heroDao = db.heroDao()
    private val active = com.runquest.app.data.repository.ActiveHeroSource(db)

    suspend fun character(): CharacterEntity? = characterDao.get()
    suspend fun heroes(): List<HeroEntity> = heroDao.getAll()
    suspend fun activeHero(): HeroEntity? = active.get()
    suspend fun heroUuid(heroId: Long?): String? = heroId?.let { heroDao.get(it)?.uuid }
    suspend fun hero(heroId: Long?): HeroEntity? = heroId?.let { heroDao.get(it) }
    suspend fun runs(): List<RunEntity> = runDao.getAll()
    suspend fun items(): List<ItemEntity> = itemDao.getAll()
    suspend fun items(ids: List<Long>): List<ItemEntity> = if (ids.isEmpty()) emptyList() else itemDao.getByIds(ids)
    suspend fun itemsFromRun(runId: Long): List<ItemEntity> = itemDao.getByRun(runId)
    suspend fun quests(): List<QuestCompletionEntity> = progressDao.getQuestCompletions()
    suspend fun achievements(): List<AchievementEntity> = progressDao.getAchievements()

    suspend fun runRecord(id: Long): RunRecord? {
        val run = runDao.getById(id) ?: return null
        return RunRecord(run, runDao.getPoints(id).toSegments(), runDao.getSplits(id).map { it.toSplit() }, heroUuid(run.heroId))
    }

    suspend fun snapshot(): LocalSnapshot = db.withTransaction {
        val heroes = heroDao.getAll()
        val uuidById = heroes.associate { it.id to it.uuid }
        LocalSnapshot(
            character = characterDao.get(),
            runs = runDao.getAll().map {
                RunRecord(it, runDao.getPoints(it.id).toSegments(), runDao.getSplits(it.id).map { s -> s.toSplit() }, uuidById[it.heroId])
            },
            items = itemDao.getAll().map { ItemRecord(it, uuidById[it.heroId]) },
            quests = progressDao.getQuestCompletions(),
            achievements = progressDao.getAchievements(),
            heroes = heroes,
            activeHeroUuid = active.get()?.uuid,
        )
    }

    suspend fun summary(): DataSummary {
        val character = characterDao.get()
        val runs = runDao.getAll()
        val heroes = heroDao.getAll()
        // 캐릭터별 경험치의 합 (v0.3 이하에서 아직 캐릭터를 만들지 않았으면 예전 단일 캐릭터 값)
        val xp = heroes.sumOf { it.totalXp } + (character?.totalXp ?: 0L)
        return DataSummary(
            totalXp = xp,
            level = (heroes.maxOfOrNull { it.level } ?: LevelSystem.levelInfo(character?.totalXp ?: 0L).level),
            runCount = runs.size,
            totalDistanceMeters = runs.sumOf { it.distanceMeters },
            itemCount = itemDao.getAll().size,
        )
    }

    /** 로컬 DB 를 [snapshot] 으로 통째로 바꾼다. 아이템의 sourceRunId 는 새로 부여된 러닝 id 로 다시 연결한다. */
    suspend fun replaceAll(snapshot: LocalSnapshot) = db.withTransaction {
        clearAllInTransaction()
        val heroIdByUuid = snapshot.heroes.associate { it.uuid to heroDao.insert(it.copy(id = 0)) }
        snapshot.character?.let {
            characterDao.upsert(it.copy(id = CharacterEntity.SINGLETON_ID, activeHeroId = snapshot.activeHeroUuid?.let(heroIdByUuid::get)))
        }
        val idByUuid = HashMap<String, Long>()
        snapshot.runs.forEach { record ->
            val newId = runDao.insert(record.run.copy(id = 0, heroId = record.heroUuid?.let(heroIdByUuid::get)))
            idByUuid[record.run.uuid] = newId
            runDao.insertPoints(record.segments.toPointEntities(newId))
            runDao.insertSplits(record.splits.toSplitEntities(newId))
        }
        itemDao.insertAll(
            snapshot.items.map { (item, heroUuid) ->
                item.copy(id = 0, sourceRunId = item.sourceRunUuid?.let(idByUuid::get), heroId = heroUuid?.let(heroIdByUuid::get))
            },
        )
        progressDao.insertQuestCompletions(snapshot.quests)
        progressDao.insertAchievements(snapshot.achievements)
    }

    /** 로그아웃·계정 삭제 시 이 기기의 데이터를 모두 지운다. */
    suspend fun clearAll() = db.withTransaction { clearAllInTransaction() }

    private suspend fun clearAllInTransaction() {
        runDao.deleteAll() // run_points 는 외래키 CASCADE 로 함께 삭제
        itemDao.deleteAll()
        characterDao.deleteAll()
        heroDao.deleteAll()
        progressDao.deleteAllQuestCompletions()
        progressDao.deleteAllAchievements()
    }
}
