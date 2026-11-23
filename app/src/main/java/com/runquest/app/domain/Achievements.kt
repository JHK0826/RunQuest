package com.runquest.app.domain

import com.runquest.app.domain.model.RunSummary
import java.time.Instant
import java.time.ZoneId

/** 전체 러닝 기록에서 계산한 개인 기록. 업적 판정과 캐릭터 능력치에 사용한다. */
data class PlayerRecords(
    val totalDistanceMeters: Double = 0.0,
    val totalActiveMillis: Long = 0L,
    val runCount: Int = 0,
    val longestRunMeters: Double = 0.0,
    /** 1km 이상 러닝 중 최고 평균 페이스(초/km). 없으면 null. */
    val bestPaceSecPerKm: Double? = null,
    /** 하루도 빠짐없이 달린 최장 연속 일수 */
    val longestStreakDays: Int = 0,
    val level: Int = 1,
    val totalCaloriesKcal: Double = 0.0,
    val maxRunCaloriesKcal: Double = 0.0,
) {
    companion object {
        fun from(runs: List<RunSummary>, level: Int, zone: ZoneId): PlayerRecords {
            if (runs.isEmpty()) return PlayerRecords(level = level)
            val best = runs.filter { it.distanceMeters >= 1_000.0 }.mapNotNull { it.paceSecPerKm }.minOrNull()
            return PlayerRecords(
                totalDistanceMeters = runs.sumOf { it.distanceMeters },
                totalActiveMillis = runs.sumOf { it.activeMillis },
                runCount = runs.size,
                longestRunMeters = runs.maxOf { it.distanceMeters },
                bestPaceSecPerKm = best,
                longestStreakDays = longestStreak(runs, zone),
                level = level,
                totalCaloriesKcal = runs.sumOf { it.caloriesKcal },
                maxRunCaloriesKcal = runs.maxOf { it.caloriesKcal },
            )
        }

        fun longestStreak(runs: List<RunSummary>, zone: ZoneId): Int {
            val days = runs.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }.distinct().sorted()
            if (days.isEmpty()) return 0
            var best = 1
            var current = 1
            for (i in 1 until days.size) {
                current = if (days[i - 1].plusDays(1) == days[i]) current + 1 else 1
                best = maxOf(best, current)
            }
            return best
        }
    }
}

sealed interface AchievementCondition {
    data class TotalDistance(val meters: Double) : AchievementCondition
    data class RunCount(val count: Int) : AchievementCondition
    data class SingleRunDistance(val meters: Double) : AchievementCondition
    data class BestPace(val secPerKm: Double) : AchievementCondition
    data class Streak(val days: Int) : AchievementCondition
    data class Level(val level: Int) : AchievementCondition
    data class TotalCalories(val kcal: Double) : AchievementCondition
    data class SingleRunCalories(val kcal: Double) : AchievementCondition
}

data class AchievementDefinition(
    val id: String,
    val title: String,
    val description: String,
    val emoji: String,
    val condition: AchievementCondition,
)

object AchievementCatalog {
    val all: List<AchievementDefinition> = listOf(
        AchievementDefinition("first_run", "첫 발걸음", "첫 러닝 완료", "👟", AchievementCondition.RunCount(1)),
        AchievementDefinition("runs_10", "단골 모험가", "러닝 10회 완료", "🎒", AchievementCondition.RunCount(10)),
        AchievementDefinition("runs_50", "백전노장", "러닝 50회 완료", "🏅", AchievementCondition.RunCount(50)),
        AchievementDefinition("single_5k", "5K 정복자", "한 번에 5km 달리기", "🥉", AchievementCondition.SingleRunDistance(5_000.0)),
        AchievementDefinition("single_10k", "10K 정복자", "한 번에 10km 달리기", "🥈", AchievementCondition.SingleRunDistance(10_000.0)),
        AchievementDefinition("single_half", "하프의 영웅", "한 번에 21.1km 달리기", "🥇", AchievementCondition.SingleRunDistance(21_097.5)),
        AchievementDefinition("total_42k", "마라톤 누적", "누적 42.195km 달성", "🗺️", AchievementCondition.TotalDistance(42_195.0)),
        AchievementDefinition("total_100k", "백 리 길", "누적 100km 달성", "🧭", AchievementCondition.TotalDistance(100_000.0)),
        AchievementDefinition("pace_6", "바람의 발", "1km 이상을 6'00\"/km 보다 빠르게", "💨", AchievementCondition.BestPace(360.0)),
        AchievementDefinition("pace_5", "번개의 발", "1km 이상을 5'00\"/km 보다 빠르게", "⚡", AchievementCondition.BestPace(300.0)),
        AchievementDefinition("streak_3", "작심삼일 돌파", "3일 연속 러닝", "🔥", AchievementCondition.Streak(3)),
        AchievementDefinition("streak_7", "일주일의 의지", "7일 연속 러닝", "🌟", AchievementCondition.Streak(7)),
        AchievementDefinition("level_5", "모험의 시작", "레벨 5 달성", "⭐", AchievementCondition.Level(5)),
        AchievementDefinition("level_10", "숙련자", "레벨 10 달성", "🌙", AchievementCondition.Level(10)),
        AchievementDefinition("level_20", "기사 서임", "레벨 20 달성", "👑", AchievementCondition.Level(20)),
        AchievementDefinition("kcal_single_500", "불타는 심장", "한 번에 500kcal 소모", "❤️‍🔥", AchievementCondition.SingleRunCalories(500.0)),
        AchievementDefinition("kcal_total_10k", "용광로", "누적 10,000kcal 소모", "🌋", AchievementCondition.TotalCalories(10_000.0)),
        AchievementDefinition("kcal_total_50k", "태양의 화신", "누적 50,000kcal 소모", "☀️", AchievementCondition.TotalCalories(50_000.0)),
    )
}

object AchievementEngine {
    fun isUnlocked(def: AchievementDefinition, r: PlayerRecords): Boolean = when (val c = def.condition) {
        is AchievementCondition.TotalDistance -> r.totalDistanceMeters >= c.meters
        is AchievementCondition.RunCount -> r.runCount >= c.count
        is AchievementCondition.SingleRunDistance -> r.longestRunMeters >= c.meters
        is AchievementCondition.BestPace -> r.bestPaceSecPerKm?.let { it < c.secPerKm } ?: false
        is AchievementCondition.Streak -> r.longestStreakDays >= c.days
        is AchievementCondition.Level -> r.level >= c.level
        is AchievementCondition.TotalCalories -> r.totalCaloriesKcal >= c.kcal
        is AchievementCondition.SingleRunCalories -> r.maxRunCaloriesKcal >= c.kcal
    }

    fun newlyUnlocked(records: PlayerRecords, alreadyUnlocked: Set<String>): List<AchievementDefinition> =
        AchievementCatalog.all.filter { it.id !in alreadyUnlocked && isUnlocked(it, records) }
}
