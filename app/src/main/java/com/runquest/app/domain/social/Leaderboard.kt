package com.runquest.app.domain.social

import com.runquest.app.domain.QuestEngine
import com.runquest.app.domain.QuestPeriod
import com.runquest.app.domain.model.RunSummary
import java.time.Instant
import java.time.ZoneId

data class LeaderboardEntry(
    val uid: String,
    val nickname: String,
    val level: Int,
    val distanceMeters: Double,
    val runCount: Int,
    val updatedAt: Long = 0,
)

data class RankedEntry(val rank: Int, val entry: LeaderboardEntry)

data class WeeklyTotals(val distanceMeters: Double, val runCount: Int)

object Leaderboard {
    /** 보안 규칙과 같은 상한 (1주 1,000km) */
    const val MAX_WEEKLY_DISTANCE_METERS = 1_000_000.0

    /** 주간 퀘스트와 같은 주 기준(월요일 시작). 예: "W2026-48" */
    fun weekKey(now: Instant, zone: ZoneId): String = QuestEngine.periodKey(QuestPeriod.WEEKLY, now, zone)

    fun weeklyTotals(runs: List<RunSummary>, now: Instant, zone: ZoneId): WeeklyTotals {
        val from = QuestEngine.periodStart(QuestPeriod.WEEKLY, now, zone).toEpochMilli()
        val thisWeek = runs.filter { it.startedAt >= from && it.startedAt <= now.toEpochMilli() }
        return WeeklyTotals(
            distanceMeters = thisWeek.sumOf { it.distanceMeters }.coerceAtMost(MAX_WEEKLY_DISTANCE_METERS - 1),
            runCount = thisWeek.size,
        )
    }

    /**
     * 거리 내림차순으로 순위를 매긴다. 거리가 같으면 같은 순위(1, 2, 2, 4)이고,
     * 표시 순서는 먼저 기록한 사람(updatedAt 이 작은 쪽)이 위.
     */
    fun rank(entries: List<LeaderboardEntry>): List<RankedEntry> {
        val sorted = entries.distinctBy { it.uid }
            .sortedWith(compareByDescending<LeaderboardEntry> { it.distanceMeters }.thenBy { it.updatedAt })
        var rank = 0
        var prev: Double? = null
        return sorted.mapIndexed { i, e ->
            if (prev == null || e.distanceMeters != prev) rank = i + 1
            prev = e.distanceMeters
            RankedEntry(rank, e)
        }
    }
}
