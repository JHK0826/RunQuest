package com.runquest.app.ui.history

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.runquest.app.ui.social.LeaderboardScreen

/** 기록 탭: 내 기록 | 랭킹 */
@Composable
fun RecordsScreen(onOpenRun: (Long) -> Unit, initialTab: Int = 0) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    Column {
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("내 기록") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("랭킹") })
        }
        if (tab == 0) HistoryScreen(onOpenRun = onOpenRun) else LeaderboardScreen()
    }
}
