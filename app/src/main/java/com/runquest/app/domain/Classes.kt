package com.runquest.app.domain

import kotlin.math.min
import kotlin.math.roundToInt

/** 직업별 패시브 스킬. 전투력(세부 스테이터스)에만 영향을 준다. */
data class PassiveSkill(val name: String, val description: String)

/**
 * 직업. 레벨이 오를 때 주 스탯이 가장 많이, 부 스탯이 그다음으로 오르고, 공격력은 주 스탯과 부 스탯으로 정해진다.
 * 직업은 캐릭터를 만들 때 고르고 바꿀 수 없다(다른 직업은 새 캐릭터로 키운다).
 */
enum class CharacterClass(
    val label: String,
    val primary: StatType,
    val secondary: StatType,
    val passive: PassiveSkill,
    val description: String,
) {
    KNIGHT(
        "기사", StatType.STRENGTH, StatType.AGILITY,
        PassiveSkill("철벽", "방어력 +25%"),
        "검과 방패로 버티는 수호자",
    ),
    WARRIOR(
        "전사", StatType.STRENGTH, StatType.AGILITY,
        PassiveSkill("투지", "공격력 +15%"),
        "큰 도끼를 휘두르는 돌격대",
    ),
    ARCHER(
        "궁수", StatType.AGILITY, StatType.STRENGTH,
        PassiveSkill("매의 눈", "치명타 확률 +10%p"),
        "멀리서 정확히 쏘는 사냥꾼",
    ),
    MAGE(
        "마법사", StatType.INTELLIGENCE, StatType.WILLPOWER,
        PassiveSkill("마력 증폭", "공격력 +20%"),
        "지팡이로 마법을 다루는 학자",
    ),
    ROGUE(
        "도적", StatType.AGILITY, StatType.STRENGTH,
        PassiveSkill("급소 찌르기", "치명타 피해 +40%p"),
        "단검으로 급소를 노리는 그림자",
    ),
    PRIEST(
        "사제", StatType.WILLPOWER, StatType.INTELLIGENCE,
        PassiveSkill("신의 가호", "방어력·체력 +30%"),
        "빛의 힘으로 버티는 수도자",
    ),
    ;

    companion object {
        fun fromName(name: String?): CharacterClass? = entries.firstOrNull { it.name == name }
    }
}

/**
 * 레벨에 따른 기본 능력치. 모든 능력치는 4 에서 시작하고, 레벨마다 주 스탯 +3, 부 스탯 +1, 지구력 +1 이 오른다.
 * (러닝 기록은 경험치로만 반영된다)
 */
object ClassGrowth {
    const val BASE = 4
    const val PRIMARY_PER_LEVEL = 3
    const val SECONDARY_PER_LEVEL = 1
    const val ENDURANCE_PER_LEVEL = 1

    fun baseStats(cls: CharacterClass, level: Int): CharacterStats {
        val lv = level.coerceAtLeast(1)
        return CharacterStats.of(
            StatType.entries.associateWith { type ->
                BASE + lv * when (type) {
                    cls.primary -> PRIMARY_PER_LEVEL
                    cls.secondary -> SECONDARY_PER_LEVEL
                    StatType.ENDURANCE -> ENDURANCE_PER_LEVEL
                    else -> 0
                }
            },
        )
    }
}

/** 세부 스테이터스 */
data class CombatStats(
    val attack: Int,
    val defense: Int,
    val health: Int,
    /** 치명타 확률 (0.0 ~ 1.0) */
    val critRate: Double,
    /** 치명타 피해 배율 (1.5 = 150%) */
    val critDamage: Double,
    /** 회피율 (0.0 ~ 1.0) */
    val evasion: Double,
) {
    /** 치명타를 고려한 평균 피해 배율 */
    val critMultiplier: Double get() = 1 + critRate * (critDamage - 1)

    /** 전투력 = 공격력 × 치명타 기대 배율 + 방어력 × 2 + 체력 ÷ 10 */
    val combatPower: Int get() = (attack * critMultiplier + defense * 2 + health / 10.0).roundToInt()
}

/** 능력치 → 세부 스테이터스 (패시브 스킬 포함) */
object Combat {
    const val MAX_CRIT = 0.5
    const val MAX_EVASION = 0.3

    fun compute(cls: CharacterClass, level: Int, total: CharacterStats): CombatStats {
        var attack = total[cls.primary] * 4.0 + total[cls.secondary]
        var defense = total.endurance * 2.0 + total.strength
        var health = 100.0 + total.endurance * 10 + level.coerceAtLeast(1) * 20
        var critRate = min(MAX_CRIT, total.agility * 0.002)
        var critDamage = 1.5 + total.strength * 0.005
        val evasion = min(MAX_EVASION, total.agility * 0.001)
        when (cls) {
            CharacterClass.KNIGHT -> defense *= 1.25
            CharacterClass.WARRIOR -> attack *= 1.15
            CharacterClass.ARCHER -> critRate += 0.10
            CharacterClass.MAGE -> attack *= 1.20
            CharacterClass.ROGUE -> critDamage += 0.40
            CharacterClass.PRIEST -> {
                defense *= 1.30
                health *= 1.30
            }
        }
        return CombatStats(attack.roundToInt(), defense.roundToInt(), health.roundToInt(), critRate, critDamage, evasion)
    }
}
