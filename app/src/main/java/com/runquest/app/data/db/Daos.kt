package com.runquest.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface RunDao {
    @Update
    suspend fun update(run: RunEntity)

    @Insert
    suspend fun insert(run: RunEntity): Long

    @Insert
    suspend fun insertPoints(points: List<RunPointEntity>)

    @Query("SELECT * FROM runs ORDER BY startedAt DESC")
    fun observeAll(): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs ORDER BY startedAt DESC")
    suspend fun getAll(): List<RunEntity>

    @Query("SELECT * FROM runs WHERE id = :id")
    fun observeById(id: Long): Flow<RunEntity?>

    @Query("SELECT * FROM run_points WHERE runId = :runId ORDER BY segment, seq")
    suspend fun getPoints(runId: Long): List<RunPointEntity>

    @Query("DELETE FROM runs WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM runs WHERE id = :id")
    suspend fun getById(id: Long): RunEntity?

    @Insert
    suspend fun insertSplits(splits: List<RunSplitEntity>)

    @Query("SELECT * FROM run_splits WHERE runId = :runId ORDER BY idx")
    suspend fun getSplits(runId: Long): List<RunSplitEntity>

    /** 모든 러닝의 구간 (최고 기록 계산용) */
    @Query("SELECT * FROM run_splits ORDER BY runId, idx")
    suspend fun getAllSplits(): List<RunSplitEntity>

    @Query("SELECT * FROM run_splits ORDER BY runId, idx")
    fun observeAllSplits(): Flow<List<RunSplitEntity>>

    @Query("DELETE FROM runs")
    suspend fun deleteAll()

    @Query("SELECT * FROM runs WHERE heroId = :heroId ORDER BY startedAt DESC")
    fun observeByHero(heroId: Long): Flow<List<RunEntity>>

    @Query("SELECT * FROM runs WHERE heroId = :heroId ORDER BY startedAt DESC")
    suspend fun getByHero(heroId: Long): List<RunEntity>

    @Query("SELECT s.* FROM run_splits s JOIN runs r ON r.id = s.runId WHERE r.heroId = :heroId ORDER BY s.runId, s.idx")
    fun observeSplitsByHero(heroId: Long): Flow<List<RunSplitEntity>>

    @Query("SELECT s.* FROM run_splits s JOIN runs r ON r.id = s.runId WHERE r.heroId = :heroId ORDER BY s.runId, s.idx")
    suspend fun getSplitsByHero(heroId: Long): List<RunSplitEntity>

    /** v6 이전 기록(캐릭터 없음)을 [heroId] 로 옮긴다 */
    @Query("UPDATE runs SET heroId = :heroId WHERE heroId IS NULL")
    suspend fun adoptOrphans(heroId: Long)

    @Query("SELECT uuid FROM runs WHERE heroId = :heroId")
    suspend fun uuidsByHero(heroId: Long): List<String>

    /** 캐릭터 초기화: 그 캐릭터의 러닝·경로·구간을 지운다 */
    @Query("DELETE FROM run_points WHERE runId IN (SELECT id FROM runs WHERE heroId = :heroId)")
    suspend fun deletePointsByHero(heroId: Long)

    @Query("DELETE FROM run_splits WHERE runId IN (SELECT id FROM runs WHERE heroId = :heroId)")
    suspend fun deleteSplitsByHero(heroId: Long)

    @Query("DELETE FROM runs WHERE heroId = :heroId")
    suspend fun deleteByHero(heroId: Long)
}

@Dao
interface HeroDao {
    @Query("SELECT * FROM heroes ORDER BY createdAt, id")
    fun observeAll(): Flow<List<HeroEntity>>

    @Query("SELECT * FROM heroes ORDER BY createdAt, id")
    suspend fun getAll(): List<HeroEntity>

    @Query("SELECT * FROM heroes WHERE id = :id")
    suspend fun get(id: Long): HeroEntity?

    @Insert
    suspend fun insert(hero: HeroEntity): Long

    @Insert
    suspend fun insertAll(heroes: List<HeroEntity>): List<Long>

    @Update
    suspend fun update(hero: HeroEntity)

    @Query("DELETE FROM heroes")
    suspend fun deleteAll()

    @Query("DELETE FROM heroes WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CharacterDao {
    @Query("SELECT * FROM character WHERE id = 1")
    fun observe(): Flow<CharacterEntity?>

    @Query("SELECT * FROM character WHERE id = 1")
    suspend fun get(): CharacterEntity?

    @Query("DELETE FROM character")
    suspend fun deleteAll()

    @Upsert
    suspend fun upsert(character: CharacterEntity)
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM quest_completions")
    fun observeQuestCompletions(): Flow<List<QuestCompletionEntity>>

    @Query("SELECT * FROM quest_completions")
    suspend fun getQuestCompletions(): List<QuestCompletionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestCompletions(items: List<QuestCompletionEntity>)

    @Query("SELECT * FROM achievements")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievements")
    suspend fun getAchievements(): List<AchievementEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAchievements(items: List<AchievementEntity>)

    @Query("DELETE FROM quest_completions")
    suspend fun deleteAllQuestCompletions()

    @Query("DELETE FROM achievements")
    suspend fun deleteAllAchievements()
}

@Dao
interface ItemDao {
    @Query("SELECT * FROM items ORDER BY acquiredAt DESC, id DESC")
    fun observeAll(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE sourceRunId = :runId ORDER BY id")
    fun observeByRun(runId: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun get(id: Long): ItemEntity?

    @Query("SELECT * FROM items WHERE equipped = 1")
    suspend fun getEquipped(): List<ItemEntity>

    @Query("SELECT * FROM items ORDER BY id")
    suspend fun getAll(): List<ItemEntity>

    @Query("SELECT * FROM items WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<ItemEntity>

    @Query("SELECT * FROM items WHERE sourceRunId = :runId")
    suspend fun getByRun(runId: Long): List<ItemEntity>

    @Query("DELETE FROM items")
    suspend fun deleteAll()

    @Insert
    suspend fun insertAll(items: List<ItemEntity>)

    @Update
    suspend fun update(item: ItemEntity)

    @Query("UPDATE items SET equipped = 0 WHERE id IN (:ids)")
    suspend fun unequip(ids: List<Long>)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE items SET locked = :locked WHERE id = :id")
    suspend fun setLocked(id: Long, locked: Boolean)

    @Query("SELECT * FROM items WHERE heroId = :heroId ORDER BY acquiredAt DESC, id DESC")
    fun observeByHero(heroId: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE heroId = :heroId AND equipped = 1")
    suspend fun getEquippedByHero(heroId: Long): List<ItemEntity>

    /** v6 이전 아이템(캐릭터 없음)을 [heroId] 로 옮긴다 */
    @Query("UPDATE items SET heroId = :heroId WHERE heroId IS NULL")
    suspend fun adoptOrphans(heroId: Long)

    @Query("SELECT uuid FROM items WHERE heroId = :heroId")
    suspend fun uuidsByHero(heroId: Long): List<String>

    @Query("DELETE FROM items WHERE heroId = :heroId")
    suspend fun deleteByHero(heroId: Long)
}

@Dao
interface ActiveRunDao {
    @Upsert
    suspend fun upsertState(state: ActiveRunEntity)

    @Insert
    suspend fun insertPoints(points: List<ActiveRunPointEntity>)

    @Query("SELECT * FROM active_run WHERE id = 1")
    suspend fun getState(): ActiveRunEntity?

    @Query("SELECT * FROM active_run_points ORDER BY seq")
    suspend fun getPoints(): List<ActiveRunPointEntity>

    @Query("DELETE FROM active_run")
    suspend fun deleteState()

    @Query("DELETE FROM active_run_points")
    suspend fun deletePoints()
}

@Dao
interface PetDao {
    @Query("SELECT * FROM pets WHERE heroId = :heroId ORDER BY acquiredAt DESC, id DESC")
    fun observeByHero(heroId: Long): Flow<List<PetEntity>>

    @Query("SELECT * FROM pets WHERE heroId = :heroId ORDER BY acquiredAt DESC, id DESC")
    suspend fun getByHero(heroId: Long): List<PetEntity>

    @Query("SELECT * FROM pets WHERE heroId = :heroId AND companion = 1 ORDER BY id LIMIT 1")
    fun observeCompanion(heroId: Long): Flow<PetEntity?>

    @Query("SELECT * FROM pets WHERE heroId = :heroId AND companion = 1 ORDER BY id LIMIT 1")
    suspend fun getCompanion(heroId: Long): PetEntity?

    @Query("SELECT * FROM pets ORDER BY id")
    suspend fun getAll(): List<PetEntity>

    @Query("SELECT * FROM pets WHERE id = :id")
    suspend fun get(id: Long): PetEntity?

    @Query("SELECT * FROM pets WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<Long>): List<PetEntity>

    @Insert
    suspend fun insert(pet: PetEntity): Long

    @Insert
    suspend fun insertAll(pets: List<PetEntity>): List<Long>

    @Update
    suspend fun update(pet: PetEntity)

    @Query("SELECT id FROM pets WHERE heroId = :heroId AND companion = 1")
    suspend fun companionIds(heroId: Long): List<Long>

    /** 캐릭터의 동행 펫을 모두 해제한다 */
    @Query("UPDATE pets SET companion = 0 WHERE heroId = :heroId AND companion = 1")
    suspend fun clearCompanion(heroId: Long)

    @Query("DELETE FROM pets WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM pets")
    suspend fun deleteAll()

    @Query("SELECT * FROM eggs WHERE heroId = :heroId ORDER BY acquiredAt, id")
    fun observeEggsByHero(heroId: Long): Flow<List<EggEntity>>

    @Query("SELECT * FROM eggs WHERE heroId = :heroId ORDER BY acquiredAt, id")
    suspend fun getEggsByHero(heroId: Long): List<EggEntity>

    @Query("SELECT * FROM eggs ORDER BY id")
    suspend fun getAllEggs(): List<EggEntity>

    @Insert
    suspend fun insertEggs(eggs: List<EggEntity>): List<Long>

    @Update
    suspend fun updateEggs(eggs: List<EggEntity>)

    @Query("DELETE FROM eggs WHERE id IN (:ids)")
    suspend fun deleteEggs(ids: List<Long>)

    @Query("DELETE FROM eggs")
    suspend fun deleteAllEggs()

    @Query("SELECT uuid FROM pets WHERE heroId = :heroId")
    suspend fun uuidsByHero(heroId: Long): List<String>

    @Query("DELETE FROM pets WHERE heroId = :heroId")
    suspend fun deleteByHero(heroId: Long)

    @Query("SELECT uuid FROM eggs WHERE heroId = :heroId")
    suspend fun eggUuidsByHero(heroId: Long): List<String>

    @Query("DELETE FROM eggs WHERE heroId = :heroId")
    suspend fun deleteEggsByHero(heroId: Long)
}

@Dao
interface StopVisitDao {
    /** [dayKey] 날짜에 보상을 받은 거점 ID */
    @Query("SELECT stopId FROM stop_visits WHERE dayKey = :dayKey")
    suspend fun stopIdsOn(dayKey: String): List<String>

    @Query("SELECT * FROM stop_visits ORDER BY visitedAt")
    fun observeAll(): Flow<List<StopVisitEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(visits: List<StopVisitEntity>)

    /** [dayKey] 보다 앞선 날짜의 기록을 지운다 (yyyy-MM-dd 라 문자열 비교가 날짜 비교와 같다) */
    @Query("DELETE FROM stop_visits WHERE dayKey < :dayKey")
    suspend fun deleteBefore(dayKey: String)

    @Query("DELETE FROM stop_visits")
    suspend fun deleteAll()
}
