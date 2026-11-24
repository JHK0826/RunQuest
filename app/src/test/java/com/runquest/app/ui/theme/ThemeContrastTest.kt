package com.runquest.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.runquest.app.domain.Rarity
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 색 대비 검사 (WCAG 2.x). 글자로 쓰는 색은 4.5:1, 아이콘·막대·지도 선은 3:1 이상이어야 한다.
 * 라이트·다크 각각 배경(background)과 카드(surfaceContainer) 두 표면 위에서 확인한다.
 */
class ThemeContrastTest {

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb).toDouble()
    }

    private fun check(mode: String, scheme: ColorScheme, colors: AppColors) {
        val surfaces = mapOf("background" to scheme.background, "surfaceContainer" to scheme.surfaceContainer)
        val text = mutableMapOf(
            "reward" to colors.reward,
            "success" to colors.success,
            "danger" to colors.danger,
            "primary" to scheme.primary,
            "onSurfaceVariant" to scheme.onSurfaceVariant,
        )
        Rarity.entries.forEach { text["rarity ${it.name}"] = colors.rarity(it) }
        val graphics = mapOf("chartBar" to colors.chartBar, "chartHighlight" to colors.chartHighlight)

        val failures = mutableListOf<String>()
        for ((surfaceName, surface) in surfaces) {
            text.forEach { (name, c) ->
                val r = contrast(c, surface)
                if (r < 4.5) failures += "$mode $name on $surfaceName = %.2f (< 4.5)".format(r)
            }
            graphics.forEach { (name, c) ->
                val r = contrast(c, surface)
                if (r < 3.0) failures += "$mode $name on $surfaceName = %.2f (< 3.0)".format(r)
            }
        }
        val button = contrast(colors.onDangerContainer, colors.dangerContainer)
        if (button < 4.5) failures += "$mode danger button text = %.2f (< 4.5)".format(button)
        val overlay = contrast(colors.onOverlay, colors.overlay.copy(alpha = 1f))
        if (overlay < 4.5) failures += "$mode overlay text = %.2f (< 4.5)".format(overlay)

        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun lightThemeMeetsContrast() = check("light", LightColors, LightAppColors)

    @Test
    fun darkThemeMeetsContrast() = check("dark", DarkColors, DarkAppColors)

    @Test
    fun mapRouteIsVisibleOnMapTiles() {
        // 밝은 OSM 타일 바탕(#F2EFE9)과 다크 필터를 씌운 바탕(#0D1016)
        assertTrue(contrast(LightAppColors.mapRoute, Color(0xFFF2EFE9)) >= 3.0)
        assertTrue(contrast(DarkAppColors.mapRoute, Color(0xFF0D1016)) >= 3.0)
    }
}
