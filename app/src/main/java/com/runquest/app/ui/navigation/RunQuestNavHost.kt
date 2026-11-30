package com.runquest.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.runquest.app.ui.character.CharacterCreationScreen
import com.runquest.app.ui.character.CharacterScreen
import com.runquest.app.ui.character.EditLookScreen
import com.runquest.app.ui.character.HeroSelectScreen
import com.runquest.app.ui.history.HistoryScreen
import com.runquest.app.ui.history.RunDetailScreen
import com.runquest.app.ui.inventory.InventoryScreen
import com.runquest.app.ui.inventory.SynthesisScreen
import com.runquest.app.ui.quest.QuestScreen
import com.runquest.app.ui.settings.PrivacyPolicyScreen
import com.runquest.app.ui.settings.SettingsScreen
import com.runquest.app.ui.run.RunScreen

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    RUN("run", "러닝", Icons.AutoMirrored.Filled.DirectionsRun),
    CHARACTER("character", "캐릭터", Icons.Default.Person),
    QUEST("quest", "퀘스트", Icons.Default.EmojiEvents),
    HISTORY("history", "기록", Icons.AutoMirrored.Filled.List),
    INVENTORY("inventory", "인벤토리", Icons.Default.Backpack),
}

private const val RUN_DETAIL = "history/{runId}"
private const val ACCOUNT = "account"
private const val SETTINGS = "settings"
private const val PRIVACY = "privacy"
private const val HEROES = "heroes"
private const val HERO_NEW = "heroes/new"
private const val HERO_LOOK = "heroes/look"
private const val SYNTHESIS = "inventory/synthesis"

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

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navigateToTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = Tab.RUN.route, modifier = Modifier.padding(padding)) {
            composable(Tab.RUN.route) { RunScreen() }
            composable(Tab.CHARACTER.route) {
                CharacterScreen(
                    onOpenInventory = { navigateToTab(Tab.INVENTORY) },
                    onOpenAccount = { navController.navigate(ACCOUNT) },
                    onOpenSettings = { navController.navigate(SETTINGS) },
                    onOpenHeroes = { navController.navigate(HEROES) },
                    onEditLook = { navController.navigate(HERO_LOOK) },
                )
            }
            composable(HEROES) {
                HeroSelectScreen(onBack = { navController.popBackStack() }, onCreate = { navController.navigate(HERO_NEW) })
            }
            composable(HERO_NEW) {
                CharacterCreationScreen(
                    first = false,
                    onDone = { navController.popBackStack(Tab.CHARACTER.route, inclusive = false) },
                    onCancel = { navController.popBackStack() },
                )
            }
            composable(HERO_LOOK) { EditLookScreen(onDone = { navController.popBackStack() }) }
            composable(SETTINGS) {
                SettingsScreen(onBack = { navController.popBackStack() }, onOpenPrivacyPolicy = { navController.navigate(PRIVACY) })
            }
            composable(PRIVACY) { PrivacyPolicyScreen(onBack = { navController.popBackStack() }) }
            composable(ACCOUNT) {
                AccountScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(SETTINGS) },
                    onOpenPrivacyPolicy = { navController.navigate(PRIVACY) },
                )
            }
            composable(Tab.QUEST.route) { QuestScreen() }
            composable(Tab.HISTORY.route) {
                HistoryScreen(onOpenRun = { id -> navController.navigate("history/$id") })
            }
            composable(Tab.INVENTORY.route) { InventoryScreen(onOpenSynthesis = { navController.navigate(SYNTHESIS) }) }
            composable(SYNTHESIS) { SynthesisScreen(onBack = { navController.popBackStack() }) }
            composable(RUN_DETAIL, arguments = listOf(navArgument("runId") { type = NavType.LongType })) { entry ->
                RunDetailScreen(
                    runId = entry.arguments?.getLong("runId") ?: 0L,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
