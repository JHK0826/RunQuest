package com.runquest.app.domain

import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 주간 보스. 매주(월요일 0시) 다른 보스가 나오고, 캐릭터마다 따로 싸운다.
 * @param hpKm 레벨에 맞는 기준 전투력으로 이만큼(km) 달리면 쓰러뜨리는 체력
 */
data class Boss(
    val id: String,
    val name: String,
    val emoji: String,
    val description: String,
    val hpKm: Double,
)

/** 러닝 1회가 보스에게 준 피해 (러닝 기록에 같이 저장한다) */
data class RaidHit(
    val boss: Boss,
    val damage: Int,
    /** 이번 주 보스 최대 체력 (이번 주 첫 러닝 때의 레벨로 정해짐) */
    val maxHp: Int,
    val hpBefore: Int,
    /** 이번 러닝으로 쓰러뜨림 */
    val killed: Boolean,
    /** 처치 보상 골드 (쓰러뜨리지 않았으면 0) */
    val rewardGold: Int = 0,
    /** 처치 보상 장비 */
    val rewardItem: Drop.NewItem? = null,
) {
    val hpAfter: Int get() = (hpBefore - damage).coerceAtLeast(0)
}

/** 이번 주 보스 상태 (퀘스트 탭) */
data class RaidStatus(
    val boss: Boss,
    val weekKey: String,
    val maxHp: Int,
    val damage: Int,
    val runCount: Int,
    val defeated: Boolean,
    /** 이번 주 마지막 날(일요일) 끝 = 다음 보스가 나오는 시각 */
    val endsAt: Instant,
) {
    val hpLeft: Int get() = (maxHp - damage).coerceAtLeast(0)
    val progress: Float get() = if (maxHp <= 0) 0f else (damage.toFloat() / maxHp).coerceIn(0f, 1f)
}

/** 이번 주 보스와 싸운 러닝 (러닝 기록의 레이드 필드) */
data class RaidRunInput(val endedAt: Long, val damage: Int, val bossHp: Int, val kill: Boolean)

object Raid {
    val bosses = listOf(
        Boss("goblin_chief", "고블린 족장", "👺", "숲길을 막아선 고블린 무리의 우두머리", 12.0),
        Boss("frost_wolf", "서리 늑대", "🐺", "눈보라와 함께 달리는 거대한 늑대", 14.0),
        Boss("skeleton_knight", "해골 기사", "💀", "옛 성터를 지키는 쓰러지지 않는 기사", 15.0),
        Boss("spider_queen", "독거미 여왕", "🕷️", "동굴 깊은 곳에 거미줄을 친 여왕", 16.0),
        Boss("ogre_lord", "오우거 군주", "👹", "바위를 던지는 산의 군주", 18.0),
        Boss("fire_dragon", "화염 드래곤", "🐉", "화산에 잠든 전설의 용", 20.0),
    )

    /** 이번 주 보스 (주 번호로 돌아가며 나온다) */
    fun bossFor(weekKey: String): Boss {
        val n = weekKey.filter { it.isDigit() }.toLongOrNull() ?: 0L // W2026-49 → 202649
        return bosses[(n % bosses.size).toInt()]
    }

    /** 레벨에 맞는 기준 전투력 (장비 없이 레벨만 올린 캐릭터의 전투력과 비슷하게) */
    fun referencePower(level: Int): Int = 40 * level.coerceAtLeast(1) + 60

    fun maxHp(boss: Boss, level: Int): Int = (boss.hpKm * referencePower(level)).roundToInt()

    /** 피해 = 달린 거리(km) × 전투력 (버림) */
    fun damage(distanceMeters: Double, combatPower: Int): Int = (distanceMeters / 1000.0 * combatPower).toInt().coerceAtLeast(0)

    /** 처치 보상 골드 */
    fun rewardGold(level: Int): Int = 300 + 30 * level.coerceAtLeast(1)

    /** 처치 보상 장비 등급: 희귀 10 : 영웅 4 : 전설 1 */
    private val rewardRarities = listOf(Rarity.RARE to 10, Rarity.EPIC to 4, Rarity.LEGENDARY to 1)

    fun rewardItem(level: Int, random: Random): Drop.NewItem {
        var pick = random.nextInt(rewardRarities.sumOf { it.second })
        val rarity = rewardRarities.first { (_, w) -> (pick < w).also { pick -= w } }.first
        val template = ItemCatalog.all[random.nextInt(ItemCatalog.all.size)]
        return Drop.NewItem(
            template.id, rarity, level, ItemFactory.rollStats(template, rarity, level, random),
            ItemAffix.roll(template.slot, rarity, random),
        )
    }

    fun weekKey(now: Instant, zone: ZoneId): String = QuestEngine.periodKey(QuestPeriod.WEEKLY, now, zone)

    private fun weekStart(now: Instant, zone: ZoneId): Instant = QuestEngine.periodStart(QuestPeriod.WEEKLY, now, zone)

    /** 이번 주에 저장된 러닝만 */
    fun thisWeek(runs: List<RaidRunInput>, now: Instant, zone: ZoneId): List<RaidRunInput> {
        val from = weekStart(now, zone).toEpochMilli()
        return runs.filter { it.endedAt >= from && it.endedAt <= now.toEpochMilli() }
    }

    /**
     * 이번 주 보스 상태. 최대 체력은 이번 주 첫 러닝 때 정해진 값을 쓰고(그 뒤 레벨이 올라도 그대로),
     * 아직 싸우지 않았으면 지금 레벨로 계산한다.
     */
    fun status(runs: List<RaidRunInput>, level: Int, now: Instant, zone: ZoneId): RaidStatus {
        val week = thisWeek(runs, now, zone).sortedBy { it.endedAt }
        val key = weekKey(now, zone)
        val boss = bossFor(key)
        val maxHp = week.firstOrNull { it.bossHp > 0 }?.bossHp ?: maxHp(boss, level)
        val end = weekStart(now, zone).atZone(zone).plusWeeks(1).toInstant()
        return RaidStatus(boss, key, maxHp, week.sumOf { it.damage }, week.count { it.damage > 0 }, week.any { it.kill }, end)
    }

    /**
     * 러닝을 저장할 때 보스에게 준 피해를 계산한다. 이미 쓰러뜨린 주에는 null(더 싸우지 않음).
     * @param combatPower 저장 시점의 전투력 (지금 장비 기준)
     */
    fun hit(
        earlierRuns: List<RaidRunInput>,
        distanceMeters: Double,
        combatPower: Int,
        level: Int,
        now: Instant,
        zone: ZoneId,
        random: Random,
    ): RaidHit? {
        val s = status(earlierRuns, level, now, zone)
        if (s.defeated) return null
        val damage = damage(distanceMeters, combatPower)
        if (damage <= 0) return null
        val killed = damage >= s.hpLeft
        return RaidHit(
            boss = s.boss,
            damage = damage,
            maxHp = s.maxHp,
            hpBefore = s.hpLeft,
            killed = killed,
            rewardGold = if (killed) rewardGold(level) else 0,
            rewardItem = if (killed) rewardItem(level, random) else null,
        )
    }
}
