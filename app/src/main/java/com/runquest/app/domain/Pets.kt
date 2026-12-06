package com.runquest.app.domain

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 펫 종류. 거점에서 얻은 알을 달려서 부화시키면 나온다.
 * 종마다 주로 올려 주는 능력치가 다르다(구름토끼는 다섯 능력치를 고르게).
 * 이름과 그림(tools/pixel_pets.py)은 이 프로젝트에서 직접 만들었다.
 *
 * @param mainStat 주로 올려 주는 능력치. 균형형은 null
 * @param baseStats 일반 등급·Lv.1·강화 0 일 때의 능력치
 */
enum class PetSpecies(
    val label: String,
    val mainStat: StatType?,
    val baseStats: CharacterStats,
    val description: String,
) {
    ROCK_BEAR("바위곰", StatType.STRENGTH, CharacterStats(5, 1, 0, 0, 0), "등에 바위를 지고 다니는 힘센 곰"),
    MOSS_TURTLE("이끼거북", StatType.ENDURANCE, CharacterStats(0, 5, 0, 1, 0), "등껍질에 이끼가 자란 끈기 있는 거북"),
    WIND_FOX("바람여우", StatType.AGILITY, CharacterStats(1, 0, 5, 0, 0), "바람처럼 날쌘 여우"),
    EMBER_SPARROW("불씨참새", StatType.WILLPOWER, CharacterStats(0, 0, 1, 5, 0), "꺼지지 않는 불씨를 품은 참새"),
    STAR_OWL("별부엉이", StatType.INTELLIGENCE, CharacterStats(0, 0, 0, 1, 5), "밤하늘의 별을 읽는 부엉이"),
    CLOUD_RABBIT("구름토끼", null, CharacterStats(1, 1, 1, 1, 1), "구름처럼 가벼운, 무엇이든 조금씩 잘하는 토끼"),
    ;

    /** 주 능력치 이름 (균형형은 "균형") */
    val mainLabel: String get() = mainStat?.label ?: "균형"

    companion object {
        fun fromName(name: String?): PetSpecies? = entries.firstOrNull { it.name == name }
    }
}

/** 보유 중인 펫 1마리 */
data class Pet(
    val id: Long,
    val species: PetSpecies,
    val rarity: Rarity,
    /** 부화(또는 합성)할 때의 캐릭터 레벨 */
    val level: Int,
    val enhanceLevel: Int = 0,
    /** 지금 캐릭터와 동행 중인지 (캐릭터마다 1마리) */
    val companion: Boolean = false,
    val acquiredAt: Long = 0L,
) {
    /** 강화 전 능력치 */
    val baseStats: CharacterStats get() = PetStats.base(species, rarity, level)

    /** 최종 능력치 (강화 단계마다 +10%, 장비와 같은 규칙) */
    val stats: CharacterStats get() = Enhancement.apply(baseStats, enhanceLevel)

    /** 등급 + 종 + 강화 (예: 희귀 바람여우 +2) */
    val displayName: String
        get() = buildString {
            append(rarity.label).append(' ').append(species.label)
            if (enhanceLevel > 0) append(" +").append(enhanceLevel)
        }

    val isMaxEnhanced: Boolean get() = enhanceLevel >= Enhancement.MAX_LEVEL
    val enhanceCost: Int get() = Enhancement.cost(rarity, enhanceLevel)
    val enhanceSuccessRate: Double get() = Enhancement.successRate(enhanceLevel + 1)
}

object PetStats {
    /**
     * 강화 전 능력치 = 종 기본값 × 등급 배율 × (1 + 0.05 × (레벨 − 1)), 반올림.
     * 장비([ItemFactory.rollStats])와 같은 배율이고, 무작위 폭은 없다. 0 이 아닌 값은 최소 1.
     */
    fun base(species: PetSpecies, rarity: Rarity, level: Int): CharacterStats {
        val f = rarity.statMultiplier * (1 + 0.05 * (level.coerceAtLeast(1) - 1))
        fun v(base: Int) = if (base == 0) 0 else (base * f).roundToInt().coerceAtLeast(1)
        val b = species.baseStats
        return CharacterStats(v(b.strength), v(b.endurance), v(b.agility), v(b.willpower), v(b.intelligence))
    }

    /** 동행 중인 펫의 능력치 (없으면 0) */
    fun companionBonus(pets: List<Pet>): CharacterStats = pets.firstOrNull { it.companion }?.stats ?: CharacterStats.ZERO
}

/** 보유 중인 알 1개. 가진 알은 모두 달린 거리가 함께 쌓인다. */
data class Egg(
    val id: Long,
    val rarity: Rarity,
    /** 지금까지 쌓인 거리 (m) */
    val progressMeters: Double = 0.0,
    val acquiredAt: Long = 0L,
) {
    val hatchMeters: Double get() = EggRules.hatchMeters(rarity)
    val remainingMeters: Double get() = (hatchMeters - progressMeters).coerceAtLeast(0.0)

    /** 진행률 0.0 ~ 1.0 */
    val progress: Double get() = (progressMeters / hatchMeters).coerceIn(0.0, 1.0)
    val ready: Boolean get() = progressMeters >= hatchMeters
}

object EggRules {
    /** 등급별 부화 거리 (m) */
    fun hatchMeters(rarity: Rarity): Double = when (rarity) {
        Rarity.COMMON -> 2_000.0
        Rarity.UNCOMMON -> 3_000.0
        Rarity.RARE -> 5_000.0
        Rarity.EPIC -> 7_000.0
        Rarity.LEGENDARY -> 10_000.0
    }

    /** 거점에서 나오는 알의 등급 가중치 (합 100) */
    fun weight(rarity: Rarity): Int = when (rarity) {
        Rarity.COMMON -> 50
        Rarity.UNCOMMON -> 30
        Rarity.RARE -> 14
        Rarity.EPIC -> 5
        Rarity.LEGENDARY -> 1
    }

    fun rollRarity(random: Random): Rarity {
        var pick = random.nextInt(Rarity.entries.sumOf(::weight))
        for (rarity in Rarity.entries) {
            if (pick < weight(rarity)) return rarity
            pick -= weight(rarity)
        }
        return Rarity.COMMON
    }
}

/** 알 키우기·부화 */
object Hatchery {
    /** 알을 [meters] 만큼 키운 결과: 아직 자라는 알과 부화할 알 */
    data class Result(val growing: List<Egg>, val hatching: List<Egg>)

    fun advance(eggs: List<Egg>, meters: Double): Result {
        val grown = eggs.map { it.copy(progressMeters = it.progressMeters + meters.coerceAtLeast(0.0)) }
        return Result(grown.filterNot { it.ready }, grown.filter { it.ready })
    }

    /** 부화: 종은 6종 중 무작위, 등급은 알 등급, 레벨은 지금 캐릭터 레벨 (id 0 = 저장 전) */
    fun hatch(egg: Egg, level: Int, random: Random, now: Long): Pet =
        Pet(id = 0, species = PetSpecies.entries[random.nextInt(PetSpecies.entries.size)], rarity = egg.rarity, level = level.coerceAtLeast(1), acquiredAt = now)
}

/**
 * 펫 합성: 같은 등급 펫 [REQUIRED] 마리를 합쳐 다음 등급 펫 1마리를 만든다 (예: 일반 3마리 → 고급 1마리).
 * 동행 중인 펫은 재료로 쓸 수 없고, 전설은 더 올라갈 등급이 없다.
 * 결과의 종은 재료의 종 중에서 고르거나 6종 중 무작위, 레벨은 재료 중 가장 높은 레벨, 강화는 0 부터 다시 시작한다.
 */
object PetSynthesis {
    const val REQUIRED = 3

    fun isMaterial(pet: Pet): Boolean = !pet.companion && Synthesis.next(pet.rarity) != null

    /** 등급별 합성 묶음 (화면 목록) */
    data class Group(val rarity: Rarity, val candidates: List<Pet>) {
        val result: Rarity? get() = Synthesis.next(rarity)
        val canSynthesize: Boolean get() = result != null && candidates.size >= REQUIRED
    }

    /** 재료가 될 수 있는 펫을 등급별로 묶는다 (전설 제외) */
    fun groups(pets: List<Pet>): List<Group> =
        Rarity.entries.filter { Synthesis.next(it) != null }.map { r -> Group(r, pets.filter { it.rarity == r && isMaterial(it) }) }

    /** 고른 재료로 합성할 수 없는 이유. 합성할 수 있으면 null */
    fun problem(materials: List<Pet>): String? = when {
        materials.size != REQUIRED || materials.distinctBy { it.id }.size != REQUIRED -> "펫 ${REQUIRED}마리를 넣어 주세요."
        materials.any { it.companion } -> "동행 중인 펫은 재료로 쓸 수 없어요."
        materials.any { Synthesis.next(it.rarity) == null } -> "전설 펫은 더 합성할 수 없어요."
        materials.map { it.rarity }.distinct().size != 1 -> "같은 등급끼리만 합성할 수 있어요."
        else -> null
    }

    /**
     * 빈 칸을 자동으로 채운다: [chosen] 은 그대로 두고, 같은 등급의 재료 중 강화가 낮고 오래된 순으로 채운다.
     */
    fun autoFill(pets: List<Pet>, rarity: Rarity, chosen: List<Pet> = emptyList()): List<Pet> {
        val kept = chosen.filter { it.rarity == rarity && isMaterial(it) }.distinctBy { it.id }
        val rest = pets.filter { it.rarity == rarity && isMaterial(it) && kept.none { k -> k.id == it.id } }
            .sortedWith(compareBy<Pet> { it.enhanceLevel }.thenBy { it.acquiredAt }.thenBy { it.id })
        return (kept + rest).take(REQUIRED)
    }

    /** 결과로 고를 수 있는 종 (재료의 종) */
    fun speciesChoices(materials: List<Pet>): List<PetSpecies> = materials.map { it.species }.distinct()

    /**
     * 합성 결과 (id 0 = 저장 전). 재료가 맞지 않거나 [species] 가 재료의 종이 아니면 null.
     * @param species 결과 종 (null 이면 6종 중 무작위)
     */
    fun craft(materials: List<Pet>, random: Random, species: PetSpecies? = null, now: Long = System.currentTimeMillis()): Pet? {
        if (problem(materials) != null) return null
        val next = Synthesis.next(materials.first().rarity) ?: return null
        if (species != null && species !in speciesChoices(materials)) return null
        val chosen = species ?: PetSpecies.entries[random.nextInt(PetSpecies.entries.size)]
        return Pet(id = 0, species = chosen, rarity = next, level = materials.maxOf { it.level }, acquiredAt = now)
    }
}
