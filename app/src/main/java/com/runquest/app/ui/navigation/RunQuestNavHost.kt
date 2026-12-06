package com.runquest.app.ui.navigation

import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Shield
import com.runquest.app.ui.social.SocialScreen
import com.runquest.app.ui.quest.CombatScreen
import com.runquest.app.ui.history.RecordsScreen
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.runquest.app.ui.account.AccountScreen
import com.runquest.app.domain.CharacterClass
import com.runquest.app.ui.character.CharacterCreationScreen
import com.runquest.app.ui.character.CharacterScreen
import com.runquest.app.ui.character.EditLookScreen
import com.runquest.app.ui.character.HeroSelectScreen
import com.runquest.app.ui.history.RunDetailScreen
import com.runquest.app.ui.inventory.InventoryPane
import com.runquest.app.ui.inventory.InventoryScreen
import com.runquest.app.ui.inventory.PetSynthesisScreen
import com.runquest.app.ui.inventory.SynthesisScreen
import com.runquest.app.ui.quest.QuestScreen
import com.runquest.app.ui.settings.PrivacyPolicyScreen
import com.runquest.app.ui.settings.SettingsScreen
import com.runquest.app.ui.run.RunScreen

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    // 윗줄
    RUN("run", "러닝", Icons.AutoMirrored.Filled.DirectionsRun),
    CHARACTER("character", "캐릭터", Icons.Default.Person),
    INVENTORY("inventory", "인벤토리", Icons.Default.Backpack),
    COMBAT("combat", "전투", Icons.Default.Shield),
    // 아랫줄
    QUEST("quest", "퀘스트", Icons.Default.EmojiEvents),
    HISTORY("history", "기록", Icons.Default.BarChart),
    SOCIAL("social", "소셜", Icons.Default.People),
    SETTINGS("settings", "설정", Icons.Default.Settings),
}

private const val RUN_DETAIL = "history/{runId}"
private const val ACCOUNT = "account"
private const val PRIVACY = "privacy"
private const val HEROES = "heroes"
private const val HERO_NEW = "heroes/new?cls={cls}"
private const val HERO_LOOK = "heroes/look"
private const val SYNTHESIS = "inventory/synthesis"
private const val PET_SYNTHESIS = "inventory/pets/synthesis"

@Composable
fun RunQuestNavHost() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = Tab.entries.any { it.route == currentRoute }
    val navigateToTab: (Tab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    // 인벤토리의 [장비 | 펫] 칸. 캐릭터 탭의 동행 펫 카드에서 펫 칸으로 바로 열 수 있게 여기서 기억한다.
    var inventoryPane by rememberSaveable { mutableStateOf(InventoryPane.EQUIPMENT) }

    Scaffold(
        bottomBar = {
            if (showBottomBar) TwoRowTabBar(currentRoute, onSelect = navigateToTab)
        },
    ) { padding ->
        NavHost(navController, startDestination = Tab.RUN.route, modifier = Modifier.padding(padding)) {
            composable(Tab.RUN.route) { RunScreen() }
            composable(Tab.CHARACTER.route) {
                CharacterScreen(
                    onOpenInventory = { inventoryPane = InventoryPane.EQUIPMENT; navigateToTab(Tab.INVENTORY) },
                    onOpenPets = { inventoryPane = InventoryPane.PETS; navigateToTab(Tab.INVENTORY) },
                    onOpenHeroes = { navController.navigate(HEROES) },
                    onEditLook = { navController.navigate(HERO_LOOK) },
                )
            }
            composable(HEROES) {
                HeroSelectScreen(onBack = { navController.popBackStack() }, onCreate = { cls -> navController.navigate("heroes/new?cls=${cls.name}") })
            }
            composable(HERO_NEW, arguments = listOf(navArgument("cls") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
                CharacterCreationScreen(
                    first = false,
                    onDone = { navController.popBackStack(Tab.CHARACTER.route, inclusive = false) },
                    onCancel = { navController.popBackStack() },
                    initialClass = CharacterClass.fromName(entry.arguments?.getString("cls")),
                )
            }
            composable(HERO_LOOK) { EditLookScreen(onDone = { navController.popBackStack() }) }
            composable(Tab.SETTINGS.route) {
                SettingsScreen(onOpenPrivacyPolicy = { navController.navigate(PRIVACY) }, onOpenAccount = { navController.navigate(ACCOUNT) })
            }
            composable(Tab.COMBAT.route) { CombatScreen() }
            composable(Tab.SOCIAL.route) { SocialScreen() }
            composable(PRIVACY) { PrivacyPolicyScreen(onBack = { navController.popBackStack() }) }
            composable(ACCOUNT) {
                AccountScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.popBackStack() },
                    onOpenPrivacyPolicy = { navController.navigate(PRIVACY) },
                )
            }
            composable(Tab.QUEST.route) { QuestScreen() }
            composable(Tab.HISTORY.route) {
                RecordsScreen(onOpenRun = { id -> navController.navigate("history/$id") })
            }
            composable(Tab.INVENTORY.route) {
                InventoryScreen(
                    onOpenSynthesis = { navController.navigate(SYNTHESIS) },
                    onOpenPetSynthesis = { navController.navigate(PET_SYNTHESIS) },
                    pane = inventoryPane,
                    onPaneChange = { inventoryPane = it },
                )
            }
            composable(SYNTHESIS) { SynthesisScreen(onBack = { navController.popBackStack() }) }
            composable(PET_SYNTHESIS) { PetSynthesisScreen(onBack = { navController.popBackStack() }) }
            composable(RUN_DETAIL, arguments = listOf(navArgument("runId") { type = NavType.LongType })) { entry ->
                RunDetailScreen(
                    runId = entry.arguments?.getLong("runId") ?: 0L,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

/** 하단 탭 두 줄(4칸 × 2). 기본 NavigationBar 는 한 줄이 80dp 라 두 줄이면 너무 높아서 직접 만든다. */
@Composable
private fun TwoRowTabBar(currentRoute: String?, onSelect: (Tab) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 4.dp)) {
            Tab.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    row.forEach { tab -> TabItem(tab, selected = currentRoute == tab.route, onClick = { onSelect(tab) }, modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun TabItem(tab: Tab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier
            .height(56.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 2.dp),
        ) { Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp)) }
        Text(
            tab.label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
