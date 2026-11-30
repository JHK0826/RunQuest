package com.runquest.app.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.runquest.app.ui.AppViewModelFactory
import com.runquest.app.ui.account.AccountSetupScreen
import com.runquest.app.ui.account.LoginScreen
import com.runquest.app.ui.account.SessionState
import com.runquest.app.ui.account.SessionViewModel
import com.runquest.app.ui.character.CharacterCreationScreen
import com.runquest.app.ui.character.HeroViewModel
import com.runquest.app.ui.settings.PrivacyPolicyScreen

/** 로그인 상태에 따라 로그인 → 첫 설정 → 메인 탭을 보여 준다. Firebase 미설정 빌드는 바로 메인 탭. */
@Composable
fun AppRoot(session: SessionViewModel = viewModel(factory = AppViewModelFactory.instance)) {
    val state by session.state.collectAsStateWithLifecycle()
    // 로그인 전에도 처리방침을 볼 수 있게 (내비게이션 그래프 밖)
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    if (showPolicy && (state is SessionState.SignedOut || state is SessionState.Setup)) {
        BackHandler { showPolicy = false }
        PrivacyPolicyScreen(onBack = { showPolicy = false })
        return
    }
    when (val s = state) {
        SessionState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        SessionState.SignedOut -> {
            val busy by session.signingIn.collectAsStateWithLifecycle()
            val error by session.loginError.collectAsStateWithLifecycle()
            Box(Modifier.safeDrawingPadding()) {
                LoginScreen(busy, error, onSignIn = session::signIn, onOpenPrivacyPolicy = { showPolicy = true })
            }
        }
        is SessionState.Setup -> Box(Modifier.safeDrawingPadding()) {
            AccountSetupScreen(
                state = s,
                onComplete = session::completeSetup,
                onRetry = session::retrySetup,
                onCancel = session::cancelSetup,
                onOpenPrivacyPolicy = { showPolicy = true },
            )
        }
        SessionState.LocalOnly, SessionState.Ready -> HeroGate { RunQuestNavHost() }
    }
}

/** 캐릭터가 하나도 없으면(처음 시작, v0.3 이하에서 업데이트) 캐릭터 만들기 창을 먼저 띄운다 */
@Composable
private fun HeroGate(content: @Composable () -> Unit) {
    val heroes: HeroViewModel = viewModel(factory = AppViewModelFactory.instance)
    val list by heroes.state.collectAsStateWithLifecycle()
    val s = list
    when {
        s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        s.heroes.isEmpty() -> Box(Modifier.safeDrawingPadding()) {
            CharacterCreationScreen(first = true, onDone = {}, viewModel = heroes)
        }
        else -> content()
    }
}
