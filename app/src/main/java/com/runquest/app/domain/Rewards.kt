package com.runquest.app.domain

import com.runquest.app.domain.model.RunSummary
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** 캐릭터 능력치. 레벨과 누적 기록에서 파생된다. */
data class CharacterStats(
    /** 힘: 누적 거리 */
    val strength: Int,
    /** 지구력: 최장 거리 */
    val endurance: Int,
    /** 민첩: 최고 페이스 */
    val agility: Int,
    /** 의지: 연속 러닝 일수 + 횟수 */
    val willpower: Int,
) {
    operator fun plus(o: CharacterStats) = CharacterStats(
        strength + o.strength, endurance + o.endurance, agility + o.agility, willpower + o.willpower,
    )

    /** 표시용 전투력 = 힘×4 + 지구력×3 + 민첩×3 + 의지×2 */
    val combatPower: Int get() = strength * 4 + endurance * 3 + agility * 3 + willpower * 2

    /** 0 이 아닌 능력치만 (라벨, 값) 으로 */
    fun nonZero(): List<Pair<String, Int>> = listOf(
        "힘" to strength, "지구력" to endurance, "민첩" to agility, "의지" to willpower,
    ).filter { it.second != 0 }

    companion object {
        private const val BASE = 10
        val ZERO = CharacterStats(0, 0, 0, 0)

        fun from(records: PlayerRecords): CharacterStats {
            val agilityBonus = records.bestPaceSecPerKm?.let { ((600.0 - it) / 10.0).coerceAtLeast(0.0) } ?: 0.0
            return CharacterStats(
                strength = BASE + (records.totalDistanceMeters / 1000.0).roundToInt() + records.level,
                endurance = BASE + (records.longestRunMeters / 1000.0 * 3).roundToInt() + records.level,
                agility = BASE + agilityBonus.roundToInt() + records.level,
                willpower = BASE + records.longestStreakDays * 3 + records.runCount + records.level,
            )
        }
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
) {
    val goldEarned: Int get() = drops.filterIsInstance<Drop.Gold>().sumOf { it.amount }
    val itemsFound: List<Drop.NewItem> get() = drops.filterIsInstance<Drop.NewItem>()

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
