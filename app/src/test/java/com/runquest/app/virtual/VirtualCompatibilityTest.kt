package com.runquest.app.virtual

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.runquest.app.CloseAppContainerRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.RunQuestApplication
import com.runquest.app.data.location.toSample
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.ConsentPolicy
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.service.RunTrackingService
import com.runquest.app.ui.navigation.RunQuestNavHost
import com.runquest.app.ui.run.runtimePermissions
import com.runquest.app.ui.theme.RunQuestTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 호환성 테스트(C-02 두 번째 기기, C-03 최소 버전, C-05 알림 권한)를 여러 Android 버전으로 가상 실행한다.
 * Android 8.0(API 26, 최소 지원), 11(30), 14(34, 위치 포그라운드 서비스 유형 필수), 15(35, 대상 버전) 마다 같은 테스트를 돈다.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [26, 30, 34, 35], qualifiers = "w411dp-h900dp-xxhdpi")
class VirtualCompatibilityTest {

    /** 화면(액티비티·ViewModel)이 모두 닫힌 뒤 앱 컨테이너를 닫는다 (compose 규칙보다 바깥) */
    @get:Rule(order = 0)
    val closeContainer = CloseAppContainerRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<RunQuestApplication>()

    @Before
    fun seed(): Unit = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        app.container.appSettings.update { it.copy(consent = ConsentRecord(ConsentPolicy.VERSION, 0L, bodyInfo = false)) }
        app.container.characterRepository.createHero("가상러너", CharacterClass.MAGE, Appearance())
        Unit
    }

    @Test
    fun `C-02·C-03 여러 Android 버전 - 하단 8개 탭 화면이 모두 열린다`() {
        compose.setContent {
            RunQuestTheme(darkTheme = false) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { RunQuestNavHost() } }
        }
        compose.waitUntil(15_000) { compose.onAllNodesWithText("인벤토리").fetchSemanticsNodes().isNotEmpty() }
        val tabs = listOf("캐릭터", "인벤토리", "전투", "퀘스트", "기록", "소셜", "설정", "러닝")
        tabs.forEach { tab ->
            compose.onAllNodesWithText(tab).onLast().performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        }
        assertTrue(compose.onAllNodesWithText("러닝").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `C-03·C-04 여러 Android 버전 - 러닝 서비스가 위치 포그라운드 서비스로 시작하고 상태 알림을 띄운다`() {
        val intent = Intent(app, RunTrackingService::class.java).setAction(RunTrackingService.ACTION_START)
        val controller = Robolectric.buildService(RunTrackingService::class.java, intent).create().startCommand(0, 1)
        try {
            val notification = shadowOf(controller.get()).lastForegroundNotification
            assertNotNull("포그라운드 알림", notification)
            val channel = app.getSystemService(NotificationManager::class.java).getNotificationChannel("run_tracking")
            assertNotNull("알림 채널(Android 8.0+)", channel)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val info = app.packageManager.getServiceInfo(ComponentName(app, RunTrackingService::class.java), 0)
                assertTrue("위치 포그라운드 서비스 유형", info.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION != 0)
            }
        } finally {
            controller.destroy()
        }
    }

    @Test
    fun `C-05·S-01 여러 Android 버전 - 알림 권한은 13 이상에서만 묻고, 모의 위치 표시를 버전마다 읽는다`() {
        val sdk = Build.VERSION.SDK_INT
        val asked = runtimePermissions()
        assertEquals(sdk >= Build.VERSION_CODES.TIRAMISU, Manifest.permission.POST_NOTIFICATIONS in asked)
        assertEquals(sdk >= Build.VERSION_CODES.Q, Manifest.permission.ACTIVITY_RECOGNITION in asked)
        assertTrue(Manifest.permission.ACCESS_FINE_LOCATION in asked)

        val mock = Location("gps").apply {
            latitude = 37.5
            longitude = 127.0
            accuracy = 5f
            // Android 12(S)+ 는 setMock, 그 전에는 setIsFromMockProvider (앱은 버전에 맞는 쪽을 읽는다)
            val setter = if (sdk >= Build.VERSION_CODES.S) "setMock" else "setIsFromMockProvider"
            javaClass.getMethod(setter, Boolean::class.javaPrimitiveType).invoke(this, true)
        }
        assertTrue("모의 위치로 읽힘", mock.toSample().isMock)
        assertFalse("일반 위치", Location("gps").apply { latitude = 37.5; longitude = 127.0; accuracy = 5f }.toSample().isMock)
    }
}
