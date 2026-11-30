package com.runquest.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * 일일 던전. 매일 0시에 다른 던전이 열리고, 캐릭터마다 하루 한 번 클리어할 수 있다.
 * @param hpKm 레벨에 맞는 기준 전투력으로 이만큼(km) 달리면 클리어하는 보스 체력
 * @param stones 클리어 보상 옵션 부여석 개수
 */
data class Dungeon(
    val id: String,
    val name: String,
    val boss: Boss,
    val hpKm: Double,
    val stones: Int,
)

/** 러닝 1회가 던전 보스에게 준 피해 */
data class DungeonHit(
    val dungeon: Dungeon,
    val damage: Int,
    /** 오늘 보스 최대 체력 (오늘 첫 공격 때의 레벨로 정해짐) */
    val maxHp: Int,
    val hpBefore: Int,
    val cleared: Boolean,
    val rewardStones: Int = 0,
    val rewardGold: Int = 0,
) {
    val hpAfter: Int get() = (hpBefore - damage).coerceAtLeast(0)
}

/** 오늘 던전 상태 */
data class DungeonStatus(
    val dungeon: Dungeon,
    val day: LocalDate,
    val maxHp: Int,
    val damage: Int,
    val runCount: Int,
    val cleared: Boolean,
    /** 다음 던전이 열리는 시각 (내일 0시) */
    val endsAt: Instant,
) {
    val hpLeft: Int get() = (maxHp - damage).coerceAtLeast(0)
    val progress: Float get() = if (maxHp <= 0) 0f else (damage.toFloat() / maxHp).coerceIn(0f, 1f)
}

/** 던전에 쓰는 러닝 정보: 피해(월드보스와 같은 값)와 그때의 던전 체력(0 = 던전과 싸우지 않음), 클리어 여부 */
data class DungeonRunInput(val endedAt: Long, val damage: Int, val bossHp: Int, val clear: Boolean)

object Dungeons {
    val all = listOf(
        Dungeon("goblin_den", "고블린 소굴", Raid.bosses[0], 3.0, 2),
        Dungeon("frozen_forest", "얼어붙은 숲", Raid.bosses[1], 3.5, 2),
        Dungeon("ruined_castle", "버려진 성터", Raid.bosses[2], 4.0, 2),
        Dungeon("spider_cave", "거미 동굴", Raid.bosses[3], 4.5, 3),
        Dungeon("rock_mountains", "바위 산맥", Raid.bosses[4], 5.0, 3),
        Dungeon("burning_volcano", "불타는 화산", Raid.bosses[5], 6.0, 4),
    )

    fun day(now: Instant, zone: ZoneId): LocalDate = now.atZone(zone).toLocalDate()

    /** 오늘 던전 (날짜로 돌아가며 열린다) */
    fun forDay(day: LocalDate): Dungeon = all[Math.floorMod(day.toEpochDay(), all.size.toLong()).toInt()]

    /** 레벨에 맞는 기준 전투력 (장비 없이 레벨만 올린 캐릭터의 전투력과 비슷하게) */
    fun referencePower(level: Int): Int = 40 * level.coerceAtLeast(1) + 60

    fun maxHp(dungeon: Dungeon, level: Int): Int = (dungeon.hpKm * referencePower(level)).roundToInt()

    /** 클리어 보상 골드 */
    fun rewardGold(level: Int): Int = 100 + 10 * level.coerceAtLeast(1)

    private fun todayRuns(runs: List<DungeonRunInput>, now: Instant, zone: ZoneId): List<DungeonRunInput> {
        val today = day(now, zone)
        return runs.filter { Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate() == today && it.endedAt <= now.toEpochMilli() }
    }

    /**
     * 오늘 던전 상태. 최대 체력은 오늘 첫 공격 때 정해진 값을 쓰고(그 뒤 레벨이 올라도 그대로),
     * 아직 싸우지 않았으면 지금 레벨로 계산한다.
     */
    fun status(runs: List<DungeonRunInput>, level: Int, now: Instant, zone: ZoneId): DungeonStatus {
        val today = todayRuns(runs, now, zone).filter { it.bossHp > 0 }.sortedBy { it.endedAt }
        val d = day(now, zone)
        val dungeon = forDay(d)
        return DungeonStatus(
            dungeon = dungeon,
            day = d,
            maxHp = today.firstOrNull()?.bossHp ?: maxHp(dungeon, level),
            damage = today.sumOf { it.damage },
            runCount = today.size,
            cleared = today.any { it.clear },
            endsAt = d.plusDays(1).atStartOfDay(zone).toInstant(),
        )
    }

    /** 러닝을 저장할 때 던전 보스에게 준 피해. 오늘 이미 클리어했거나 피해가 0 이면 null. */
    fun hit(earlierRuns: List<DungeonRunInput>, damage: Int, level: Int, now: Instant, zone: ZoneId): DungeonHit? {
        val s = status(earlierRuns, level, now, zone)
        if (s.cleared || damage <= 0) return null
        val cleared = damage >= s.hpLeft
        return DungeonHit(
            dungeon = s.dungeon,
            damage = damage,
            maxHp = s.maxHp,
            hpBefore = s.hpLeft,
            cleared = cleared,
            rewardStones = if (cleared) s.dungeon.stones else 0,
            rewardGold = if (cleared) rewardGold(level) else 0,
        )
    }
}
