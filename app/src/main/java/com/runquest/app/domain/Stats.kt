package com.runquest.app.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** 통계·최고 기록 계산에 쓰는 러닝 한 건 (구간 포함) */
data class RunRecordInput(
    val runId: Long,
    val startedAt: Long,
    val endedAt: Long,
    val distanceMeters: Double,
    val activeMillis: Long,
    /** 1km 구간. v0.2.0 이전 기록은 비어 있다. */
    val splits: List<Split> = emptyList(),
)

/** 기간별 합계 그래프의 기간 단위 */
enum class StatsPeriod(val label: String, val count: Int) {
    WEEK("주간", 8),
    MONTH("월간", 6),
}

/** 한 기간(주·월)의 합계 */
data class PeriodTotal(
    /** 기간 첫날 (주는 월요일, 월은 1일) */
    val start: LocalDate,
    /** 그래프 축 글자: "11/17", "11월" */
    val label: String,
    val distanceMeters: Double,
    val runs: Int,
    val activeMillis: Long,
)

object PeriodStats {
    /** 날짜가 속한 기간의 첫날. 주는 퀘스트·랭킹과 같이 월요일에 시작한다. */
    fun periodStart(date: LocalDate, period: StatsPeriod): LocalDate = when (period) {
        StatsPeriod.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        StatsPeriod.MONTH -> date.withDayOfMonth(1)
    }

    /**
     * 이번 기간을 포함한 최근 [StatsPeriod.count] 개 기간의 합계 (오래된 것부터).
     * 러닝은 시작 시각이 속한 기간에 넣는다. 러닝이 없는 기간도 0 으로 포함한다.
     */
    fun totals(runs: List<RunRecordInput>, period: StatsPeriod, now: Instant, zone: ZoneId): List<PeriodTotal> {
        val current = periodStart(now.atZone(zone).toLocalDate(), period)
        val starts = (period.count - 1 downTo 0).map { back ->
            when (period) {
                StatsPeriod.WEEK -> current.minusWeeks(back.toLong())
                StatsPeriod.MONTH -> current.minusMonths(back.toLong())
            }
        }
        val byStart = runs.groupBy { periodStart(Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate(), period) }
        return starts.map { start ->
            val inPeriod = byStart[start].orEmpty()
            PeriodTotal(
                start = start,
                label = when (period) {
                    StatsPeriod.WEEK -> "${start.monthValue}/${start.dayOfMonth}"
                    StatsPeriod.MONTH -> "${start.monthValue}월"
                },
                distanceMeters = inPeriod.sumOf { it.distanceMeters },
                runs = inPeriod.size,
                activeMillis = inPeriod.sumOf { it.activeMillis },
            )
        }
    }
}

/** 최고 기록 종류 */
enum class RecordKind(val label: String) {
    /** 한 번에 가장 멀리 달린 거리 */
    LONGEST("최장 거리"),

    /** 가장 빠른 연속 1km·5km·10km (1km 구간 기록으로 계산) */
    FASTEST_1K("최고 1km"),
    FASTEST_5K("최고 5km"),
    FASTEST_10K("최고 10km"),
    ;

    /** 기록 시간을 재는 연속 km 수. LONGEST 는 null. */
    val kilometers: Int? get() = when (this) {
        LONGEST -> null
        FASTEST_1K -> 1
        FASTEST_5K -> 5
        FASTEST_10K -> 10
    }

    /** 표시용 값: "12.34 km", "4'45\"", "26:10" */
    fun format(value: Double): String = when (this) {
        LONGEST -> "${Formatters.km(value)} km"
        FASTEST_1K -> Formatters.pace(value / 1000.0)
        else -> Formatters.duration(value.toLong())
    }
}

/**
 * 최고 기록 하나.
 * @param value LONGEST 는 미터, 나머지는 걸린 시간(ms). LONGEST 는 클수록, 나머지는 작을수록 좋다.
 */
data class PersonalRecord(val kind: RecordKind, val value: Double, val runId: Long, val achievedAt: Long) {
    val display: String get() = kind.format(value)

    fun beats(other: PersonalRecord?): Boolean = when {
        other == null -> true
        kind == RecordKind.LONGEST -> value > other.value
        else -> value < other.value
    }
}

/** 이번 러닝으로 세운 기록. [previous] 가 null 이면 그 종류의 첫 기록이다. */
data class NewRecord(val record: PersonalRecord, val previous: PersonalRecord?)

object PersonalBests {
    /** 러닝 한 건의 기록들 (구간이 모자라면 그 종류는 없다) */
    fun ofRun(run: RunRecordInput): List<PersonalRecord> = buildList {
        if (run.distanceMeters > 0) add(PersonalRecord(RecordKind.LONGEST, run.distanceMeters, run.runId, run.endedAt))
        // 1km 를 다 채운 구간만, 번호 순서대로 연속인 것끼리 묶는다.
        // 사람이 달릴 수 없는 빠르기의 구간(GPS 오류)은 빼므로, 그 구간이 들어간 5km·10km 창도 연속이 아니게 되어 빠진다.
        val full = run.splits.filter { it.distanceMeters >= FULL_SPLIT_METERS && it.isPlausible }.sortedBy { it.index }
        RecordKind.entries.forEach { kind ->
            val n = kind.kilometers ?: return@forEach
            fastestWindow(full, n)?.let { add(PersonalRecord(kind, it.toDouble(), run.runId, run.endedAt)) }
        }
    }

    /** 연속한 [n] 개 구간 시간 합의 최솟값 */
    private fun fastestWindow(splits: List<Split>, n: Int): Long? {
        if (splits.size < n) return null
        var best: Long? = null
        for (i in 0..splits.size - n) {
            val window = splits.subList(i, i + n)
            if (window.last().index - window.first().index != n - 1) continue // 중간 구간이 빠지면 연속이 아니다
            val sum = window.sumOf { it.durationMillis }
            if (best == null || sum < best) best = sum
        }
        return best
    }

    /** 모든 러닝 중 종류별 최고 기록. 같은 기록이면 먼저 세운 것을 남긴다. */
    fun compute(runs: List<RunRecordInput>): Map<RecordKind, PersonalRecord> {
        val best = LinkedHashMap<RecordKind, PersonalRecord>()
        runs.sortedBy { it.endedAt }.forEach { run ->
            ofRun(run).forEach { r -> if (r.beats(best[r.kind])) best[r.kind] = r }
        }
        return RecordKind.entries.mapNotNull { k -> best[k]?.let { k to it } }.toMap()
    }

    /**
     * [run] 이 [previousBests] 보다 좋은 기록들.
     * 첫 러닝이면(이전 러닝이 하나도 없으면) 모두 당연한 첫 기록이므로 비운다.
     */
    fun newRecords(previousBests: Map<RecordKind, PersonalRecord>, run: RunRecordInput, hadEarlierRuns: Boolean): List<NewRecord> {
        if (!hadEarlierRuns) return emptyList()
        return ofRun(run).filter { it.beats(previousBests[it.kind]) }.map { NewRecord(it, previousBests[it.kind]) }
    }

    private const val FULL_SPLIT_METERS = 999.0
}
