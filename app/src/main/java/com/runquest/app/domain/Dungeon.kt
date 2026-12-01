package com.runquest.app.domain

import java.time.Instant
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

/** 관문 돌파 보상 합계 */
data class GateReward(val stones: Int, val gold: Int, val items: List<Drop.NewItem>)

/**
 * 던전 전투 1회 결과. 하루 한 번, 던전 탭에서 입장해 전투를 시작하면 정해진다.
 * 피해 = 오늘 달린 거리(모든 캐릭터) × 입장한 캐릭터의 지금 전투력.
 */
data class DungeonBattle(
    val distanceMeters: Double,
    val combatPower: Int,
    val referencePower: Int,
    val damage: Int,
    val gates: List<GateState>,
    val reward: GateReward,
) {
    val clearedCount: Int get() = gates.count { it.cleared }
    val allCleared: Boolean get() = clearedCount == gates.size
    /** ⭕⭕⭕❌❌❌ */
    val marks: String get() = gates.joinToString("") { if (it.cleared) "⭕" else "❌" }
    /** 바를 채울 길이 (돌파한 관문 1씩 + 멈춘 관문 일부) */
    val filledSegments: Float get() = gates.sumOf { it.progress.toDouble() }.toFloat()
}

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

    /** 입장 기록을 남기는 퀘스트 완료 id (기간 키 = 오늘 "D2026-12-01", rewardXp 자리에 돌파한 관문 수). 퀘스트 기록과 함께 동기화된다. */
    const val ENTRY_QUEST_ID = "daily_dungeon"

    fun dayKey(now: Instant, zone: ZoneId): String = QuestEngine.periodKey(QuestPeriod.DAILY, now, zone)

    /** 다음 던전이 열리는 시각 (내일 0시) */
    fun nextOpen(now: Instant, zone: ZoneId): Instant = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()

    /** 오늘 달린 거리 (모든 캐릭터): (러닝 종료 시각, 거리 m) */
    fun todayMeters(runs: List<Pair<Long, Double>>, now: Instant, zone: ZoneId): Double {
        val today = now.atZone(zone).toLocalDate()
        return runs.filter { (end, _) -> Instant.ofEpochMilli(end).atZone(zone).toLocalDate() == today && end <= now.toEpochMilli() }.sumOf { it.second }
    }

    /** 레벨에 맞는 기준 전투력 (장비 없이 레벨만 올린 캐릭터의 전투력과 비슷하게) */
    fun referencePower(level: Int): Int = 40 * level.coerceAtLeast(1) + 60

    fun gateHp(gate: Gate, referencePower: Int): Int = (gate.km * referencePower).roundToInt()

    /** 골드 = 기본 골드 × (1 + 0.05 × (레벨 − 1)) */
    fun rewardGold(gate: Gate, level: Int): Int = (gate.gold * (1 + 0.05 * (level.coerceAtLeast(1) - 1))).roundToInt()

    /** 피해로 관문 상태를 만든다 (앞 관문을 다 깎아야 다음 관문에 피해가 들어간다) */
    fun gateStates(totalDamage: Int, referencePower: Int): List<GateState> {
        var left = totalDamage
        return gates.map { g ->
            val hp = gateHp(g, referencePower)
            val dealt = left.coerceIn(0, hp)
            left -= dealt
            GateState(g, hp, dealt)
        }
    }

    /** 오늘 기록으로 하는 전투의 피해 = 오늘 거리(km) × 전투력 */
    fun damage(todayMeters: Double, combatPower: Int): Int = Raid.damage(todayMeters, combatPower).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    /** 전투 전에 보여 줄 예상 (보상 장비는 뽑지 않음) */
    fun preview(todayMeters: Double, combatPower: Int, level: Int): List<GateState> =
        gateStates(damage(todayMeters, combatPower), referencePower(level))

    /**
     * 전투: 오늘 거리 × 전투력으로 1관문부터 순서대로 깎고, 돌파한 관문의 보상을 모두 준다.
     * 관문 체력의 기준 전투력은 입장한 캐릭터 레벨로 정한다.
     */
    fun battle(todayMeters: Double, combatPower: Int, level: Int, random: Random): DungeonBattle {
        val ref = referencePower(level)
        val damage = damage(todayMeters, combatPower)
        val states = gateStates(damage, ref)
        val cleared = states.filter { it.cleared }.map { it.gate }
        val reward = GateReward(
            stones = cleared.sumOf { it.stones },
            gold = cleared.sumOf { rewardGold(it, level) },
            items = cleared.mapNotNull { g -> g.itemRarity?.let { rewardItem(it, level, random) } },
        )
        return DungeonBattle(todayMeters, combatPower, ref, damage, states, reward)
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
