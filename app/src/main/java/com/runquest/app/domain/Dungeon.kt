package com.runquest.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 일일 던전의 관문. 1관문부터 순서대로 돌파한다.
 * @param km 이 관문 보스의 체력을 기준 전투력으로 깎는 데 필요한 거리 (관문 하나의 길이)
 * @param stones 돌파 보상 옵션 부여석
 * @param gold 돌파 보상 기본 골드 (레벨 보정 전)
 * @param itemRarity 돌파 보상 장비의 최소 등급 (없으면 null)
 */
data class Gate(
    val number: Int,
    val boss: Boss,
    val km: Double,
    val stones: Int,
    val gold: Int,
    val itemRarity: Rarity? = null,
)

/** 관문 하나의 오늘 상태 */
data class GateState(val gate: Gate, val hp: Int, val damage: Int) {
    val cleared: Boolean get() = damage >= hp
    val progress: Float get() = if (hp <= 0) 1f else (damage.toFloat() / hp).coerceIn(0f, 1f)
}

/** 오늘 던전 상태 (오늘 모든 캐릭터의 러닝 피해 합계로 관문을 순서대로 민다) */
data class DungeonStatus(
    val day: LocalDate,
    /** 오늘 관문 체력의 기준 전투력 (오늘 첫 러닝 때의 레벨로 고정) */
    val referencePower: Int,
    val totalDamage: Int,
    val gates: List<GateState>,
    val runCount: Int,
    /** 다음 던전이 열리는 시각 (내일 0시) */
    val endsAt: Instant,
) {
    val clearedCount: Int get() = gates.count { it.cleared }
    val allCleared: Boolean get() = clearedCount == gates.size
    /** 지금 싸우는 관문 (모두 돌파했으면 null) */
    val current: GateState? get() = gates.firstOrNull { !it.cleared }
    /** ⭕⭕⭕❌❌❌ */
    val marks: String get() = gates.joinToString("") { if (it.cleared) "⭕" else "❌" }
}

/** 관문 돌파 보상 합계 */
data class GateReward(val stones: Int, val gold: Int, val items: List<Drop.NewItem>)

/** 러닝 1회로 던전이 어떻게 바뀌었는지 (보상 창) */
data class DungeonHit(
    val damage: Int,
    val before: DungeonStatus,
    val after: DungeonStatus,
    /** 이번 러닝으로 새로 돌파한 관문 */
    val newlyCleared: List<Gate>,
    val reward: GateReward,
)

/** 던전에 쓰는 러닝 정보: 피해(거리 × 저장 시점 전투력)와 그때의 기준 전투력(0 = 기록 없음) */
data class DungeonRunInput(val endedAt: Long, val damage: Int, val referencePower: Int)

object Dungeons {
    /** 관문 6개. 누적 거리(기준 전투력) 2.5 → 5 → 7.5 → 10 → 13 → 16km */
    val gates = listOf(
        Gate(1, Raid.bosses[0], 2.5, stones = 1, gold = 100),
        Gate(2, Raid.bosses[1], 2.5, stones = 1, gold = 150),
        Gate(3, Raid.bosses[2], 2.5, stones = 2, gold = 200),
        Gate(4, Raid.bosses[3], 2.5, stones = 2, gold = 300),
        Gate(5, Raid.bosses[4], 3.0, stones = 3, gold = 400),
        Gate(6, Raid.bosses[5], 3.0, stones = 4, gold = 500, itemRarity = Rarity.RARE),
    )

    /** n관문까지의 누적 거리(km) */
    fun cumulativeKm(number: Int): Double = gates.take(number).sumOf { it.km }

    fun day(now: Instant, zone: ZoneId): LocalDate = now.atZone(zone).toLocalDate()

    /** 레벨에 맞는 기준 전투력 (장비 없이 레벨만 올린 캐릭터의 전투력과 비슷하게) */
    fun referencePower(level: Int): Int = 40 * level.coerceAtLeast(1) + 60

    fun gateHp(gate: Gate, referencePower: Int): Int = (gate.km * referencePower).roundToInt()

    /** 골드 = 기본 골드 × (1 + 0.05 × (레벨 − 1)) */
    fun rewardGold(gate: Gate, level: Int): Int = (gate.gold * (1 + 0.05 * (level.coerceAtLeast(1) - 1))).roundToInt()

    private fun todayRuns(runs: List<DungeonRunInput>, now: Instant, zone: ZoneId): List<DungeonRunInput> {
        val today = day(now, zone)
        return runs.filter { Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate() == today && it.endedAt <= now.toEpochMilli() }
    }

    /** 누적 피해로 관문 상태를 만든다 (앞 관문을 다 깎아야 다음 관문에 피해가 들어간다) */
    private fun gateStates(totalDamage: Int, referencePower: Int): List<GateState> {
        var left = totalDamage
        return gates.map { g ->
            val hp = gateHp(g, referencePower)
            val dealt = left.coerceIn(0, hp)
            left -= dealt
            GateState(g, hp, dealt)
        }
    }

    /**
     * 오늘 던전 상태. 오늘 모든 러닝의 피해를 더해 1관문부터 순서대로 깎는다.
     * 관문 체력의 기준 전투력은 오늘 첫 러닝 때 정해지고, 아직 달리지 않았으면 지금 레벨로 계산한다.
     */
    fun status(runs: List<DungeonRunInput>, level: Int, now: Instant, zone: ZoneId): DungeonStatus {
        val today = todayRuns(runs, now, zone).sortedBy { it.endedAt }
        val ref = today.firstOrNull { it.referencePower > 0 }?.referencePower ?: referencePower(level)
        val total = today.sumOf { it.damage }
        val d = day(now, zone)
        return DungeonStatus(d, ref, total, gateStates(total, ref), today.count { it.damage > 0 }, d.plusDays(1).atStartOfDay(zone).toInstant())
    }

    /**
     * 러닝을 저장할 때: 이번 러닝 피해를 더해 새로 돌파한 관문의 보상을 계산한다 (관문 보상은 하루 한 번씩).
     * @param level 보상을 받는 캐릭터(이번 러닝의 캐릭터) 레벨
     */
    fun hit(earlierRuns: List<DungeonRunInput>, damage: Int, level: Int, now: Instant, zone: ZoneId, random: Random): DungeonHit? {
        if (damage <= 0) return null
        val before = status(earlierRuns, level, now, zone)
        val after = before.copy(
            totalDamage = before.totalDamage + damage,
            gates = gateStates(before.totalDamage + damage, before.referencePower),
            runCount = before.runCount + 1,
        )
        val newly = after.gates.filter { it.cleared }.map { it.gate } - before.gates.filter { it.cleared }.map { it.gate }.toSet()
        val reward = GateReward(
            stones = newly.sumOf { it.stones },
            gold = newly.sumOf { rewardGold(it, level) },
            items = newly.mapNotNull { g -> g.itemRarity?.let { rewardItem(it, level, random) } },
        )
        return DungeonHit(damage, before, after, newly, reward)
    }

    /** 6관문 보상 장비: 최소 등급 이상 (희귀 10 : 영웅 4 : 전설 1) */
    private fun rewardItem(min: Rarity, level: Int, random: Random): Drop.NewItem {
        val pool = listOf(Rarity.RARE to 10, Rarity.EPIC to 4, Rarity.LEGENDARY to 1).filter { it.first.ordinal >= min.ordinal }
        var pick = random.nextInt(pool.sumOf { it.second })
        val rarity = pool.first { (_, w) -> (pick < w).also { pick -= w } }.first
        val template = ItemCatalog.all[random.nextInt(ItemCatalog.all.size)]
        return Drop.NewItem(
            template.id, rarity, level, ItemFactory.rollStats(template, rarity, level, random),
            ItemAffix.roll(template.slot, rarity, random),
        )
    }
}
