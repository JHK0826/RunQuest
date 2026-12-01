package com.runquest.app.ui.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.account.AccountViewModel
import com.runquest.app.ui.account.FriendCodeCard
import com.runquest.app.ui.account.FriendsCard

/** 소셜 탭: 내 친구 코드, 친구 추가·삭제·목록 */
@Composable
fun SocialScreen(viewModel: AccountViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); viewModel.dismissMessage() } }

    if (s.localOnly) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                "로그인하면 친구 코드로 친구를 맺고, 랭킹·월드보스에서 함께 겨룰 수 있어요.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("친구", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FriendCodeCard(s.friendCode)
            FriendsCard(s, onAdd = viewModel::addFriend, onRemove = viewModel::removeFriend)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}
