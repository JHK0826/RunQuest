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
import com.runquest.app.ui.account.ConsentScreen
import com.runquest.app.ui.account.LoginScreen
import com.runquest.app.ui.account.SessionState
import com.runquest.app.ui.account.SessionViewModel
import com.runquest.app.ui.character.CharacterCreationScreen
import com.runquest.app.ui.character.HeroViewModel
import com.runquest.app.ui.settings.PrivacyPolicyScreen
import com.runquest.app.ui.settings.SettingsViewModel
import com.runquest.app.domain.ConsentPolicy

/**
 * 동의 → 로그인 → 첫 설정 → 캐릭터 만들기 → 메인 탭 순서로 보여 준다. Firebase 미설정 빌드는 로그인·첫 설정을 건너뛴다.
 * 동의는 로그인보다 먼저 받는다(로그인하면 Google 계정 정보를 받으므로).
 */
@Composable
fun AppRoot(
    session: SessionViewModel = viewModel(factory = AppViewModelFactory.instance),
    settingsVm: SettingsViewModel = viewModel(factory = AppViewModelFactory.instance),
) {
    val state by session.state.collectAsStateWithLifecycle()
    val settings by settingsVm.settings.collectAsStateWithLifecycle()
    val needsConsent = ConsentPolicy.needsConsent(settings.consent)
    // 로그인 전에도 처리방침을 볼 수 있게 (내비게이션 그래프 밖)
    var showPolicy by rememberSaveable { mutableStateOf(false) }
    if (showPolicy && (needsConsent || state is SessionState.SignedOut || state is SessionState.Setup)) {
        BackHandler { showPolicy = false }
        PrivacyPolicyScreen(onBack = { showPolicy = false })
        return
    }
    if (needsConsent) {
        Box(Modifier.safeDrawingPadding()) {
            ConsentScreen(
                onAgree = settingsVm::agree,
                onOpenPrivacyPolicy = { showPolicy = true },
                renewal = settings.consent.version > 0,
            )
        }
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
