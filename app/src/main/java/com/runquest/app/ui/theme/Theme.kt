package com.runquest.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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

@Composable
fun RunQuestTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
