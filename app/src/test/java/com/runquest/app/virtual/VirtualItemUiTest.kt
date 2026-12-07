package com.runquest.app.virtual

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.runquest.app.CloseAppContainerRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.RunQuestApplication
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.domain.Appearance
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.ConsentPolicy
import com.runquest.app.domain.ConsentRecord
import com.runquest.app.domain.EquipmentSlot
import com.runquest.app.domain.InventoryCalculator
import com.runquest.app.domain.Item
import com.runquest.app.domain.ItemCatalog
import com.runquest.app.domain.ItemOptions
import com.runquest.app.domain.Rarity
import com.runquest.app.ui.inventory.InventoryScreen
import com.runquest.app.ui.inventory.SynthesisScreen
import com.runquest.app.ui.theme.RunQuestTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 실기기에서 아이템이 아직 드롭되지 않아 하지 못한 인벤토리 테스트(F-19·F-27~F-29)를 가상으로 대신한다.
 * 아이템·골드·부여석을 넣어 둔 뒤, 실제 화면(InventoryScreen·SynthesisScreen)의 버튼을 눌러 결과를 DB 에서 확인한다.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h1600dp-xxhdpi")
class VirtualItemUiTest {

    /** 화면(액티비티·ViewModel)이 모두 닫힌 뒤 앱 컨테이너를 닫는다 (compose 규칙보다 바깥) */
    @get:Rule(order = 0)
    val closeContainer = CloseAppContainerRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val c get() = ApplicationProvider.getApplicationContext<RunQuestApplication>().container
    private val items get() = c.database.itemDao()
    private var heroId = 0L

    @Before
    fun seed(): Unit = runBlocking {
        c.appSettings.update { it.copy(consent = ConsentRecord(ConsentPolicy.VERSION, 0L, bodyInfo = false)) }
        heroId = c.characterRepository.createHero("가상러너", CharacterClass.KNIGHT, Appearance())!!
        setWallet(gold = 50_000, stones = 3)
    }

    private suspend fun setWallet(gold: Long, stones: Int) {
        c.database.heroDao().update(c.database.heroDao().get(heroId)!!.copy(gold = gold, stones = stones))
    }

    private fun hero() = runBlocking { c.database.heroDao().get(heroId)!! }

    private fun item(id: Long): Item? = runBlocking { items.getAll().firstOrNull { it.id == id }?.toItem() }

    private fun allItems(): List<Item> = runBlocking { items.getAll().map { it.toItem() } }

    /** 아이템을 넣고 id 를 돌려준다 */
    private fun add(
        template: String,
        rarity: Rarity,
        level: Int,
        acquiredAt: Long,
        affix: String? = null,
        equipped: Boolean = false,
        locked: Boolean = false,
    ): Long = runBlocking {
        val b = ItemCatalog.get(template)!!.baseStats
        val e = ItemEntity(
            templateId = template, rarity = rarity.name, level = level, strength = b.strength, endurance = b.endurance,
            agility = b.agility, willpower = b.willpower, intelligence = b.intelligence, acquiredAt = acquiredAt,
            heroId = heroId, affix = affix, equipped = equipped, locked = locked,
        )
        items.insertAll(listOf(e))
        items.getAll().first { it.uuid == e.uuid }.id
    }

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            RunQuestTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun awaitTrue(what: String, condition: () -> Boolean) {
        runCatching { compose.waitUntil(10_000) { condition() } }.onFailure { throw AssertionError("기다려도 안 됨: $what", it) }
    }

    /** 인벤토리 목록에서 아이템을 눌러 상세(바텀 시트)를 연다 */
    private fun openSheet(id: Long) {
        val name = item(id)!!.name
        awaitTrue("목록에 $name") { compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(name).onFirst().performClick()
        compose.waitForIdle()
    }

    /** 바텀 시트 안의 버튼 (스크롤해서 누를 수 있게) */
    private fun button(text: String): SemanticsNodeInteraction =
        compose.onAllNodes(hasText(text) and hasClickAction()).onLast().performScrollTo()

    /**
     * 바텀 시트 버튼이 화면에서 [enabled] 상태가 될 때까지 기다린다. DB 가 바뀐 뒤 화면이 다시 그려지기까지
     * 시간차가 있어서, DB 만 확인하고 바로 화면을 검사하면 바뀌기 전 화면을 볼 때가 있다.
     */
    private fun awaitButton(text: String, enabled: Boolean = true) {
        awaitTrue("화면의 「$text」 버튼이 ${if (enabled) "눌리는" else "안 눌리는"} 상태") {
            compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().lastOrNull()
                ?.let { (SemanticsProperties.Disabled in it.config) != enabled } ?: false
        }
    }

    /**
     * 바텀 시트(별도 창) 안의 버튼을 누른다. Robolectric 에서는 바텀 시트 창으로 터치 좌표가 전달되지 않아,
     * 화면 낭독기가 버튼을 누를 때와 같은 클릭 동작(OnClick)을 실행한다.
     */
    private fun SemanticsNodeInteraction.tap(): SemanticsNodeInteraction = performSemanticsAction(SemanticsActions.OnClick).also { compose.waitForIdle() }

    @Test
    fun `F-19 인벤토리 - 장착·해제, 장착 중 판매 불가, 강화(골드 차감), 판매(골드 획득)`() {
        val sword = add("broadsword", Rarity.UNCOMMON, 3, acquiredAt = 1)
        show { InventoryScreen() }
        openSheet(sword)

        button("장착하기").tap()
        awaitTrue("장착") { item(sword)!!.equipped }
        awaitButton("판매", enabled = false)
        compose.onNodeWithText("장착 중인 아이템은 판매할 수 없습니다.").assertExists()
        button("장착 해제").tap()
        awaitTrue("장착 해제") { !item(sword)!!.equipped }
        awaitButton("판매")

        val before = item(sword)!!
        val gold = hero().gold
        button("강화 +1").tap()
        awaitTrue("강화 비용 ${before.enhanceCost}G 차감") { hero().gold == gold - before.enhanceCost }
        assertTrue("강화는 성공하면 +1, 실패해도 그대로", item(sword)!!.enhanceLevel in 0..1)

        val price = item(sword)!!.sellPrice
        val goldBeforeSell = hero().gold
        button("판매").assertIsEnabled().tap()
        compose.onNodeWithText("아이템 판매").assertExists()
        compose.onAllNodes(hasText("판매") and hasClickAction()).onLast().performClick() // 확인 창의 판매
        awaitTrue("판매") { item(sword) == null }
        assertEquals(goldBeforeSell + price, hero().gold)
    }

    @Test
    fun `F-27 인벤토리 관리 - 잠그면 판매 불가, 방어구·장신구 수식어 표시`() {
        val armor = add("leather_armor", Rarity.RARE, 12, acquiredAt = 1, affix = "STRENGTH")
        show { InventoryScreen() }
        openSheet(armor)
        compose.onAllNodesWithText("힘의", substring = true).onFirst().assertExists() // 이름에 수식어
        compose.onNodeWithText("✨ 추가 효과 「힘의」", substring = true).assertExists()

        compose.onNode(hasContentDescription("잠그기")).tap()
        awaitTrue("잠금") { item(armor)!!.locked }
        awaitButton("판매", enabled = false)
        compose.onNodeWithText("잠긴 아이템은 판매할 수 없습니다.", substring = true).assertExists()
        compose.onNode(hasContentDescription("잠금 풀기")).tap()
        awaitTrue("잠금 풀기") { !item(armor)!!.locked }
        awaitButton("판매")
    }

    @Test
    fun `F-27 인벤토리 관리 - 일괄 판매는 고른 등급만 팔고 장착·잠금 아이템은 남긴다`() {
        val sold = listOf(
            add("boots", Rarity.COMMON, 2, acquiredAt = 1),
            add("winter_gloves", Rarity.COMMON, 4, acquiredAt = 2),
            add("earrings", Rarity.UNCOMMON, 5, acquiredAt = 3),
        )
        val kept = listOf(
            add("battle_axe", Rarity.COMMON, 3, acquiredAt = 4, equipped = true), // 장착 중
            add("primitive_necklace", Rarity.UNCOMMON, 6, acquiredAt = 5, locked = true), // 잠금
            add("breastplate", Rarity.RARE, 7, acquiredAt = 6), // 고르지 않은 등급
        )
        val all = allItems()
        val targets = InventoryCalculator.bulkSellTargets(all, setOf(Rarity.COMMON, Rarity.UNCOMMON))
        assertEquals(sold.toSet(), targets.map { it.id }.toSet())
        val gold = hero().gold

        show { InventoryScreen() }
        awaitTrue("일괄 판매 버튼") { compose.onAllNodesWithText("일괄 판매").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("일괄 판매").performClick()
        compose.onNodeWithText("고급").performClick() // 일반(기본 선택) + 고급
        compose.onNodeWithText("${targets.size}개 판매").performClick()
        awaitTrue("일괄 판매") { sold.all { item(it) == null } }
        assertTrue("장착·잠금·다른 등급은 남음", kept.all { item(it) != null })
        assertEquals(gold + targets.sumOf { it.sellPrice }, hero().gold)
    }

    @Test
    fun `F-27 인벤토리 관리 - 정렬을 바꾸면 순서가 바뀐다 (최신순 ↔ 등급순)`() {
        val oldEpic = add("breastplate", Rarity.EPIC, 8, acquiredAt = 1_000)
        val newCommon = add("boots", Rarity.COMMON, 8, acquiredAt = 9_000)
        show { InventoryScreen() }
        awaitTrue("목록") { compose.onAllNodesWithText(item(newCommon)!!.name).fetchSemanticsNodes().isNotEmpty() }

        fun firstOf(a: Long, b: Long): Long {
            fun pos(id: Long) = compose.onAllNodesWithText(item(id)!!.name).onFirst().fetchSemanticsNode().boundsInRoot
            val pa = pos(a)
            val pb = pos(b)
            val aFirst = if (kotlin.math.abs(pa.top - pb.top) > 4f) pa.top < pb.top else pa.left < pb.left
            return if (aFirst) a else b
        }
        compose.onNodeWithText("최신순").performClick()
        compose.waitForIdle()
        assertEquals("최신순이면 나중에 얻은 일반 장화가 먼저", newCommon, firstOf(oldEpic, newCommon))
        compose.onNodeWithText("등급순").performClick()
        compose.waitForIdle()
        assertEquals("등급순이면 영웅 흉갑이 먼저", oldEpic, firstOf(oldEpic, newCommon))
    }

    @Test
    fun `F-28 장비 합성 - 자동 넣기로 같은 등급·착용 레벨 9개를 넣고 고른 종류의 다음 등급 1개를 만든다`() {
        val templates = listOf("boots", "gloves", "earrings", "broadsword", "primitive_necklace", "leather_armor", "winter_gloves", "bow_arrow", "scale_mail")
        val materials = templates.mapIndexed { i, t -> add(t, Rarity.COMMON, 1 + i, acquiredAt = i.toLong()) }
        show { SynthesisScreen(onBack = {}) }
        awaitTrue("자동 넣기") { compose.onAllNodesWithText("자동 넣기").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("자동 넣기").performClick()
        compose.onNodeWithText(EquipmentSlot.ARMOR.label).performClick()
        compose.onNodeWithText("경갑").performClick()
        compose.onNodeWithText("합성하기 (9/9)").performClick()
        awaitTrue("합성 성공 창") { compose.onAllNodesWithText("✨ 합성 성공!").fetchSemanticsNodes().isNotEmpty() }

        val after = allItems()
        assertTrue("재료 9개는 사라짐", materials.none { id -> after.any { it.id == id } })
        val crafted = after.single()
        assertEquals(Rarity.UNCOMMON, crafted.rarity)
        assertEquals("leather_armor", crafted.templateId)
    }

    @Test
    fun `F-29 추가 옵션 - 부여석과 골드로 옵션을 붙이고, 옵션 변경은 능력치만, 수치 변경은 수치만 바꾼다`() {
        val armor = add("breastplate", Rarity.RARE, 15, acquiredAt = 1)
        val cost = ItemOptions.goldCost(item(armor)!!)
        show { InventoryScreen() }
        openSheet(armor)

        val gold = hero().gold
        button("옵션 부여").tap()
        awaitTrue("옵션 부여") { item(armor)!!.option != null }
        val added = item(armor)!!.option!!
        assertEquals(2, hero().stones)
        assertEquals(gold - cost, hero().gold)
        assertTrue(added.value in ItemOptions.range(Rarity.RARE, 15))

        awaitButton("옵션 변경") // 옵션이 붙은 화면이 그려진 뒤에야 버튼이 생긴다
        button("옵션 변경").tap()
        awaitTrue("옵션 변경") { hero().stones == 1 }
        val changed = item(armor)!!.option!!
        assertTrue("능력치가 바뀜", changed.stat != added.stat)
        assertEquals("수치는 그대로", added.value, changed.value)

        button("수치 변경").tap()
        awaitTrue("수치 변경") { hero().stones == 0 }
        val rerolled = item(armor)!!.option!!
        assertEquals("능력치는 그대로", changed.stat, rerolled.stat)
        assertTrue(rerolled.value in ItemOptions.range(Rarity.RARE, 15))
        assertEquals(gold - cost * 3, hero().gold)
        // 부여석이 없으면 누를 수 없다
        awaitButton("옵션 변경", enabled = false)
        assertNotNull(item(armor)!!.option)
    }
}
