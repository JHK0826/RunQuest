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
