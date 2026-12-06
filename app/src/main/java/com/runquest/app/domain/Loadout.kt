package com.runquest.app.domain

/**
 * 캐릭터의 최종 능력치·전투력 = 직업·레벨 기본 능력치 + 장착 장비 + 동행 펫.
 * 전투력을 쓰는 곳(캐릭터·인벤토리·던전·월드보스·랭킹)은 모두 여기서 계산해 값이 어긋나지 않게 한다.
 */
object Loadout {
    /** @param items 캐릭터의 아이템 (장착 중인 것만 더한다) */
    fun totalStats(cls: CharacterClass, level: Int, items: List<Item>, companion: Pet? = null): CharacterStats =
        ClassGrowth.baseStats(cls, level) + Equipment.totalBonus(items) + (companion?.stats ?: CharacterStats.ZERO)

    fun combat(cls: CharacterClass, level: Int, items: List<Item>, companion: Pet? = null): CombatStats =
        Combat.compute(cls, level, totalStats(cls, level, items, companion))

    fun combatPower(cls: CharacterClass, level: Int, items: List<Item>, companion: Pet? = null): Int =
        combat(cls, level, items, companion).combatPower
}
