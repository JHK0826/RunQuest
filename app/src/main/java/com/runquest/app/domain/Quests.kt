package com.runquest.app.domain

import com.runquest.app.domain.model.RunSummary
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.IsoFields
import java.time.temporal.TemporalAdjusters

enum class QuestPeriod(val label: String) { DAILY("일일"), WEEKLY("주간") }

sealed interface QuestGoal {
    /** 기간 내 누적 거리 */
    data class TotalDistance(val meters: Double) : QuestGoal

    /** 기간 내 러닝 횟수 (최소 거리 이상만 인정) */
    data class RunCount(val count: Int, val minDistanceMeters: Double = 500.0) : QuestGoal

    /** 기간 내 누적 운동 시간 */
    data class TotalDuration(val millis: Long) : QuestGoal

    /** 한 번의 러닝에서 일정 거리 이상을 목표 페이스보다 빠르게 */
    data class PacedRun(val maxPaceSecPerKm: Double, val minDistanceMeters: Double) : QuestGoal

    /** 기간 내 누적 소모 칼로리 */
    data class TotalCalories(val kcal: Double) : QuestGoal
}

data class QuestDefinition(
    val id: String,
    val title: String,
    val description: String,
    val period: QuestPeriod,
    val goal: QuestGoal,
    val rewardXp: Int,
)

data class QuestProgress(
    val quest: QuestDefinition,
    val current: Double,
    val target: Double,
) {
    val completed: Boolean get() = current >= target
    val fraction: Float get() = if (target <= 0) 1f else (current / target).toFloat().coerceIn(0f, 1f)
}

object QuestCatalog {
    val all: List<QuestDefinition> = listOf(
        QuestDefinition(
            id = "daily_warmup", title = "오늘의 워밍업", description = "오늘 1km 달리기",
            period = QuestPeriod.DAILY, goal = QuestGoal.TotalDistance(1_000.0), rewardXp = 30,
        ),
        QuestDefinition(
            id = "daily_15min", title = "꾸준함의 증표", description = "오늘 15분 이상 달리기",
            period = QuestPeriod.DAILY, goal = QuestGoal.TotalDuration(15 * 60_000L), rewardXp = 30,
        ),
        QuestDefinition(
            id = "daily_speed", title = "스피드 훈련", description = "한 번에 1km 이상을 7'00\"/km 보다 빠르게",
            period = QuestPeriod.DAILY, goal = QuestGoal.PacedRun(420.0, 1_000.0), rewardXp = 50,
        ),
        QuestDefinition(
            id = "daily_200kcal", title = "불꽃 태우기", description = "오늘 200kcal 소모하기",
            period = QuestPeriod.DAILY, goal = QuestGoal.TotalCalories(200.0), rewardXp = 40,
        ),
        QuestDefinition(
            id = "weekly_10k", title = "주간 원정", description = "이번 주 누적 10km 달리기",
            period = QuestPeriod.WEEKLY, goal = QuestGoal.TotalDistance(10_000.0), rewardXp = 200,
        ),
        QuestDefinition(
            id = "weekly_3runs", title = "세 번의 출정", description = "이번 주 3회 출전하기 (회당 500m 이상)",
            period = QuestPeriod.WEEKLY, goal = QuestGoal.RunCount(3), rewardXp = 150,
        ),
        QuestDefinition(
            id = "weekly_60min", title = "인내의 시련", description = "이번 주 누적 60분 달리기",
            period = QuestPeriod.WEEKLY, goal = QuestGoal.TotalDuration(60 * 60_000L), rewardXp = 150,
        ),
        QuestDefinition(
            id = "weekly_1200kcal", title = "용광로 원정", description = "이번 주 누적 1,200kcal 소모하기",
            period = QuestPeriod.WEEKLY, goal = QuestGoal.TotalCalories(1_200.0), rewardXp = 200,
        ),
    )
}

object QuestEngine {

    /** 기간 시작 시각 (일일: 오늘 0시, 주간: 이번 주 월요일 0시) */
    fun periodStart(period: QuestPeriod, now: Instant, zone: ZoneId): Instant {
        val today = now.atZone(zone).toLocalDate()
        val start: LocalDate = when (period) {
            QuestPeriod.DAILY -> today
            QuestPeriod.WEEKLY -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }
        return start.atStartOfDay(zone).toInstant()
    }

    /** 보상 중복 지급을 막기 위한 기간 식별자. 예: "D2026-11-23", "W2026-48" */
    fun periodKey(period: QuestPeriod, now: Instant, zone: ZoneId): String {
        val date = now.atZone(zone).toLocalDate()
        return when (period) {
            QuestPeriod.DAILY -> "D$date"
            QuestPeriod.WEEKLY -> "W%d-%02d".format(
                date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR),
            )
        }
    }

    fun progress(quest: QuestDefinition, runs: List<RunSummary>, now: Instant, zone: ZoneId): QuestProgress {
        val from = periodStart(quest.period, now, zone).toEpochMilli()
        val inPeriod = runs.filter { it.startedAt >= from && it.startedAt <= now.toEpochMilli() }
        return when (val goal = quest.goal) {
            is QuestGoal.TotalDistance ->
                QuestProgress(quest, inPeriod.sumOf { it.distanceMeters }, goal.meters)
            is QuestGoal.RunCount ->
                QuestProgress(
                    quest,
                    inPeriod.count { it.distanceMeters >= goal.minDistanceMeters }.toDouble(),
                    goal.count.toDouble(),
                )
            is QuestGoal.TotalDuration ->
                QuestProgress(quest, inPeriod.sumOf { it.activeMillis }.toDouble(), goal.millis.toDouble())
            is QuestGoal.PacedRun -> {
                val ok = inPeriod.any { run ->
                    val pace = run.paceSecPerKm
                    run.distanceMeters >= goal.minDistanceMeters && pace != null && pace < goal.maxPaceSecPerKm
                }
                QuestProgress(quest, if (ok) 1.0 else 0.0, 1.0)
            }
            is QuestGoal.TotalCalories ->
                QuestProgress(quest, inPeriod.sumOf { it.caloriesKcal }, goal.kcal)
        }
    }

    fun allProgress(runs: List<RunSummary>, now: Instant, zone: ZoneId): List<QuestProgress> =
        QuestCatalog.all.map { progress(it, runs, now, zone) }
}
