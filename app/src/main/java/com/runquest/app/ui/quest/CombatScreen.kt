package com.runquest.app.ui.quest

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** 전투 탭: 일일 던전 | 주간 월드보스 */
@Composable
fun CombatScreen(initialTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    Column {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("던전") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("월드보스") })
        }
        if (tab == 0) DungeonScreen() else RaidScreen()
    }
}
