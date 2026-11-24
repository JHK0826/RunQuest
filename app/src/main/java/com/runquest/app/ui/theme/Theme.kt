package com.runquest.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val Gold = Color(0xFFF2B33D)
val XpGreen = Color(0xFF4CAF7A)
val Danger = Color(0xFFE5484D)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB69CFF),
    onPrimary = Color(0xFF2A1260),
    primaryContainer = Color(0xFF3D2A7A),
    onPrimaryContainer = Color(0xFFE8DEFF),
    secondary = Gold,
    onSecondary = Color(0xFF3A2700),
    tertiary = XpGreen,
    background = Color(0xFF14121C),
    surface = Color(0xFF14121C),
    surfaceVariant = Color(0xFF2A2638),
    surfaceContainer = Color(0xFF1E1B29),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B3FC4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8DEFF),
    onPrimaryContainer = Color(0xFF1C0062),
    secondary = Color(0xFFB37800),
    onSecondary = Color.White,
    tertiary = Color(0xFF2E8B57),
    background = Color(0xFFFBF8FF),
    surface = Color(0xFFFBF8FF),
    surfaceVariant = Color(0xFFE7E0F0),
    surfaceContainer = Color(0xFFF1ECF8),
)

/**
 * 차트 색. dataviz 검증 스크립트로 라이트(표면 #F1ECF8)·다크(표면 #1E1B29) 각각
 * 명도 범위·채도·색각 이상 구분(ΔE)·표면 대비 3:1 을 통과한 값이다.
 */
data class ChartColors(
    /** 일반 막대 */
    val bar: Color,
    /** 강조 막대 (최고 구간) */
    val highlight: Color,
)

private val LightChart = ChartColors(bar = Color(0xFF8F7CD6), highlight = Color(0xFFB37800))
private val DarkChart = ChartColors(bar = Color(0xFF7C6AB8), highlight = Color(0xFFBF8420))

val LocalChartColors = staticCompositionLocalOf { LightChart }

@Composable
fun RunQuestTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalChartColors provides if (darkTheme) DarkChart else LightChart) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
    }
}
