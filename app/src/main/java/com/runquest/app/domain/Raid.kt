package com.runquest.app.domain

import java.time.Instant
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

/** 주간 월드보스. 매주(월요일 0시) 다른 보스가 나오고, 모든 사용자가 같은 보스를 때린다. 체력은 무한대. */
data class Boss(
    val id: String,
    val name: String,
    val emoji: String,
    val description: String,
)

/** 러닝을 마친 뒤의 이번 주 월드보스 피해 (보상 창) */
data class RaidHit(
    val boss: Boss,
    /** 이 러닝까지 더한 이번 주 총 러닝 거리 (모든 캐릭터) */
    val weekDistanceMeters: Double,
    /** 지금 전투력 */
    val combatPower: Int,
) {
    /** 이번 주 피해 = 이번 주 총 거리(km) × 전투력 */
    val weekDamage: Long get() = Raid.damage(weekDistanceMeters, combatPower)
}

/** 월드보스 랭킹 항목 (leaderboard 와 같은 방식으로 사용자마다 1개) */
data class WorldBossEntry(
    val uid: String,
    val nickname: String,
    val level: Int,
    val damage: Long,
    val runCount: Int,
)

/** 이번 주 거리에 쓰는 러닝 정보 */
data class RaidRunInput(val endedAt: Long, val distanceMeters: Double)

/**
 * 주간 순위 보상 등급. 위에서부터 처음 맞는 등급을 받는다.
 * @param gold 기본 골드 (레벨 보정 전)
 * @param rarity 보상 장비 등급 (없으면 null)
 */
enum class RaidTier(val label: String, val condition: String, val gold: Int, val rarity: Rarity?) {
    CHAMPION("1위", "1위", 2_000, Rarity.LEGENDARY),
    TOP3("2~3위", "2~3위", 1_200, Rarity.EPIC),
    TOP10("4~10위", "4~10위", 800, Rarity.RARE),
    UPPER_HALF("상위 50%", "참여자 중 상위 50%", 500, Rarity.UNCOMMON),
    PARTICIPANT("참여", "피해를 1 이상 준 모든 사용자", 300, null),
}

/** 보상 내용 (골드는 받는 캐릭터 레벨로 보정) */
data class RaidReward(val tier: RaidTier, val gold: Int, val item: Drop.NewItem?)

object Raid {
    val bosses = listOf(
        Boss("goblin_chief", "고블린 족장", "👺", "숲길을 막아선 고블린 무리의 우두머리"),
        Boss("frost_wolf", "서리 늑대", "🐺", "눈보라와 함께 달리는 거대한 늑대"),
        Boss("skeleton_knight", "해골 기사", "💀", "옛 성터를 지키는 쓰러지지 않는 기사"),
        Boss("spider_queen", "독거미 여왕", "🕷️", "동굴 깊은 곳에 거미줄을 친 여왕"),
        Boss("ogre_lord", "오우거 군주", "👹", "바위를 던지는 산의 군주"),
        Boss("fire_dragon", "화염 드래곤", "🐉", "화산에 잠든 전설의 용"),
    )

    /** 보상을 받았는지 기록하는 퀘스트 완료 id (기간 키 = 그 주 키). 퀘스트 기록과 함께 동기화되어 기기를 바꿔도 두 번 받지 않는다. */
    const val REWARD_QUEST_ID = "world_boss_reward"

    /** 이번 주 보스 (주 번호로 돌아가며 나온다) */
    fun bossFor(weekKey: String): Boss {
        val n = weekKey.filter { it.isDigit() }.toLongOrNull() ?: 0L // W2026-49 → 202649
        return bosses[(n % bosses.size).toInt()]
    }

    /** 피해 = 달린 거리(km) × 전투력 (버림) */
    fun damage(distanceMeters: Double, combatPower: Int): Long = (distanceMeters / 1000.0 * combatPower).toLong().coerceAtLeast(0)

    fun weekKey(now: Instant, zone: ZoneId): String = QuestEngine.periodKey(QuestPeriod.WEEKLY, now, zone)

    fun weekStart(now: Instant, zone: ZoneId): Instant = QuestEngine.periodStart(QuestPeriod.WEEKLY, now, zone)

    /** 이번 주가 끝나는 시각 (다음 보스가 나오는 월요일 0시) */
    fun weekEnd(now: Instant, zone: ZoneId): Instant = weekStart(now, zone).atZone(zone).plusWeeks(1).toInstant()

    /** 지난주 키 (지난주 순위 보상) */
    fun lastWeekKey(now: Instant, zone: ZoneId): String = weekKey(weekStart(now, zone).minusSeconds(1), zone)

    private fun thisWeek(runs: List<RaidRunInput>, now: Instant, zone: ZoneId): List<RaidRunInput> {
        val from = weekStart(now, zone).toEpochMilli()
        return runs.filter { it.endedAt >= from && it.endedAt <= now.toEpochMilli() }
    }

    /** 이번 주 총 러닝 거리(m, 모든 캐릭터) */
    fun weekDistance(runs: List<RaidRunInput>, now: Instant, zone: ZoneId): Double = thisWeek(runs, now, zone).sumOf { it.distanceMeters }

    /** 이번 주 러닝 수 */
    fun weekRunCount(runs: List<RaidRunInput>, now: Instant, zone: ZoneId): Int = thisWeek(runs, now, zone).count { it.distanceMeters > 0 }

    /** 이번 주 피해 = 이번 주 총 러닝 거리(km) × 전투력 (지금 장비로 바뀐다) */
    fun weekDamage(runs: List<RaidRunInput>, combatPower: Int, now: Instant, zone: ZoneId): Long =
        damage(weekDistance(runs, now, zone), combatPower)

    /** 러닝을 저장할 때: 이 러닝까지 더한 이번 주 거리와 전투력. 거리가 0 이면 null. */
    fun hit(earlierRuns: List<RaidRunInput>, distanceMeters: Double, combatPower: Int, now: Instant, zone: ZoneId): RaidHit? {
        if (distanceMeters <= 0) return null
        return RaidHit(bossFor(weekKey(now, zone)), weekDistance(earlierRuns, now, zone) + distanceMeters, combatPower)
    }

    /** 순위([rank], 1부터)와 참여자 수로 보상 등급을 정한다. 피해가 없으면 null. */
    fun tier(rank: Int, participants: Int, damage: Long): RaidTier? = when {
        damage <= 0 || rank <= 0 -> null
        rank == 1 -> RaidTier.CHAMPION
        rank <= 3 -> RaidTier.TOP3
        rank <= 10 -> RaidTier.TOP10
        rank <= ceil(participants * 0.5).toInt() -> RaidTier.UPPER_HALF
        else -> RaidTier.PARTICIPANT
    }

    /** 골드 = 기본 골드 × (1 + 0.05 × (레벨 − 1)) */
    fun rewardGold(tier: RaidTier, level: Int): Int = (tier.gold * (1 + 0.05 * (level.coerceAtLeast(1) - 1))).roundToInt()

    /** 보상 내용. 장비는 등급에 맞는 무작위 종류(받는 캐릭터 레벨, 방어구·장신구면 수식어). */
    fun reward(tier: RaidTier, level: Int, random: Random): RaidReward {
        val item = tier.rarity?.let { rarity ->
            val template = ItemCatalog.all[random.nextInt(ItemCatalog.all.size)]
            Drop.NewItem(
                template.id, rarity, level, ItemFactory.rollStats(template, rarity, level, random),
                ItemAffix.roll(template.slot, rarity, random),
            )
        }
        return RaidReward(tier, rewardGold(tier, level), item)
    }
}
