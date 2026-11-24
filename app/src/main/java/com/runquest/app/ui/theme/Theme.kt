package com.runquest.app.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.runquest.app.domain.Rarity

/*
 * RunQuest 색 체계
 *
 * 모든 화면은 아래 두 곳의 색만 쓴다 (화면 코드에 색 코드를 직접 쓰지 않는다).
 * - MaterialTheme.colorScheme : 배경·표면·글자·기본(보라) 색
 * - AppTheme.colors           : 보상(골드)·성공(초록)·위험(빨강)·아이템 등급·차트·지도·지도 위 오버레이
 *
 * 글자로 쓰는 색은 라이트·다크 각각 배경(background)과 카드(surfaceContainer) 위에서 WCAG 4.5:1 이상,
 * 아이콘·막대·지도 선은 3:1 이상이다. ThemeContrastTest 가 이 기준을 검사한다.
 */

private val Purple80 = Color(0xFFB69CFF)
private val Purple40 = Color(0xFF5B3FC4)

internal val LightColors = lightColorScheme(
    primary = Purple40,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8DEFF),
    onPrimaryContainer = Color(0xFF1C0062),
    secondary = Color(0xFF8A5D00),
    onSecondary = Color.White,
    tertiary = Color(0xFF1E7A45),
    onTertiary = Color.White,
    error = Color(0xFFC62828),
    onError = Color.White,
    background = Color(0xFFFBF8FF),
    onBackground = Color(0xFF1C1B22),
    surface = Color(0xFFFBF8FF),
    onSurface = Color(0xFF1C1B22),
    surfaceVariant = Color(0xFFE7E0F0),
    onSurfaceVariant = Color(0xFF4A4458),
    surfaceContainer = Color(0xFFF1ECF8),
    outline = Color(0xFF7A7289),
)

internal val DarkColors = darkColorScheme(
    primary = Purple80,
    onPrimary = Color(0xFF2A1260),
    primaryContainer = Color(0xFF3D2A7A),
    onPrimaryContainer = Color(0xFFE8DEFF),
    secondary = Color(0xFFF2B33D),
    onSecondary = Color(0xFF3A2700),
    tertiary = Color(0xFF5CC48A),
    onTertiary = Color(0xFF00391C),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF410002),
    background = Color(0xFF14121C),
    onBackground = Color(0xFFE6E1EC),
    surface = Color(0xFF14121C),
    onSurface = Color(0xFFE6E1EC),
    surfaceVariant = Color(0xFF2A2638),
    onSurfaceVariant = Color(0xFFCAC3D6),
    surfaceContainer = Color(0xFF1E1B29),
    outline = Color(0xFF948DA3),
)

/** Material 색 체계에 없는 앱 전용 색 (라이트·다크 각각 정의) */
@Immutable
data class AppColors(
    /** 골드·XP·보상·최고 기록 (글자·아이콘) */
    val reward: Color,
    /** 완료·장비 보너스·빨라짐 (글자·막대) */
    val success: Color,
    /** 오류·경고 글자 */
    val danger: Color,
    /** 종료 버튼처럼 빨간 바탕의 버튼 */
    val dangerContainer: Color,
    val onDangerContainer: Color,
    /** 아이템 등급 색 (글자·아이콘·테두리) */
    val rarityCommon: Color,
    val rarityUncommon: Color,
    val rarityRare: Color,
    val rarityEpic: Color,
    val rarityLegendary: Color,
    /** 구간 막대 (dataviz 검증값) */
    val chartBar: Color,
    val chartHighlight: Color,
    /** 지도 위 경로 선과 현재 위치 점 */
    val mapRoute: Color,
    val mapLocation: Color,
    /** 다크 모드에서는 지도 타일을 어둡게 바꿔 그린다 */
    val darkMap: Boolean,
    /** 지도 위에 띄우는 칩·배너의 바탕 (두 모드 모두 어두운 반투명) */
    val overlay: Color,
    val onOverlay: Color,
    /** 오버레이 위 GPS 상태 점 */
    val overlayGood: Color,
    val overlayWarn: Color,
    val overlayBad: Color,
    val overlayMuted: Color,
) {
    fun rarity(r: Rarity): Color = when (r) {
        Rarity.COMMON -> rarityCommon
        Rarity.UNCOMMON -> rarityUncommon
        Rarity.RARE -> rarityRare
        Rarity.EPIC -> rarityEpic
        Rarity.LEGENDARY -> rarityLegendary
    }
}

private val Overlay = Color(0xCC000000)

internal val LightAppColors = AppColors(
    reward = Color(0xFF8A5D00),
    success = Color(0xFF1E7A45),
    danger = Color(0xFFC62828),
    dangerContainer = Color(0xFFC93439),
    onDangerContainer = Color.White,
    rarityCommon = Color(0xFF5F5F66),
    rarityUncommon = Color(0xFF2B7A30),
    rarityRare = Color(0xFF1A5FB4),
    rarityEpic = Color(0xFF8E24AA),
    rarityLegendary = Color(0xFFB54A00),
    chartBar = Color(0xFF8F7CD6),
    chartHighlight = Color(0xFFB37800),
    mapRoute = Purple40,
    mapLocation = Color(0xFFF2B33D),
    darkMap = false,
    overlay = Overlay,
    onOverlay = Color.White,
    overlayGood = Color(0xFF34C759),
    overlayWarn = Color(0xFFF2B33D),
    overlayBad = Color(0xFFFF6B6B),
    overlayMuted = Color(0xFF9A9AA0),
)

internal val DarkAppColors = AppColors(
    reward = Color(0xFFF2B33D),
    success = Color(0xFF5CC48A),
    danger = Color(0xFFFF6B6B),
    dangerContainer = Color(0xFFC93439),
    onDangerContainer = Color.White,
    rarityCommon = Color(0xFFBDBDBD),
    rarityUncommon = Color(0xFF81C784),
    rarityRare = Color(0xFF64B5F6),
    rarityEpic = Color(0xFFCE93D8),
    rarityLegendary = Color(0xFFFFB74D),
    chartBar = Color(0xFF7C6AB8),
    chartHighlight = Color(0xFFBF8420),
    mapRoute = Purple80,
    mapLocation = Color(0xFFF2B33D),
    darkMap = true,
    overlay = Overlay,
    onOverlay = Color.White,
    overlayGood = Color(0xFF34C759),
    overlayWarn = Color(0xFFF2B33D),
    overlayBad = Color(0xFFFF6B6B),
    overlayMuted = Color(0xFF9A9AA0),
)

val LocalAppColors = staticCompositionLocalOf { LightAppColors }

object AppTheme {
    val colors: AppColors
        @Composable @ReadOnlyComposable get() = LocalAppColors.current
}

// 자주 쓰는 앱 색의 짧은 이름 (현재 테마를 따른다)
val Gold: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.reward
val XpGreen: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.success
val Danger: Color
    @Composable @ReadOnlyComposable get() = LocalAppColors.current.danger

@Composable
fun RunQuestTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppColors provides if (darkTheme) DarkAppColors else LightAppColors) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
    }
}

/** 지도 위 칩·배너처럼 항상 어두운 오버레이 위에 그리는 내용: 다크 팔레트와 흰 글자를 쓴다. */
@Composable
fun OnDarkOverlay(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppColors provides DarkAppColors, LocalContentColor provides DarkAppColors.onOverlay) {
        content()
    }
}
