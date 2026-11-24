package com.runquest.app

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.runquest.app.data.settings.ThemeMode
import com.runquest.app.ui.navigation.AppRoot
import com.runquest.app.ui.theme.RunQuestTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = (application as RunQuestApplication).container.appSettings.settings
        enableEdgeToEdge()
        setContent {
            val mode by settings.collectAsStateWithLifecycle()
            val dark = when (mode.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // 앱에서 고른 테마에 맞춰 상태바·내비게이션바 아이콘 색을 바꾼다
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
                )
                onDispose {}
            }
            RunQuestTheme(darkTheme = dark) {
                val background = MaterialTheme.colorScheme.background
                DisposableEffect(background) {
                    window.setBackgroundDrawable(ColorDrawable(background.toArgb()))
                    onDispose {}
                }
                Surface(Modifier.fillMaxSize(), color = background) {
                    AppRoot()
                }
            }
        }
    }

    private companion object {
        // androidx.activity 의 기본 내비게이션바 스크림 값
        val LIGHT_SCRIM = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val DARK_SCRIM = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
