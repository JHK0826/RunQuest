package com.runquest.app.virtual

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.runquest.app.CloseAppContainerRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.RunQuestApplication
import com.runquest.app.data.db.RunEntity
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.ConsentPolicy
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.domain.Formatters
import com.runquest.app.domain.Raid
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.WorldBossEntry
import com.runquest.app.ui.history.HistoryScreen
import com.runquest.app.ui.navigation.RunQuestNavHost
import com.runquest.app.ui.quest.RaidScreen
import com.runquest.app.ui.quest.RaidViewModel
import com.runquest.app.ui.quest.WorldBossSource
import com.runquest.app.ui.theme.RunQuestTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/**
 * 실기기에서 하기 어렵거나 시간이 오래 걸리는 시스템 테스트를 가상으로 대신한다 (Robolectric, Android 15 환경).
 * - S-07 권한 최소화, I-09 지난주 월드보스 보상 받기, P-05 기록이 많을 때 기록 화면, R-06 무작위 입력
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h900dp-xxhdpi")
class VirtualSystemTest {

    /** 화면(액티비티·ViewModel)이 모두 닫힌 뒤 앱 컨테이너를 닫는다 (compose 규칙보다 바깥) */
    @get:Rule(order = 0)
    val closeContainer = CloseAppContainerRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<RunQuestApplication>()
    private val c get() = app.container
    private var heroId = 0L

    @Before
    fun seed(): Unit = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        c.appSettings.update { it.copy(consent = ConsentRecord(ConsentPolicy.VERSION, 0L, bodyInfo = false)) }
        heroId = c.characterRepository.createHero("가상러너", CharacterClass.ARCHER, Appearance())!!
    }

    @After
    fun release() {
        releaseLineBreaks()
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            RunQuestTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
    }

    // 화면 람다가 바깥 값을 붙잡으면 Compose 가 테스트 함수 이름(한글)으로 클래스를 만들어, 영문 이름 함수로 감싼다
    private fun showRaid(vm: RaidViewModel) = show { RaidScreen(viewModel = vm) }

    private fun showHistory(onOpen: (Long) -> Unit) = show { HistoryScreen(onOpenRun = onOpen) }

    private fun awaitText(text: String, substring: Boolean = false) {
        runCatching { compose.waitUntil(15_000) { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() } }
            .onFailure { throw AssertionError("기다려도 안 보임: $text", it) }
    }

    private fun describe(node: androidx.compose.ui.semantics.SemanticsNode): String {
        val cfg = node.config
        val text = cfg.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.joinToString(" ")
        val desc = cfg.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { null }?.joinToString(" ")
        return listOfNotNull(text, desc).joinToString(" / ").ifEmpty { "(글자 없음)" }
    }

    private fun hero() = runBlocking { c.database.heroDao().get(heroId)!! }
    private fun itemRarities() = runBlocking { c.database.itemDao().getAll().map { it.rarity } }
    private fun questKeys() = runBlocking { c.database.progressDao().getQuestCompletions().map { it.questId to it.periodKey } }

    @Test
    fun `S-07 권한 최소화 - 위험 권한은 위치·신체 활동·알림만 요청하고 백그라운드 위치는 요청하지 않는다`() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val requested = info.requestedPermissions?.toSet().orEmpty()
        // 사용자에게 묻는 위험 권한(런타임 권한) 목록
        val dangerous = setOf(
            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.BODY_SENSORS, Manifest.permission.READ_CALENDAR, Manifest.permission.SEND_SMS,
            Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.GET_ACCOUNTS,
        )
        assertEquals(
            setOf(
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.POST_NOTIFICATIONS,
            ),
            requested intersect dangerous,
        )
    }

    @Test
    fun `I-09 월드보스 - 다음 주에 지난주 순위 보상(2위 → 영웅 장비 + 골드)을 한 번 받는다`() {
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val week = Raid.weekKey(now, zone)
        val lastWeek = Raid.lastWeekKey(now, zone)
        val vm = RaidViewModel(c.characterRepository, c.runRepository, c.itemRepository, c.raidRewardRepository, fakeWorldBoss(week))
        showRaid(vm)
        awaitText("보상 받기")
        val gold = hero().gold
        compose.onNodeWithText("보상 받기").performClick()
        awaitText("받음")
        assertTrue("골드 지급", hero().gold > gold)
        assertEquals(listOf(Rarity.EPIC.name), itemRarities())
        assertTrue("받은 기록(지난주 키)", (Raid.REWARD_QUEST_ID to lastWeek) in questKeys())
    }

    /** 이번 주 2위, 지난주 2위(→ 2~3위 보상)인 가짜 월드보스 랭킹 */
    private fun fakeWorldBoss(week: String): WorldBossSource {
        val me = WorldBossEntry("me", "가상러너", 1, 900, 2)
        return object : WorldBossSource {
            override suspend fun top(weekKey: String) = listOf(WorldBossEntry("u1", "새벽질주", 9, 3_000, 5), me)
            override suspend fun me(weekKey: String) = if (weekKey == week) me to 2 else WorldBossEntry("me", "가상러너", 1, 18_420, 4) to 2
            override suspend fun totals(weekKey: String) = 12 to 50_000L
        }
    }

    private fun insertRuns(count: Int): Pair<Long, Double> = runBlocking {
        val day = 86_400_000L
        val base = System.currentTimeMillis() - count * day
        var oldestId = 0L
        val oldestMeters = 42_195.0
        repeat(count) { i ->
            val meters = if (i == 0) oldestMeters else 2_000.0 + (i % 17) * 300
            val active = (meters * 0.33).toLong() * 1000
            val start = base + i * day
            val id = c.database.runDao().insert(
                RunEntity(
                    startedAt = start, endedAt = start + active, distanceMeters = meters, activeMillis = active, xpEarned = 100,
                    paceMultiplier = 1.0, rejectedPoints = 0, flaggedDistanceMeters = 0.0, heroId = heroId,
                ),
            )
            if (i == 0) oldestId = id
        }
        oldestId to oldestMeters
    }

    @Test
    fun `P-05 기록 화면 - 기록 120개에서 그래프 전환·끝까지 스크롤·상세 열기가 된다`() {
        val (oldestId, oldestMeters) = insertRuns(120)
        var opened: Long? = null
        val started = System.nanoTime()
        showHistory { opened = it }
        awaitText("최고 기록")
        compose.onNodeWithText("월간").performClick()
        compose.onNodeWithText("주간").performClick()
        val oldest = Formatters.km(oldestMeters)
        // 목록 맨 끝(가장 오래된 기록 줄)까지 스크롤한다 (위쪽 최고 기록 카드에도 같은 "42.20 km" 가 있어 줄의 key 로 찾는다)
        compose.onNode(hasScrollToIndexAction()).performScrollToKey(oldestId)
        compose.onAllNodes(hasClickAction() and hasText("$oldest km")).onLast().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        val elapsedMs = (System.nanoTime() - started) / 1e6
        println("기록 120개: 그리기·그래프 전환·스크롤·열기 ${"%.0f".format(elapsedMs)}ms")
        assertEquals("가장 오래된 기록의 상세를 연다", oldestId, opened)
        assertTrue("너무 느림: ${elapsedMs}ms", elapsedMs < 20_000)
    }

    @Test
    fun `R-06 무작위 입력 - 앱 전체 화면에서 200번 무작위로 눌러도 비정상 종료되지 않는다`() {
        show { RunQuestNavHost() }
        awaitText("인벤토리")
        val tabs = listOf("러닝", "캐릭터", "인벤토리", "전투", "퀘스트", "기록", "소셜", "설정")
        val rnd = Random(2026)
        var clicks = 0
        var backs = 0
        var maxHeapMb = 0L
        val pressed = HashSet<String>()
        repeat(200) { i ->
            if (i % 25 == 0) {
                // 가끔 아래 탭으로 돌아가 다른 화면도 고르게 누른다
                runCatching { compose.onAllNodesWithText(tabs[rnd.nextInt(tabs.size)]).onLast().performSemanticsAction(SemanticsActions.OnClick) }
                compose.waitForIdle()
            }
            val all = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            val nodes = all.filter { it.id != 0 && !skipInMonkey(it) }
            if (nodes.isEmpty()) {
                // 누를 곳이 없는 화면(화면 전환 중 등)이면 뒤로 가기
                compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
                compose.waitForIdle()
                backs++
                return@repeat
            }
            val target = nodes[rnd.nextInt(nodes.size)]
            val label = describe(target)
            try {
                compose.onNode(SemanticsMatcher("id ${target.id}") { it.id == target.id }).performSemanticsAction(SemanticsActions.OnClick)
                clicks++
                pressed += label
            } catch (_: AssertionError) {
                // 누르기 직전에 화면이 바뀌어 그 버튼이 사라진 경우만 건너뛴다 (앱 오류는 그대로 실패)
            }
            compose.waitForIdle()
            releaseLineBreaks()
            maxHeapMb = maxOf(maxHeapMb, (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1_048_576)
        }
        println("무작위 입력 ${clicks}번(서로 다른 버튼 ${pressed.size}개), 뒤로 가기 ${backs}번, 최대 메모리 ${maxHeapMb}MB")
        assertTrue("누른 횟수 $clicks", clicks >= 150)
        assertTrue("여러 화면의 버튼을 눌러야 함: ${pressed.size}", pressed.size >= 30)
    }

    /**
     * Robolectric 의 글자 줄바꿈 계산 결과 저장소(ShadowLineBreaker)는 결과를 지우지 않아, 화면을 오래 누르면 메모리가 찬다.
     * 한 단계가 끝나 줄바꿈 계산이 없을 때 비운다 (테스트 도구 문제이며 앱 코드와 무관). 비운 개수를 돌려준다.
     */
    private fun releaseLineBreaks(): Int {
        val field = Class.forName("org.robolectric.shadows.ShadowLineBreaker").getDeclaredField("nativeObjectRegistry")
        field.isAccessible = true
        val registry = field.get(null)
        val map = registry.javaClass.getDeclaredField("nativeObjToIdMap").apply { isAccessible = true }.get(registry) as Map<*, *>
        val size = map.size
        registry.javaClass.getMethod("clear").invoke(registry)
        return size
    }

    /**
     * 무작위 입력에서 뺄 버튼: 꺼진 버튼, 글자 입력란을 여는 버튼 (이름·닉네임·친구 코드·신체 정보).
     * Robolectric 에서는 글자 입력란이 든 대화상자(AlertDialog)를 열면 측정이 끝나지 않아 화면이 쉬지 않고(AppNotIdleException)
     * 테스트가 멈춘다 (앱 코드 없이 AlertDialog + OutlinedTextField 만으로도 같다. 테스트 도구 문제).
     */
    private fun skipInMonkey(node: androidx.compose.ui.semantics.SemanticsNode): Boolean {
        // 꺼진 버튼(예: GPS 대기 중인 시작 버튼)은 실제 화면에서 눌리지 않으므로 누르지 않는다
        if (node.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)) return true
        val label = describe(node)
        // 캐릭터 만들기는 신체 정보가 없고 수집에 동의했으면 만들기 전에 신체 정보 입력 창을 연다
        // (무작위 입력이 설정에서 신체 정보 수집 동의를 켤 수 있다)
        if (label == "캐릭터 만들기" && opensProfileDialog()) return true
        return listOf("이름 변경", "닉네임", "친구 추가", "친구 코드", "신체 정보", "입력하기", "✏️").any { it in label } ||
            node.config.contains(androidx.compose.ui.semantics.SemanticsActions.SetText)
    }

    /** 캐릭터 만들기 버튼이 신체 정보 입력 창을 여는 상태인지 (신체 정보 없음 + 수집 동의, 캐릭터 만들기 화면과 같은 조건) */
    private fun opensProfileDialog(): Boolean = runBlocking {
        c.appSettings.settings.value.consent.bodyInfo && c.characterRepository.observeProfile().first() == null
    }
}
