package com.runquest.app.domain.social

import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.QuestEngine
import com.runquest.app.domain.QuestPeriod
import java.time.Instant
import java.time.ZoneId

/** 랭킹 종류 */
enum class RankingKind(val label: String, val code: String) {
    MONTHLY_DISTANCE("월간 거리", "dist"),
    WEEKLY_DISTANCE("주간 거리", "dist"),
    DAILY_DISTANCE("일간 거리", "dist"),
    COMBAT_POWER("전투력", "power"),
    LEVEL("레벨", "level"),
    ;

    val isDistance: Boolean get() = code == "dist"
}

/** 랭킹 항목 1개 (rankings/{보드}/entries/{uid}) */
data class RankingEntry(
    val uid: String,
    val nickname: String,
    val level: Int,
    /** 거리(m) · 전투력 · 레벨 */
    val value: Double,
    /** 그 보드에 반영된 캐릭터의 직업 (전체 보드에서 표시용) */
    val characterClass: String? = null,
    val updatedAt: Long = 0,
)

data class RankedRanking(val rank: Int, val entry: RankingEntry)

/** 랭킹에 올릴 값 계산에 쓰는 캐릭터 정보 */
data class RankingHero(val cls: CharacterClass, val level: Int, val combatPower: Int)

/** 랭킹에 올릴 값 계산에 쓰는 러닝 정보 */
data class RankingRun(val cls: CharacterClass?, val endedAt: Long, val distanceMeters: Double)

/** 올릴 값 하나: [value] 가 null 이면 그 보드의 내 항목을 지운다 (그 기간에 달린 기록 없음 등) */
data class RankingUpload(val boardKey: String, val value: Double?, val level: Int, val characterClass: String?)

object Rankings {
    /** 보안 규칙과 같은 상한 */
    const val MAX_VALUE = 1e12

    /** 기간 키 (거리 랭킹만). 일간 "D2026-12-01", 주간 "W2026-49", 월간 "M2026-12" */
    fun periodKey(kind: RankingKind, now: Instant, zone: ZoneId): String? = when (kind) {
        RankingKind.DAILY_DISTANCE -> QuestEngine.periodKey(QuestPeriod.DAILY, now, zone)
        RankingKind.WEEKLY_DISTANCE -> QuestEngine.periodKey(QuestPeriod.WEEKLY, now, zone)
        RankingKind.MONTHLY_DISTANCE -> now.atZone(zone).let { "M%d-%02d".format(it.year, it.monthValue) }
        RankingKind.COMBAT_POWER, RankingKind.LEVEL -> null
    }

    /** 보드 키. [cls] 가 null 이면 전체(모든 직업). 예: dist_W2026-49_ARCHER, power_ALL */
    fun boardKey(kind: RankingKind, cls: CharacterClass?, now: Instant, zone: ZoneId): String =
        listOfNotNull(kind.code, periodKey(kind, now, zone), cls?.name ?: "ALL").joinToString("_")

    /** 지금 기간의 모든 보드 키 (랭킹 참여 끔·계정 삭제·닉네임 변경 때 쓴다) */
    fun allBoardKeys(now: Instant, zone: ZoneId): List<String> =
        RankingKind.entries.flatMap { kind -> (listOf<CharacterClass?>(null) + CharacterClass.entries).map { boardKey(kind, it, now, zone) } }.distinct()

    /**
     * 캐릭터 초기화 뒤 내 항목을 한 번 지울 보드 키 (지금 기간).
     * 지운 직업의 캐릭터가 더 없으면 그 직업 보드 5종, 캐릭터가 하나도 남지 않으면 전체 보드 5종도.
     * 평소 랭킹 계산([uploads])은 키우는 직업 보드만 올리므로, 초기화한 직업의 항목은 여기서 지운다.
     */
    fun clearedBoardKeys(deleted: CharacterClass, remaining: Collection<CharacterClass>, now: Instant, zone: ZoneId): List<String> {
        val targets = buildList<CharacterClass?> {
            if (deleted !in remaining) add(deleted)
            if (remaining.isEmpty()) add(null)
        }
        return targets.flatMap { cls -> RankingKind.entries.map { boardKey(it, cls, now, zone) } }.distinct()
    }

    private fun periodStart(kind: RankingKind, now: Instant, zone: ZoneId): Instant = when (kind) {
        RankingKind.DAILY_DISTANCE -> QuestEngine.periodStart(QuestPeriod.DAILY, now, zone)
        RankingKind.WEEKLY_DISTANCE -> QuestEngine.periodStart(QuestPeriod.WEEKLY, now, zone)
        else -> now.atZone(zone).toLocalDate().withDayOfMonth(1).atStartOfDay(zone).toInstant()
    }

    /**
     * 내 캐릭터들과 러닝으로 올릴 값을 만든다.
     * - 거리: 그 기간에 그 직업 캐릭터로 달린 거리 합계 (전체 보드는 모든 캐릭터 합계)
     * - 전투력·레벨: 그 직업 캐릭터 중 가장 높은 값 (전체 보드는 모든 캐릭터 중)
     * 캐릭터가 없는 직업의 보드는 건드리지 않는다.
     */
    fun uploads(heroes: List<RankingHero>, runs: List<RankingRun>, now: Instant, zone: ZoneId): List<RankingUpload> {
        if (heroes.isEmpty()) return emptyList()
        val groups: List<Pair<CharacterClass?, List<RankingHero>>> =
            listOf<Pair<CharacterClass?, List<RankingHero>>>(null to heroes) + heroes.groupBy { it.cls }.map { (c, list) -> c to list }
        return groups.flatMap { (cls, hs) ->
            val best = hs.maxBy { it.combatPower }
            val topLevel = hs.maxOf { it.level }
            RankingKind.entries.map { kind ->
                val key = boardKey(kind, cls, now, zone)
                when (kind) {
                    RankingKind.COMBAT_POWER -> RankingUpload(key, best.combatPower.toDouble(), topLevel, best.cls.name)
                    RankingKind.LEVEL -> RankingUpload(key, topLevel.toDouble(), topLevel, hs.maxBy { it.level }.cls.name)
                    else -> {
                        val from = periodStart(kind, now, zone).toEpochMilli()
                        val meters = runs.filter { (cls == null || it.cls == cls) && it.endedAt >= from && it.endedAt <= now.toEpochMilli() }
                            .sumOf { it.distanceMeters }.coerceAtMost(MAX_VALUE - 1)
                        RankingUpload(key, meters.takeIf { it > 0 }, topLevel, cls?.name ?: best.cls.name)
                    }
                }
            }
        }
    }

    /** 값 내림차순 순위. 값이 같으면 같은 순위(1, 2, 2, 4), 표시는 먼저 기록한 사람이 위 */
    fun rank(entries: List<RankingEntry>): List<RankedRanking> {
        val sorted = entries.distinctBy { it.uid }.sortedWith(compareByDescending<RankingEntry> { it.value }.thenBy { it.updatedAt })
        var rank = 0
        var prev: Double? = null
        return sorted.mapIndexed { i, e ->
            if (prev == null || e.value != prev) rank = i + 1
            prev = e.value
            RankedRanking(rank, e)
        }
    }
}
