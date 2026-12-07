package com.runquest.app.virtual

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.runquest.app.CloseAppContainerRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.RunQuestApplication
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.places.NearbyStops
import com.runquest.app.data.places.PlacesSource
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.ConsentPolicy
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.domain.Loadout
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.StopConfig
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.StopReward
import com.runquest.app.domain.StopRewardRoller
import com.runquest.app.domain.TrackingSession
import com.runquest.app.domain.VoiceScript
import com.runquest.app.ui.inventory.PetSynthesisScreen
import com.runquest.app.ui.navigation.RunQuestNavHost
import com.runquest.app.ui.theme.RunQuestTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.TimeZone

/**
 * 거점 → 알 → 부화 → 동행 → 전투력을 실기기 없이 처음부터 끝까지 확인하는 가상 시나리오 (Robolectric, 실제 DB·저장소·화면).
 * 가상 GPS 로 북쪽 직선 코스를 달리며 600 m 지점의 거점을 지나간다.
 * 거점 목록은 가짜 출처에서 받는다 (앱에 든 한국 거점 데이터 대신 고정 목록).
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h900dp-xxhdpi")
class VirtualStopPetTest {

    /** 화면(액티비티·ViewModel)이 모두 닫힌 뒤 앱 컨테이너를 닫는다 (compose 규칙보다 바깥) */
    @get:Rule(order = 0)
    val closeContainer = CloseAppContainerRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<RunQuestApplication>()
    private val c get() = app.container
    private var heroId = 0L
    private val originalZone: TimeZone = TimeZone.getDefault()

    private val stop = VirtualGps.toLatLng(0.0, 600.0).let { StopPoint("node/777", "가상 분수", StopKind.FOUNTAIN, it.latitude, it.longitude) }

    @Before
    fun seed(): Unit = runBlocking {
        // 지금이 현지 오후 2시인 시간대: 오늘 낮의 두 러닝이 같은 날이 된다 (거점은 하루 한 번)
        TimeZone.setDefault(TimeZone.getTimeZone(zoneWhereNowIs(14)))
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        c.placesSource = PlacesSource { _, _ -> listOf(stop) }
        c.appSettings.update { it.copy(consent = ConsentRecord(ConsentPolicy.VERSION, 0L, bodyInfo = false)) }
        heroId = c.characterRepository.createHero("가상러너", CharacterClass.ARCHER, Appearance())!!
    }

    @After
    fun restoreZone() = TimeZone.setDefault(originalZone)

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            RunQuestTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun awaitTrue(what: String, condition: () -> Boolean) {
        runCatching { compose.waitUntil(15_000) { condition() } }.onFailure { throw AssertionError("기다려도 안 됨: $what", it) }
    }

    private fun awaitText(text: String, substring: Boolean = false) =
        awaitTrue("화면에 「$text」") { compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty() }

    /**
     * 화면 낭독기가 누르는 것과 같은 클릭 동작. 바텀 시트(별도 창)는 Robolectric 에서 터치 좌표가 전달되지 않아 이 방법으로 누른다.
     */
    private fun SemanticsNodeInteraction.tap(): SemanticsNodeInteraction =
        performSemanticsAction(SemanticsActions.OnClick).also { compose.waitForIdle() }

    /** [text] 가 적힌 마지막 버튼 (바텀 시트가 열려 있으면 시트 안의 것) */
    private fun button(text: String): SemanticsNodeInteraction = compose.onAllNodes(hasText(text) and hasClickAction()).onLast()

    /** 아래 탭 (탭 이름과 같은 글자가 화면에 더 있어도 탭 줄이 마지막이다) */
    private fun tab(label: String) = compose.onAllNodesWithText(label).onLast().tap()

    private fun hero() = runBlocking { c.database.heroDao().get(heroId)!! }
    private fun pets() = runBlocking { c.database.petDao().getByHero(heroId).map { it.toPet() } }

    /** 캐릭터·인벤토리·던전·월드보스·랭킹이 함께 쓰는 전투력 계산 (장착 장비 + 동행 펫) */
    private fun power(withCompanion: Boolean): Int = runBlocking {
        val hero = c.database.heroDao().get(heroId)!!
        val items = c.database.itemDao().getAll().filter { it.heroId == heroId }.map { it.toItem() }
        val companion = if (withCompanion) c.database.petDao().getCompanion(heroId)?.toPet() else null
        Loadout.combatPower(hero.cls, hero.level, items, companion)
    }

    /**
     * 거점 저장소의 지금 상태(주변 거점·오늘 받은 곳)를 넣고 [seconds] 초 동안 3 m/s 로 북쪽으로 달린다.
     * 앱에서는 AppContainer 가 같은 상태를 TrackingManager.updateStops 로 넣는다. 러닝은 [endAt] 에 끝난다.
     */
    private fun stopRun(seconds: Int, reward: StopReward, endAt: Long): VirtualRun {
        val nearby = c.stopRepository.state.value
        val session = TrackingSession(stopRewardRoller = StopRewardRoller { reward })
        session.setStops(nearby.stops, nearby.visitedToday)
        return VirtualRun(session, wallStart = endAt - seconds * 1000L).also { it.move(seconds = seconds, speed = 3.0) }
    }

    @Test
    fun stopGivesGoldAndEggOncePerDayAndEggHatchesOnNextRun(): Unit = runBlocking {
        // 1) 위치가 들어오면 주변 거점을 불러온다 (설정 "주변 거점 찾기" 기본값 켜짐)
        c.stopRepository.update(VirtualGps.toLatLng(0.0, 0.0))
        val nearby = withTimeout(10_000) { c.stopRepository.state.first { it.status == NearbyStops.Status.READY } }
        assertEquals(listOf(stop), nearby.stops)
        assertTrue(nearby.visitedToday.isEmpty())

        // 2) 첫 러닝 2.1 km: 거점 반경(40 m)에 들어서면 보상(골드 30 + 일반 알)을 한 번 받는다
        val now = System.currentTimeMillis()
        val first = stopRun(seconds = 700, reward = StopReward(30, Rarity.COMMON), endAt = now - 2 * HOUR)
        val visit = first.session.snapshot().stopVisits.single()
        assertEquals("가상 분수", visit.name)
        assertEquals(StopKind.FOUNTAIN, visit.kind)
        assertEquals(600.0 - StopConfig.POINT_RADIUS_METERS, visit.atDistanceMeters, 30.0)
        // 지도 위 배너·음성 안내는 방문이 늘어난 순간 한 번 (RunScreen 의 StopBanner, RunTrackingService 와 같은 조건)
        assertEquals(1, first.observed.zipWithNext().count { (a, b) -> b.stopVisits.size > a.stopVisits.size })
        assertEquals("거점, 가상 분수. 골드 30. 일반 알을 얻었어요!", VoiceScript.stopVisit(visit))
        // 500 m 마다 열리는 상자 배너에는 거점 보상이 섞이지 않는다
        assertTrue(first.session.snapshot().nonStopDrops.isEmpty())

        val firstRun = first.finish()
        val firstOutcome = c.runRepository.saveRun(firstRun)
        assertEquals(listOf(stop.id), firstOutcome.stopVisits.map { it.stopId })
        assertEquals(listOf(Rarity.COMMON), firstOutcome.eggsFound)
        assertEquals(30, firstOutcome.goldEarned)
        assertEquals(30L, hero().gold)
        // 알에는 얻은 지점 이후의 거리만 쌓인다
        val egg = c.database.petDao().getEggsByHero(heroId).single().toEgg()
        assertEquals(firstRun.distanceMeters - visit.atDistanceMeters, egg.progressMeters, 0.01)
        // 오늘 받은 거점으로 기록된다 (지도에서 흐리게, 칩에 "오늘 1곳")
        val afterFirst = withTimeout(10_000) { c.stopRepository.state.first { it.visitedToday.isNotEmpty() } }
        assertEquals(setOf(stop.id), afterFirst.visitedToday)
        assertEquals(1, afterFirst.visitedCount)

        // 3) 같은 날 두 번째 러닝 900 m: 같은 거점은 다시 받지 못하고, 쌓인 거리(약 1.5 + 0.9 km)로 일반 알(2 km)이 부화한다
        val second = stopRun(seconds = 300, reward = StopReward(99, Rarity.LEGENDARY), endAt = now - HOUR)
        assertTrue(second.session.snapshot().stopVisits.isEmpty())
        val secondOutcome = c.runRepository.saveRun(second.finish())
        assertTrue(secondOutcome.stopVisits.isEmpty())
        assertTrue(secondOutcome.eggsFound.isEmpty())
        val pet = secondOutcome.hatched.single()
        assertEquals(Rarity.COMMON, pet.rarity)
        assertEquals(secondOutcome.levelAfter, pet.level) // 부화할 때(러닝 후)의 캐릭터 레벨
        assertTrue(c.database.petDao().getEggsByHero(heroId).isEmpty())
        assertEquals(listOf(pet.id), pets().map { it.id })
        assertEquals(30L, hero().gold) // 두 번째 러닝에는 거점 골드가 없다
    }

    @Test
    fun companionChosenFromCharacterTabRaisesInventoryAndDungeonPower() {
        // 부화한 희귀 바람여우 1마리 (아직 동행 전), 강화할 골드 1,000
        val petId = runBlocking {
            c.database.heroDao().update(hero().copy(gold = 1_000))
            c.database.petDao().insert(PetEntity(heroId = heroId, species = PetSpecies.WIND_FOX.name, rarity = Rarity.RARE.name, level = 1, acquiredAt = 1L))
        }
        val before = power(withCompanion = false)
        show { RunQuestNavHost() }

        // 캐릭터 탭의 동행 펫 카드 → 인벤토리의 펫 칸으로 바로 간다
        tab("캐릭터")
        awaitText("동행 중인 펫이 없어요", substring = true)
        compose.onNodeWithText("동행 펫").performScrollTo().tap()
        awaitText("펫 합성")
        awaitText("바람여우")

        // 펫을 눌러 상세 시트 → 강화 +1 (+3 까지는 100%) → 동행
        compose.onNodeWithText("바람여우").tap()
        val cost = pets().single().enhanceCost
        button("강화 +1").tap()
        awaitTrue("강화 +1") { pets().single().enhanceLevel == 1 }
        assertEquals(1_000L - cost, hero().gold)
        button("동행시키기").tap()
        awaitTrue("동행") { runBlocking { c.database.petDao().getCompanion(heroId)?.id } == petId }
        awaitText("동행 해제")

        // 동행 펫 능력치가 더해져 전투력이 오른다: 인벤토리 펫 칸 · 던전이 같은 값
        val after = power(withCompanion = true)
        assertTrue("동행 전 $before → 후 $after", after > before)
        awaitText("⚔️ 전투력 ${"%,d".format(after)}")
        assertEquals(after, runBlocking { c.dungeonRepository.enter()!!.combatPower })

        // 캐릭터 탭에도 동행 펫이 보인다
        tab("캐릭터")
        awaitText("희귀 바람여우 +1")
    }

    @Test
    fun petSynthesisTurnsThreeCommonsIntoChosenUncommon() {
        runBlocking {
            c.database.petDao().insertAll(
                listOf(PetSpecies.ROCK_BEAR, PetSpecies.MOSS_TURTLE, PetSpecies.CLOUD_RABBIT).mapIndexed { i, sp ->
                    PetEntity(heroId = heroId, species = sp.name, rarity = Rarity.COMMON.name, level = 3 + i, acquiredAt = i.toLong())
                },
            )
        }
        show { PetSynthesisScreen(onBack = {}) }
        awaitText("자동 넣기")
        compose.onNodeWithText("자동 넣기").tap()
        awaitText("합성하기 (3/3)")
        compose.onNodeWithText("구름토끼 · 균형").tap()
        compose.onNodeWithText("합성하기 (3/3)").tap()
        awaitText("✨ 합성 성공!")

        val result = pets().single()
        assertEquals(Rarity.UNCOMMON, result.rarity)
        assertEquals(PetSpecies.CLOUD_RABBIT, result.species)
        assertEquals(5, result.level) // 재료 중 가장 높은 레벨
        assertEquals(0, result.enhanceLevel)
    }

    private companion object {
        const val HOUR = 3_600_000L

        /** 지금이 현지 [hour]시인 고정 시차 시간대 (UTC−12 ~ +14 안에서) */
        fun zoneWhereNowIs(hour: Int): ZoneOffset {
            var offset = hour - ZonedDateTime.now(ZoneOffset.UTC).hour
            if (offset > 14) offset -= 24
            if (offset < -12) offset += 24
            return ZoneOffset.ofHours(offset)
        }
    }
}
