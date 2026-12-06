package com.runquest.app.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.EggEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.db.StopVisitEntity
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
import com.runquest.app.domain.ExperienceCalculator
import com.runquest.app.domain.Hatchery
import com.runquest.app.domain.Loadout
import com.runquest.app.domain.Pet
import com.runquest.app.domain.StopDay
import com.runquest.app.domain.PersonalBests
import com.runquest.app.domain.RewardCalculator
import com.runquest.app.domain.RewardOutcome
import com.runquest.app.domain.RunRecordInput
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/**
 * 러닝 기록 저장과 보상(경험치·퀘스트·업적) 지급을 담당한다.
 * 보상 계산 로직 자체는 도메인의 [RewardCalculator] 에 있고, 여기서는 DB 반영만 한다.
 */
class RunRepository(
    private val db: AppDatabase,
    private val cloudSync: CloudSync = NoOpCloudSync,
    /** 부화하는 펫의 종 추첨 */
    private val random: Random = Random.Default,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val runDao = db.runDao()
    private val characterDao = db.characterDao()
    private val progressDao = db.progressDao()
    private val itemDao = db.itemDao()
    private val activeRunDao = db.activeRunDao()
    private val heroDao = db.heroDao()
    private val petDao = db.petDao()
    private val stopVisitDao = db.stopVisitDao()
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
        val saved = saveRunLocally(run)
        // 기기에는 이미 저장되었다. 클라우드 반영 실패가 저장 실패로 보이지 않게 한다 (다음 동기화 때 다시 올라간다).
        runCatching {
            cloudSync.runSaved(saved.runId) // 러닝·아이템·캐릭터·펫·알
            if (saved.hatchedEggUuids.isNotEmpty()) cloudSync.eggsDeleted(saved.hatchedEggUuids)
        }.onFailure { Log.w("RunRepository", "클라우드 반영 실패", it) }
        return saved.outcome
    }

    private class SavedRun(val outcome: RewardOutcome, val runId: Long, val hatchedEggUuids: List<String>)

    private suspend fun saveRunLocally(run: CompletedRun): SavedRun = db.withTransaction {
        // 러닝은 지금 캐릭터의 것이다 (러닝 중에는 캐릭터를 바꿀 수 없다)
        val hero = active.get() ?: error("캐릭터가 없습니다")
        val earlier = recordInputs(hero.id)
        val xp = ExperienceCalculator.calculate(run.distanceMeters, run.activeMillis)
        val character = characterDao.get() ?: CharacterEntity()
        // 저장 시점의 몸무게로 계산해 기록에 고정한다 (나중에 몸무게를 바꿔도 과거 기록은 유지).
        val calories = character.toProfile()?.let {
            CalorieCalculator.kcal(it.weightKg, run.distanceMeters, run.activeMillis)
        }
        // 지금 캐릭터의 전투력 (직업·레벨·장비·동행 펫)
        val now = Instant.ofEpochMilli(run.endedAt)
        val level = hero.level
        val power = Loadout.combatPower(
            hero.cls, level, itemDao.getEquippedByHero(hero.id).map { it.toItem() }, petDao.getCompanion(hero.id)?.toPet(),
        )
        // 주간 월드보스: 이번 주 총 거리(모든 캐릭터) × 지금 전투력
        val raid = Raid.hit(
            earlierRuns = runDao.getAll().map { it.toRaidInput() },
            distanceMeters = run.distanceMeters,
            combatPower = power,
            now = now,
            zone = zone(),
        )
        // 일일 던전은 러닝 저장 때가 아니라 던전 탭에서 입장해 전투할 때 오늘 기록으로 계산한다 (DungeonRepository)
        val gold = run.drops.filterIsInstance<Drop.Gold>().sumOf { it.amount }
        val newItems = run.drops.filterIsInstance<Drop.NewItem>()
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
        )
        val hatched = growEggs(hero.id, run, outcome.levelAfter)
        recordStopVisits(run)

        progressDao.insertQuestCompletions(
            outcome.completedQuests.map {
                QuestCompletionEntity(it.id, outcome.completedQuestKeys.getValue(it.id), run.endedAt, it.rewardXp)
            },
        )
        progressDao.insertAchievements(outcome.newAchievements.map { AchievementEntity(it.id, run.endedAt) })
        heroDao.update(
            hero.copy(totalXp = outcome.totalXpAfter, gold = hero.gold + gold, lastPlayedAt = run.endedAt),
        )
        activeRunDao.deleteState()
        activeRunDao.deletePoints()
        SavedRun(outcome.copy(stopVisits = run.stopVisits, hatched = hatched.map { it.first }), runId, hatched.map { it.second })
    }

    /**
     * 펫 알: 가진 알에 이번 거리를 더하고, 이번에 얻은 알은 얻은 지점 이후의 거리부터 센다.
     * 거리를 채운 알은 부화시켜 펫(종 무작위, 등급 = 알 등급, 레벨 = 러닝 후 레벨)으로 바꾼다.
     * @return 부화한 펫과 그 알의 uuid (클라우드에서 지울 것)
     */
    private suspend fun growEggs(heroId: Long, run: CompletedRun, level: Int): List<Pair<Pet, String>> {
        val existing = petDao.getEggsByHero(heroId)
        if (existing.isNotEmpty()) petDao.updateEggs(existing.map { it.copy(progressMeters = it.progressMeters + run.distanceMeters) })
        val found = run.stopVisits.mapNotNull { visit ->
            visit.egg?.let {
                EggEntity(
                    heroId = heroId, rarity = it.name, acquiredAt = run.endedAt,
                    progressMeters = (run.distanceMeters - visit.atDistanceMeters).coerceAtLeast(0.0),
                )
            }
        }
        if (found.isNotEmpty()) petDao.insertEggs(found)
        val ready = petDao.getEggsByHero(heroId).filter { it.toEgg().ready }
        if (ready.isEmpty()) return emptyList()
        petDao.deleteEggs(ready.map { it.id })
        return ready.map { egg ->
            val pet = Hatchery.hatch(egg.toEgg(), level, random, run.endedAt)
            val id = petDao.insert(PetEntity.from(pet, heroId))
            pet.copy(id = id) to egg.uuid
        }
    }

    /** 거점 방문 기록 (하루 한 번 판정용, 종료 시각의 날짜). 어제보다 오래된 기록은 지운다. */
    private suspend fun recordStopVisits(run: CompletedRun) {
        val date = Instant.ofEpochMilli(run.endedAt).atZone(zone()).toLocalDate()
        if (run.stopVisits.isNotEmpty()) {
            val dayKey = StopDay.key(Instant.ofEpochMilli(run.endedAt), zone())
            stopVisitDao.insertAll(run.stopVisits.map { StopVisitEntity(it.stopId, dayKey, run.endedAt) })
        }
        stopVisitDao.deleteBefore(date.minusDays(1).toString())
    }
}
