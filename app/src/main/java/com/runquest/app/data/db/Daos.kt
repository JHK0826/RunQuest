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
