package com.runquest.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
}

@Dao
interface CharacterDao {
    @Query("SELECT * FROM character WHERE id = 1")
    fun observe(): Flow<CharacterEntity?>

    @Query("SELECT * FROM character WHERE id = 1")
    suspend fun get(): CharacterEntity?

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
}
