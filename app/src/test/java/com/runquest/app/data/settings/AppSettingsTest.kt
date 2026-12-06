package com.runquest.app.data.settings

import org.junit.Assert.assertTrue
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.domain.ConsentPolicy
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.TestData
import com.runquest.app.domain.RunGoal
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
        assertTrue(first.settings.value.findStops) // 주변 거점 찾기는 기본으로 켜져 있다
        first.update {
            it.copy(themeMode = ThemeMode.DARK, autoPause = false, uploadRoutes = false, lastGoal = RunGoal.Distance(5_000.0), findStops = false)
        }

        val second = AppSettings(TestData.context) // 앱을 다시 켠 것처럼 새로 읽기
        assertEquals(ThemeMode.DARK, second.settings.value.themeMode)
        assertFalse(second.settings.value.autoPause)
        assertFalse(second.settings.value.uploadRoutes)
        assertEquals(false, second.settings.value.trackingConfig().autoPause)
        assertEquals(RunGoal.Distance(5_000.0), second.settings.value.lastGoal)
        assertFalse(second.settings.value.findStops)
    }

    @Test
    fun consentPersistsAndGatesStartup() {
        val first = AppSettings(TestData.context)
        assertTrue(ConsentPolicy.needsConsent(first.settings.value.consent)) // 처음에는 동의 화면
        val record = ConsentPolicy.agree(ConsentPolicy.required.toSet(), now = 5_000L)!!
        first.update { it.copy(consent = record) }

        val second = AppSettings(TestData.context)
        assertEquals(ConsentRecord(ConsentPolicy.VERSION, 5_000L, bodyInfo = false), second.settings.value.consent)
        assertFalse(ConsentPolicy.needsConsent(second.settings.value.consent))
    }
}
