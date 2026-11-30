package com.runquest.app.domain

/**
 * 캐릭터 외형. 모두 [AppearanceOptions] 목록의 번호다.
 * @param outfit 직업 복장의 색 (직업마다 3가지)
 */
data class Appearance(
    val skin: Int = 1,
    val face: Int = 0,
    val hairStyle: Int = 0,
    val hairColor: Int = 1,
    val outfit: Int = 0,
) {
    /** 범위를 벗어난 값(예: 옛 데이터)을 안전한 값으로 맞춘다 */
    fun normalized() = Appearance(
        skin = skin.coerceIn(0, AppearanceOptions.skins.lastIndex),
        face = face.coerceIn(0, AppearanceOptions.faces.lastIndex),
        hairStyle = hairStyle.coerceIn(0, AppearanceOptions.hairStyles.lastIndex),
        hairColor = hairColor.coerceIn(0, AppearanceOptions.hairColors.lastIndex),
        outfit = outfit.coerceIn(0, AppearanceOptions.OUTFITS_PER_CLASS - 1),
    )
}

/** 외형 선택지 이름 (그림은 ui/character/art/CharacterArt.kt) */
object AppearanceOptions {
    val skins = listOf("밝은 피부", "보통 피부", "노란 피부", "구릿빛 피부", "갈색 피부", "짙은 피부")
    val faces = listOf("동그란 눈", "웃는 눈", "또렷한 눈", "진지한 눈")
    val hairStyles = listOf("짧은 머리", "뻗친 머리", "단발", "긴 머리", "양갈래", "까까머리")
    val hairColors = listOf("검정", "갈색", "밤색", "금발", "빨강", "은발", "파랑", "분홍")
    const val OUTFITS_PER_CLASS = 3

    /** 직업별 복장 색 이름 */
    fun outfits(cls: CharacterClass): List<String> = when (cls) {
        CharacterClass.KNIGHT -> listOf("파랑", "빨강", "검정")
        CharacterClass.WARRIOR -> listOf("빨강", "갈색", "초록")
        CharacterClass.ARCHER -> listOf("초록", "갈색", "청록")
        CharacterClass.MAGE -> listOf("파랑", "보라", "빨강")
        CharacterClass.ROGUE -> listOf("검정", "보라", "남색")
        CharacterClass.PRIEST -> listOf("흰색", "하늘색", "금색")
    }
}

/** 그림을 그리는 데 필요한 캐릭터 정보 */
data class HeroLook(
    val cls: CharacterClass,
    /** 칭호 단계 0~5 ([LevelSystem.tierIndex]) */
    val tier: Int,
    val appearance: Appearance,
)

/** 한 사람이 여러 캐릭터를 키울 수 있다. 캐릭터마다 레벨·골드·아이템·러닝 기록이 따로다. */
object HeroRules {
    const val MAX_HEROES = 6
    const val NAME_MAX = 12
}
