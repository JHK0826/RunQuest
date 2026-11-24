package com.runquest.app.data.sync

import androidx.room.withTransaction
import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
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

/** 러닝 1회 + 경로 + 1km 구간 */
data class RunRecord(val run: RunEntity, val segments: List<List<LatLng>>, val splits: List<Split> = emptyList())

/** 로컬 DB 전체 (클라우드 업로드·다운로드 단위) */
data class LocalSnapshot(
    val character: CharacterEntity?,
    val runs: List<RunRecord>,
    val items: List<ItemEntity>,
    val quests: List<QuestCompletionEntity>,
    val achievements: List<AchievementEntity>,
)

/** 동기화에 필요한 로컬 DB 읽기·쓰기 모음 */
class LocalDataStore(private val db: AppDatabase) {
    private val runDao = db.runDao()
    private val itemDao = db.itemDao()
    private val characterDao = db.characterDao()
    private val progressDao = db.progressDao()

    suspend fun character(): CharacterEntity? = characterDao.get()
    suspend fun runs(): List<RunEntity> = runDao.getAll()
    suspend fun items(): List<ItemEntity> = itemDao.getAll()
    suspend fun items(ids: List<Long>): List<ItemEntity> = if (ids.isEmpty()) emptyList() else itemDao.getByIds(ids)
    suspend fun itemsFromRun(runId: Long): List<ItemEntity> = itemDao.getByRun(runId)
    suspend fun quests(): List<QuestCompletionEntity> = progressDao.getQuestCompletions()
    suspend fun achievements(): List<AchievementEntity> = progressDao.getAchievements()

    suspend fun runRecord(id: Long): RunRecord? {
        val run = runDao.getById(id) ?: return null
        return RunRecord(run, runDao.getPoints(id).toSegments(), runDao.getSplits(id).map { it.toSplit() })
    }

    suspend fun snapshot(): LocalSnapshot = db.withTransaction {
        LocalSnapshot(
            character = characterDao.get(),
            runs = runDao.getAll().map { RunRecord(it, runDao.getPoints(it.id).toSegments(), runDao.getSplits(it.id).map { s -> s.toSplit() }) },
            items = itemDao.getAll(),
            quests = progressDao.getQuestCompletions(),
            achievements = progressDao.getAchievements(),
        )
    }

    suspend fun summary(): DataSummary {
        val character = characterDao.get()
        val runs = runDao.getAll()
        val xp = character?.totalXp ?: 0L
        return DataSummary(
            totalXp = xp,
            level = LevelSystem.levelInfo(xp).level,
            runCount = runs.size,
            totalDistanceMeters = runs.sumOf { it.distanceMeters },
            itemCount = itemDao.getAll().size,
        )
    }

    /** 로컬 DB 를 [snapshot] 으로 통째로 바꾼다. 아이템의 sourceRunId 는 새로 부여된 러닝 id 로 다시 연결한다. */
    suspend fun replaceAll(snapshot: LocalSnapshot) = db.withTransaction {
        clearAllInTransaction()
        snapshot.character?.let { characterDao.upsert(it.copy(id = CharacterEntity.SINGLETON_ID)) }
        val idByUuid = HashMap<String, Long>()
        snapshot.runs.forEach { record ->
            val newId = runDao.insert(record.run.copy(id = 0))
            idByUuid[record.run.uuid] = newId
            runDao.insertPoints(record.segments.toPointEntities(newId))
            runDao.insertSplits(record.splits.toSplitEntities(newId))
        }
        itemDao.insertAll(snapshot.items.map { it.copy(id = 0, sourceRunId = it.sourceRunUuid?.let(idByUuid::get)) })
        progressDao.insertQuestCompletions(snapshot.quests)
        progressDao.insertAchievements(snapshot.achievements)
    }

    /** 로그아웃·계정 삭제 시 이 기기의 데이터를 모두 지운다. */
    suspend fun clearAll() = db.withTransaction { clearAllInTransaction() }

    private suspend fun clearAllInTransaction() {
        runDao.deleteAll() // run_points 는 외래키 CASCADE 로 함께 삭제
        itemDao.deleteAll()
        characterDao.deleteAll()
        progressDao.deleteAllQuestCompletions()
        progressDao.deleteAllAchievements()
    }
}
