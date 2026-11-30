package com.runquest.app.domain

import com.runquest.app.domain.model.Pace
import kotlin.math.floor

/** 페이스 구간별 경험치 배율. */
data class PaceBand(
    /** 이 구간에 속하는 최대 페이스(초/km, 미만). */
    val maxPaceSecPerKm: Double,
    val multiplier: Double,
    val label: String,
)

data class XpBreakdown(
    val distanceMeters: Double,
    val paceSecPerKm: Double?,
    val band: PaceBand,
    val baseXp: Int,
    val totalXp: Int,
)

/**
 * 경험치 = 이동 거리(km) × 100 × 페이스 배율.
 * 빠르게 달릴수록 같은 거리에서도 더 많은 경험치를 얻는다.
 */
object ExperienceCalculator {
    const val XP_PER_KM = 100

    val paceBands: List<PaceBand> = listOf(
        PaceBand(maxPaceSecPerKm = 270.0, multiplier = 2.0, label = "질주"),   // 4'30" 미만
        PaceBand(maxPaceSecPerKm = 330.0, multiplier = 1.6, label = "고속"),   // 4'30" ~ 5'30"
        PaceBand(maxPaceSecPerKm = 420.0, multiplier = 1.3, label = "러닝"),   // 5'30" ~ 7'00"
        PaceBand(maxPaceSecPerKm = 540.0, multiplier = 1.0, label = "조깅"),   // 7'00" ~ 9'00"
        PaceBand(maxPaceSecPerKm = Double.POSITIVE_INFINITY, multiplier = 0.5, label = "걷기"), // 9'00" 이상
    )

    fun bandFor(paceSecPerKm: Double?): PaceBand {
        if (paceSecPerKm == null) return paceBands.last()
        return paceBands.first { paceSecPerKm < it.maxPaceSecPerKm }
    }

    fun calculate(distanceMeters: Double, activeMillis: Long): XpBreakdown {
        val pace = Pace.secPerKm(distanceMeters, activeMillis)
        val band = bandFor(pace)
        val base = distanceMeters / 1000.0 * XP_PER_KM
        return XpBreakdown(
            distanceMeters = distanceMeters,
            paceSecPerKm = pace,
            band = band,
            baseXp = floor(base).toInt(),
            totalXp = floor(base * band.multiplier).toInt(),
        )
    }
}

data class LevelInfo(
    val level: Int,
    /** 현재 레벨에서 쌓은 경험치 */
    val xpIntoLevel: Long,
    /** 다음 레벨까지 필요한 총 경험치 (최대 레벨이면 0) */
    val xpForNextLevel: Long,
) {
    val isMaxLevel: Boolean get() = xpForNextLevel == 0L
    val progress: Float get() = if (isMaxLevel) 1f else (xpIntoLevel.toFloat() / xpForNextLevel).coerceIn(0f, 1f)
}

/** 칭호 단계. 칭호 = 단계 + 직업 (예: 숙련 마법사). 단계마다 캐릭터 복장이 좋아진다. */
data class CharacterTier(val minLevel: Int, val rank: String) {
    fun title(cls: CharacterClass): String = "$rank ${cls.label}"
}

/**
 * 레벨 n → n+1 에 필요한 경험치 = 100 + 50 × (n - 1).
 * (Lv1→2: 100XP ≈ 조깅 1km, Lv9→10: 500XP)
 */
object LevelSystem {
    const val MAX_LEVEL = 99

    fun xpToNextLevel(level: Int): Long = 100L + 50L * (level - 1)

    /** 레벨 1에서 [level] 에 도달하기까지 필요한 누적 경험치. */
    fun totalXpForLevel(level: Int): Long {
        val n = (level - 1).toLong()
        return 100L * n + 50L * n * (n - 1) / 2
    }

    fun levelInfo(totalXp: Long): LevelInfo {
        val xp = totalXp.coerceAtLeast(0)
        var level = 1
        while (level < MAX_LEVEL && xp >= totalXpForLevel(level + 1)) level++
        return if (level == MAX_LEVEL) {
            LevelInfo(level, xp - totalXpForLevel(level), 0)
        } else {
            LevelInfo(level, xp - totalXpForLevel(level), xpToNextLevel(level))
        }
    }

    val tiers: List<CharacterTier> = listOf(
        CharacterTier(1, "견습"),
        CharacterTier(5, "초보"),
        CharacterTier(10, "숙련"),
        CharacterTier(20, "베테랑"),
        CharacterTier(35, "영웅"),
        CharacterTier(50, "전설의"),
    )

    fun tierFor(level: Int): CharacterTier = tiers.last { level >= it.minLevel }

    /** 칭호 단계 번호 (0 = 견습) */
    fun tierIndex(level: Int): Int = tiers.indexOfLast { level >= it.minLevel }.coerceAtLeast(0)

    /** 다음 칭호. 마지막 단계면 null */
    fun nextTier(level: Int): CharacterTier? = tiers.firstOrNull { it.minLevel > level }
}
