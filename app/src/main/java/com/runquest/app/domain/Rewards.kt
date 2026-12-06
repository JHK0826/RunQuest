package com.runquest.app.domain

import com.runquest.app.domain.model.RunSummary
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** 능력치 종류 */
enum class StatType(val label: String) {
    STRENGTH("힘"), AGILITY("민첩"), INTELLIGENCE("지력"), WILLPOWER("의지"), ENDURANCE("지구력"),
}

/** 캐릭터 능력치 5종. 레벨에 따라 직업별로 오르고([ClassGrowth]), 장비 능력치가 더해진다. */
data class CharacterStats(
    val strength: Int,
    val endurance: Int,
    val agility: Int,
    val willpower: Int,
    val intelligence: Int = 0,
) {
    operator fun plus(o: CharacterStats) = CharacterStats(
        strength + o.strength, endurance + o.endurance, agility + o.agility, willpower + o.willpower, intelligence + o.intelligence,
    )

    operator fun minus(o: CharacterStats) = CharacterStats(
        strength - o.strength, endurance - o.endurance, agility - o.agility, willpower - o.willpower, intelligence - o.intelligence,
    )

    operator fun get(type: StatType): Int = when (type) {
        StatType.STRENGTH -> strength
        StatType.AGILITY -> agility
        StatType.INTELLIGENCE -> intelligence
        StatType.WILLPOWER -> willpower
        StatType.ENDURANCE -> endurance
    }

    /** 0 이 아닌 능력치만 (라벨, 값) 으로 */
    fun nonZero(): List<Pair<String, Int>> = StatType.entries.map { it.label to this[it] }.filter { it.second != 0 }

    companion object {
        val ZERO = CharacterStats(0, 0, 0, 0, 0)

        fun of(values: Map<StatType, Int>) = CharacterStats(
            strength = values[StatType.STRENGTH] ?: 0,
            endurance = values[StatType.ENDURANCE] ?: 0,
            agility = values[StatType.AGILITY] ?: 0,
            willpower = values[StatType.WILLPOWER] ?: 0,
            intelligence = values[StatType.INTELLIGENCE] ?: 0,
        )
    }
}

/** 러닝 1회를 마친 뒤 받는 보상 결과 */
data class RewardOutcome(
    val runXp: XpBreakdown,
    val completedQuests: List<QuestDefinition>,
    /** 이번에 완료된 퀘스트의 기간 키 (questId → periodKey) */
    val completedQuestKeys: Map<String, String>,
    val questXp: Int,
    val totalXpBefore: Long,
    val totalXpAfter: Long,
    val levelBefore: Int,
    val levelAfter: Int,
    val newAchievements: List<AchievementDefinition>,
    /** 이번 러닝 소모 칼로리. 신체 정보가 없으면 null. */
    val caloriesKcal: Double? = null,
    /** 이번 러닝 중 떨어진 골드·아이템 */
    val drops: List<Drop> = emptyList(),
    /** 이번 러닝으로 세운 최고 기록 */
    val newRecords: List<NewRecord> = emptyList(),
    /** 주간 월드보스에게 준 피해 */
    val raid: RaidHit? = null,
    /** 이번 러닝에 방문한 거점 (거점 골드·알도 [drops] 에 들어 있다) */
    val stopVisits: List<StopVisit> = emptyList(),
    /** 이번 러닝으로 부화한 펫 */
    val hatched: List<Pet> = emptyList(),
) {
    val goldEarned: Int get() = drops.filterIsInstance<Drop.Gold>().sumOf { it.amount }
    val itemsFound: List<Drop.NewItem> get() = drops.filterIsInstance<Drop.NewItem>()

    /** 이번 러닝에서 얻은 알의 등급 */
    val eggsFound: List<Rarity> get() = drops.filterIsInstance<Drop.Egg>().map { it.rarity }

    val xpGained: Int get() = runXp.totalXp + questXp
    val leveledUp: Boolean get() = levelAfter > levelBefore
}

/**
 * 러닝 종료 시 경험치·퀘스트·업적 보상을 한 번에 계산한다 (DB 와 무관한 순수 함수).
 */
object RewardCalculator {
    /**
     * @param runXp 이번 러닝으로 얻은 경험치
     * @param allRuns 이번 러닝을 포함한 전체 러닝 기록
     * @param completedQuestKeys 이미 보상을 받은 (questId, periodKey) 목록
     * @param unlockedAchievements 이미 해금된 업적 id
     * @param caloriesKcal 이번 러닝 소모 칼로리 (결과 표시용, [allRuns] 에도 반영되어 있어야 함)
     */
    fun compute(
        runXp: XpBreakdown,
        totalXpBefore: Long,
        allRuns: List<RunSummary>,
        completedQuestKeys: Set<Pair<String, String>>,
        unlockedAchievements: Set<String>,
        now: Instant,
        zone: ZoneId,
        caloriesKcal: Double? = null,
        drops: List<Drop> = emptyList(),
    ): RewardOutcome {
        val newlyCompleted = QuestEngine.allProgress(allRuns, now, zone)
            .filter { it.completed }
            .map { it.quest }
            .filter { (it.id to QuestEngine.periodKey(it.period, now, zone)) !in completedQuestKeys }
        val questXp = newlyCompleted.sumOf { it.rewardXp }

        val totalAfter = totalXpBefore + runXp.totalXp + questXp
        val levelBefore = LevelSystem.levelInfo(totalXpBefore).level
        val levelAfter = LevelSystem.levelInfo(totalAfter).level

        val records = PlayerRecords.from(allRuns, levelAfter, zone)
        val newAchievements = AchievementEngine.newlyUnlocked(records, unlockedAchievements)

        return RewardOutcome(
            runXp = runXp,
            completedQuests = newlyCompleted,
            completedQuestKeys = newlyCompleted.associate { it.id to QuestEngine.periodKey(it.period, now, zone) },
            questXp = questXp,
            totalXpBefore = totalXpBefore,
            totalXpAfter = totalAfter,
            levelBefore = levelBefore,
            levelAfter = levelAfter,
            newAchievements = newAchievements,
            caloriesKcal = caloriesKcal,
            drops = drops,
        )
    }
}
