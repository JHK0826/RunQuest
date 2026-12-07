package com.runquest.app.virtual

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.runquest.app.CloseAppContainerRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.RunQuestApplication
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.ConsentPolicy
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.ui.character.CharacterCreationScreen
import com.runquest.app.ui.character.HeroSelectScreen
import com.runquest.app.ui.theme.RunQuestTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 캐릭터 목록·만들기 화면 (Robolectric):
 * 직업마다 한 칸(키우는 직업은 상태, 키우지 않은 직업은 "캐릭터를 만들어주세요!"), 초기화 확인 팝업, 같은 직업은 고를 수 없음,
 * 예전 버전에서 같은 직업을 두 명 만든 계정의 안내.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h900dp-xxhdpi")
class VirtualHeroListTest {

    /** 화면(액티비티·ViewModel)이 모두 닫힌 뒤 앱 컨테이너를 닫는다 (compose 규칙보다 바깥) */
    @get:Rule(order = 0)
    val closeContainer = CloseAppContainerRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<RunQuestApplication>()
    private val c get() = app.container
    private var archer = 0L
    private var knight = 0L
    private var created: CharacterClass? = null

    @Before
    fun seed(): Unit = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        c.appSettings.update { it.copy(consent = ConsentRecord(ConsentPolicy.VERSION, 0L, bodyInfo = false)) }
        knight = c.characterRepository.createHero("철벽기사", CharacterClass.KNIGHT, Appearance())!!
        archer = c.characterRepository.createHero("바람궁수", CharacterClass.ARCHER, Appearance())!! // 지금 캐릭터
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            RunQuestTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun showList() = show { HeroSelectScreen(onBack = {}, onCreate = { created = it }) }

    private fun showCreation(initial: CharacterClass?) =
        show { CharacterCreationScreen(first = false, onDone = {}, onCancel = {}, initialClass = initial) }

    private fun count(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun awaitCount(text: String, n: Int) {
        runCatching { compose.waitUntil(15_000) { count(text) == n } }
            .onFailure { throw AssertionError("'$text' 가 ${n}개여야 함 (지금 ${count(text)}개)", it) }
    }

    private fun heroes(): List<HeroEntity> = runBlocking { c.database.heroDao().getAll() }

    @Test
    fun listShowsEveryClassAndAsksToCreateMissingOnes() {
        showList()
        awaitCount("캐릭터를 만들어주세요!", 4) // 6개 직업 중 기사·궁수만 키움
        compose.onNode(hasText("철벽기사")).assertExists()
        compose.onNode(hasText("바람궁수")).assertExists()
        compose.onNode(hasText("사용 중")).assertExists()
        assertEquals(1, count("2/6 직업"))

        // 키우지 않은 직업 칸을 누르면 그 직업으로 만들기
        compose.onNode(hasText("마법사") and hasText("캐릭터를 만들어주세요!")).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(CharacterClass.MAGE, created)
    }

    @Test
    fun resetAsksFirstThenDeletesHero() {
        showList()
        awaitCount("캐릭터를 만들어주세요!", 4)
        // 기사 칸의 초기화 (직업 순서: 기사가 맨 위)
        compose.onAllNodesWithText("초기화").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasText("캐릭터 초기화") and hasAnyAncestor(isDialog())).assertExists()
        compose.onNode(hasText("되돌릴 수 없어요", substring = true) and hasAnyAncestor(isDialog())).assertExists()

        // 취소하면 아무것도 지우지 않는다
        compose.onNode(hasText("취소") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertEquals(2, heroes().size)

        compose.onAllNodesWithText("초기화").onFirst().performClick()
        compose.waitForIdle()
        compose.onNode(hasText("초기화") and hasAnyAncestor(isDialog())).performClick()
        awaitCount("캐릭터를 만들어주세요!", 5)
        assertEquals(listOf(archer), heroes().map { it.id })
        assertNull(runBlocking { c.database.heroDao().get(knight) })
    }

    @Test
    fun creationBlocksClassesAlreadyOwned() {
        showCreation(CharacterClass.MAGE)
        compose.onNode(hasContentDescription("기사 (이미 있음)")).assertExists()
        compose.onNode(hasContentDescription("궁수 (이미 있음)")).assertExists()
        assertEquals(2, count("이미 있음"))
        // 목록에서 고른 직업(마법사)이 골라져 있고, 만들면 마법사가 생긴다
        compose.onNode(hasText("캐릭터 만들기") and hasClickAction()).performScrollTo().performClick()
        compose.waitUntil(15_000) { heroes().size == 3 }
        assertEquals(listOf("KNIGHT", "ARCHER", "MAGE"), heroes().map { it.characterClass })
    }

    @Test
    fun oldAccountWithDuplicateClassIsAskedToCleanUp() {
        // 예전 버전에서 같은 직업(궁수)을 두 명 만든 계정
        runBlocking { c.database.heroDao().insert(HeroEntity(name = "둘째궁수", characterClass = CharacterClass.ARCHER.name)) }
        showList()
        awaitCount("⚠️ 같은 직업 캐릭터가 여러 명 있어요", 1)
        assertEquals(2, count("같은 직업 캐릭터가 또 있어요"))
        compose.onNode(hasText("둘째궁수")).assertExists()
    }
}
