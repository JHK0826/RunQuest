package com.runquest.app.data.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppSettingsTest {
    @Test
    fun settingsPersistAcrossInstances() {
        val first = AppSettings(TestData.context)
        assertEquals(ThemeMode.SYSTEM, first.settings.value.themeMode)
        first.update { it.copy(themeMode = ThemeMode.DARK, autoPause = false, uploadRoutes = false) }

        val second = AppSettings(TestData.context) // 앱을 다시 켠 것처럼 새로 읽기
        assertEquals(ThemeMode.DARK, second.settings.value.themeMode)
        assertFalse(second.settings.value.autoPause)
        assertFalse(second.settings.value.uploadRoutes)
        assertEquals(false, second.settings.value.trackingConfig().autoPause)
    }
}
