package com.runquest.app.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.FirebaseServices
import com.runquest.app.data.account.AuthRepository
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.domain.social.Leaderboard
import com.runquest.app.domain.social.LeaderboardEntry
import com.runquest.app.domain.social.RankedEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

enum class LeaderboardMode(val label: String) { GLOBAL("전체"), FRIENDS("친구") }

data class LeaderboardUiState(
    val available: Boolean = true,
    val mode: LeaderboardMode = LeaderboardMode.GLOBAL,
    val weekKey: String = "",
    val loading: Boolean = false,
    val entries: List<RankedEntry> = emptyList(),
    /** 전체 랭킹에서 내 항목과 순위 (상위 목록 밖이어도 표시) */
    val me: Pair<LeaderboardEntry, Int>? = null,
    val myUid: String? = null,
    val error: String? = null,
    /** 개인정보 설정에서 랭킹 참여를 끔 */
    val optedOut: Boolean = false,
)

class LeaderboardViewModel(
    private val auth: AuthRepository,
    private val firebase: FirebaseServices?,
    private val appSettings: AppSettings? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(LeaderboardUiState(available = firebase != null))
    val state: StateFlow<LeaderboardUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun setMode(mode: LeaderboardMode) {
        if (_state.value.mode == mode) return
        _state.update { it.copy(mode = mode) }
        refresh()
    }

    fun refresh() {
        val fb = firebase ?: return
        val uid = auth.currentUser.value?.uid ?: return
        val week = Leaderboard.weekKey(Instant.now(), ZoneId.systemDefault())
        viewModelScope.launch {
            val optedOut = appSettings?.settings?.value?.joinLeaderboard == false
            _state.update { it.copy(loading = true, error = null, weekKey = week, myUid = uid, optedOut = optedOut) }
            runCatching {
                val list = when (_state.value.mode) {
                    LeaderboardMode.GLOBAL -> fb.socialRepository.globalLeaderboard(week)
                    LeaderboardMode.FRIENDS -> fb.socialRepository.friendsLeaderboard(uid, week)
                }
                Leaderboard.rank(list) to fb.socialRepository.myRank(uid, week)
            }.onSuccess { (ranked, me) -> _state.update { it.copy(loading = false, entries = ranked, me = me) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "랭킹을 불러오지 못했습니다.") } }
        }
    }
}
