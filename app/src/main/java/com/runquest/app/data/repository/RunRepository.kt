package com.runquest.app.data.repository

import com.runquest.app.domain.Dungeons
import android.util.Log
import androidx.room.withTransaction
import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.db.RunEntity
import com.runquest.app.data.db.RunSplitEntity
import com.runquest.app.data.db.toPointEntities
import com.runquest.app.data.db.toSegments
import com.runquest.app.data.db.toSplitEntities
import com.runquest.app.domain.Split
import com.runquest.app.data.sync.CloudSync
import com.runquest.app.data.sync.NoOpCloudSync
import com.runquest.app.domain.CalorieCalculator
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.Drop
import com.runquest.app.domain.Raid
import kotlin.random.Random
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.Combat
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.ExperienceCalculator
import com.runquest.app.domain.PersonalBests
import com.runquest.app.domain.RewardCalculator
import com.runquest.app.domain.RewardOutcome
import com.runquest.app.domain.RunRecordInput
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.ZoneId

/**
 * 러닝 기록 저장과 보상(경험치·퀘스트·업적) 지급을 담당한다.
 * 보상 계산 로직 자체는 도메인의 [RewardCalculator] 에 있고, 여기서는 DB 반영만 한다.
 */
class RunRepository(
    private val db: AppDatabase,
    private val cloudSync: CloudSync = NoOpCloudSync,
    private val random: Random = Random.Default,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val runDao = db.runDao()
    private val characterDao = db.characterDao()
    private val progressDao = db.progressDao()
    private val itemDao = db.itemDao()
    private val activeRunDao = db.activeRunDao()
    private val heroDao = db.heroDao()
    private val active = ActiveHeroSource(db)

    /** 지금 캐릭터의 러닝 기록 */
    fun observeRuns(): Flow<List<RunEntity>> = active.follow(emptyList()) { runDao.observeByHero(it) }

    /** 모든 캐릭터의 러닝 기록 (계정 공통: 퀘스트·업적) */
    fun observeAllRuns(): Flow<List<RunEntity>> = runDao.observeAll()

    fun observeRun(id: Long): Flow<RunEntity?> = runDao.observeById(id)

    suspend fun getRoute(runId: Long): List<List<LatLng>> = runDao.getPoints(runId).toSegments()

    /** 1km 구간 기록 (v0.2.0 이전 기록은 비어 있음) */
    suspend fun getSplits(runId: Long): List<Split> = runDao.getSplits(runId).map { it.toSplit() }

    /** 통계·최고 기록용: 지금 캐릭터의 러닝과 구간 */
    fun observeRecordInputs(): Flow<List<RunRecordInput>> = active.follow(emptyList()) { heroId ->
        combine(runDao.observeByHero(heroId), runDao.observeSplitsByHero(heroId)) { runs, splits -> toRecordInputs(runs, splits) }
    }

    private suspend fun recordInputs(heroId: Long): List<RunRecordInput> =
        toRecordInputs(runDao.getByHero(heroId), runDao.getSplitsByHero(heroId))

    private fun toRecordInputs(runs: List<RunEntity>, splits: List<RunSplitEntity>): List<RunRecordInput> {
        val byRun = splits.groupBy({ it.runId }, { it.toSplit() })
        return runs.map { RunRecordInput(it.id, it.startedAt, it.endedAt, it.distanceMeters, it.activeMillis, byRun[it.id].orEmpty()) }
    }

    suspend fun deleteRun(id: Long) {
        val uuid = runDao.getById(id)?.uuid ?: return
        runDao.delete(id)
        cloudSync.runDeleted(uuid)
    }

    /**
     * 러닝을 저장하고 보상을 지급한 뒤 결과를 반환한다. 하나의 트랜잭션으로 처리하고, 끝나면 클라우드에 반영한다.
     * 진행 중 러닝 체크포인트도 같은 트랜잭션에서 지운다. 저장이 실패하면 체크포인트가 남아 러닝을 되돌릴 수 있고,
     * 저장이 성공하면 같은 러닝이 다시 복원되지 않는다.
     */
    suspend fun saveRun(run: CompletedRun): RewardOutcome {
        val (outcome, runId) = saveRunLocally(run)
        // 기기에는 이미 저장되었다. 클라우드 반영 실패가 저장 실패로 보이지 않게 한다 (다음 동기화 때 다시 올라간다).
        runCatching { cloudSync.runSaved(runId) }.onFailure { Log.w("RunRepository", "클라우드 반영 실패", it) }
        return outcome
    }

    private suspend fun saveRunLocally(run: CompletedRun): Pair<RewardOutcome, Long> = db.withTransaction {
        // 러닝은 지금 캐릭터의 것이다 (러닝 중에는 캐릭터를 바꿀 수 없다)
        val hero = active.get() ?: error("캐릭터가 없습니다")
        val earlier = recordInputs(hero.id)
        val xp = ExperienceCalculator.calculate(run.distanceMeters, run.activeMillis)
        val character = characterDao.get() ?: CharacterEntity()
        // 저장 시점의 몸무게로 계산해 기록에 고정한다 (나중에 몸무게를 바꿔도 과거 기록은 유지).
        val calories = character.toProfile()?.let {
            CalorieCalculator.kcal(it.weightKg, run.distanceMeters, run.activeMillis)
        }
        // 지금 캐릭터의 전투력 (직업·레벨·장비)
        val now = Instant.ofEpochMilli(run.endedAt)
        val level = hero.level
        val power = Combat.compute(
            hero.cls, level,
            ClassGrowth.baseStats(hero.cls, level) + Equipment.totalBonus(itemDao.getEquippedByHero(hero.id).map { it.toItem() }),
        ).combatPower
        // 주간 월드보스: 이번 주 총 거리(모든 캐릭터) × 지금 전투력
        val raid = Raid.hit(
            earlierRuns = runDao.getAll().map { it.toRaidInput() },
            distanceMeters = run.distanceMeters,
            combatPower = power,
            now = now,
            zone = zone(),
        )
        // 일일 던전: 오늘 모든 러닝의 피해(거리 × 그때 전투력)로 관문을 순서대로 돌파. 새로 돌파한 관문 보상은 이 러닝의 캐릭터에게
        val dungeonDamage = Raid.damage(run.distanceMeters, power).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val dungeon = Dungeons.hit(
            earlierRuns = runDao.getAll().map { it.toDungeonInput() },
            damage = dungeonDamage,
            level = level,
            now = now,
            zone = zone(),
            random = random,
        )
        val gold = run.drops.filterIsInstance<Drop.Gold>().sumOf { it.amount } + (dungeon?.reward?.gold ?: 0)
        val newItems = run.drops.filterIsInstance<Drop.NewItem>() + dungeon?.reward?.items.orEmpty()
        val runId = runDao.insert(
            RunEntity(
                startedAt = run.startedAt,
                endedAt = run.endedAt,
                distanceMeters = run.distanceMeters,
                activeMillis = run.activeMillis,
                xpEarned = xp.totalXp,
                paceMultiplier = xp.band.multiplier,
                rejectedPoints = run.rejectedPoints,
                flaggedDistanceMeters = run.flaggedDistanceMeters,
                caloriesKcal = calories,
                goldEarned = gold,
                itemsFound = newItems.size,
                steps = run.steps,
                heroId = hero.id,
                dungeonDamage = dungeonDamage,
                dungeonRefPower = dungeon?.after?.referencePower ?: 0,
                dungeonGates = dungeon?.after?.clearedCount ?: 0,
            ),
        )
        val runUuid = runDao.getById(runId)?.uuid
        itemDao.insertAll(
            newItems.map {
                ItemEntity(
                    templateId = it.templateId,
                    rarity = it.rarity.name,
                    level = it.level,
                    strength = it.stats.strength,
                    endurance = it.stats.endurance,
                    agility = it.stats.agility,
                    willpower = it.stats.willpower,
                    intelligence = it.stats.intelligence,
                    affix = it.affix?.id,
                    acquiredAt = run.endedAt,
                    sourceRunId = runId,
                    sourceRunUuid = runUuid,
                    heroId = hero.id,
                )
            },
        )
        runDao.insertPoints(run.segments.toPointEntities(runId))
        runDao.insertSplits(run.splits.toSplitEntities(runId))

        val outcome = RewardCalculator.compute(
            runXp = xp,
            totalXpBefore = hero.totalXp,
            allRuns = runDao.getAll().map { it.toSummary() },
            completedQuestKeys = progressDao.getQuestCompletions().map { it.questId to it.periodKey }.toSet(),
            unlockedAchievements = progressDao.getAchievements().map { it.id }.toSet(),
            now = now,
            zone = zone(),
            caloriesKcal = calories,
            drops = run.drops,
        ).copy(
            newRecords = PersonalBests.newRecords(
                previousBests = PersonalBests.compute(earlier),
                run = RunRecordInput(runId, run.startedAt, run.endedAt, run.distanceMeters, run.activeMillis, run.splits),
                hadEarlierRuns = earlier.isNotEmpty(),
            ),
            raid = raid,
            dungeon = dungeon,
        )

        progressDao.insertQuestCompletions(
            outcome.completedQuests.map {
                QuestCompletionEntity(it.id, outcome.completedQuestKeys.getValue(it.id), run.endedAt, it.rewardXp)
            },
        )
        progressDao.insertAchievements(outcome.newAchievements.map { AchievementEntity(it.id, run.endedAt) })
        heroDao.update(
            hero.copy(totalXp = outcome.totalXpAfter, gold = hero.gold + gold, stones = hero.stones + (dungeon?.reward?.stones ?: 0), lastPlayedAt = run.endedAt),
        )
        activeRunDao.deleteState()
        activeRunDao.deletePoints()
        outcome to runId
    }
}
