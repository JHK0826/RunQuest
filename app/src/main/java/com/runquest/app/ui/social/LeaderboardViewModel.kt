package com.runquest.app.ui.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.FirebaseServices
import com.runquest.app.data.account.AuthRepository
import com.runquest.app.data.repository.CharacterRepository
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.domain.CharacterClass
import com.runquest.app.domain.social.RankedRanking
import com.runquest.app.domain.social.RankingEntry
import com.runquest.app.domain.social.RankingKind
import com.runquest.app.domain.social.Rankings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

enum class LeaderboardMode(val label: String) { GLOBAL("전체"), FRIENDS("친구") }

/** 랭킹을 읽는 곳 (로그인한 Firebase 빌드). 테스트에서는 가짜로 바꾼다. */
interface RankingSource {
    suspend fun top(boardKey: String): List<RankingEntry>
    suspend fun friends(boardKey: String): List<RankingEntry>
    suspend fun me(boardKey: String): Pair<RankingEntry, Int>?
}

data class LeaderboardUiState(
    val available: Boolean = true,
    val kind: RankingKind = RankingKind.WEEKLY_DISTANCE,
    /** null = 전체 직업 */
    val cls: CharacterClass? = null,
    val mode: LeaderboardMode = LeaderboardMode.GLOBAL,
    /** 기간 표시 (예: W2026-49). 전투력·레벨은 null */
    val period: String? = null,
    val loading: Boolean = false,
    val entries: List<RankedRanking> = emptyList(),
    /** 전체 랭킹에서 내 항목과 순위 (상위 목록 밖이어도 표시) */
    val me: Pair<RankingEntry, Int>? = null,
    val myUid: String? = null,
    val error: String? = null,
    /** 개인정보 설정에서 랭킹 참여를 끔 */
    val optedOut: Boolean = false,
)

class LeaderboardViewModel(
    private val auth: AuthRepository?,
    private val source: RankingSource?,
    private val appSettings: AppSettings? = null,
    private val clock: () -> Instant = { Instant.now() },
) : ViewModel() {

    constructor(auth: AuthRepository, firebase: FirebaseServices?, appSettings: AppSettings?, @Suppress("UNUSED_PARAMETER") characterRepository: CharacterRepository?) : this(
        auth = auth,
        source = firebase?.let { fb ->
            object : RankingSource {
                private fun uid() = auth.currentUser.value?.uid ?: error("로그인하지 않았습니다.")
                override suspend fun top(boardKey: String) = fb.socialRepository.ranking(boardKey)
                override suspend fun friends(boardKey: String) = fb.socialRepository.friendsRanking(uid(), boardKey)
                override suspend fun me(boardKey: String) = fb.socialRepository.myRanking(uid(), boardKey)
            }
        },
        appSettings = appSettings,
    )

    private val _state = MutableStateFlow(LeaderboardUiState(available = source != null))
    val state: StateFlow<LeaderboardUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun setKind(kind: RankingKind) {
        if (_state.value.kind == kind) return
        _state.update { it.copy(kind = kind) }
        refresh()
    }

    fun setClass(cls: CharacterClass?) {
        if (_state.value.cls == cls) return
        _state.update { it.copy(cls = cls) }
        refresh()
    }

    fun setMode(mode: LeaderboardMode) {
        if (_state.value.mode == mode) return
        _state.update { it.copy(mode = mode) }
        refresh()
    }

    fun refresh() {
        val src = source ?: return
        val now = clock()
        val zone = ZoneId.systemDefault()
        val s = _state.value
        val board = Rankings.boardKey(s.kind, s.cls, now, zone)
        viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true, error = null, period = Rankings.periodKey(s.kind, now, zone),
                    myUid = auth?.currentUser?.value?.uid, optedOut = appSettings?.settings?.value?.joinLeaderboard == false,
                )
            }
            runCatching {
                val list = if (s.mode == LeaderboardMode.FRIENDS) src.friends(board) else src.top(board)
                Rankings.rank(list) to src.me(board)
            }.onSuccess { (ranked, me) ->
                // 고르는 사이에 바뀌었으면 버린다
                if (_state.value.kind == s.kind && _state.value.cls == s.cls && _state.value.mode == s.mode) {
                    _state.update { it.copy(loading = false, entries = ranked, me = me) }
                }
            }.onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "랭킹을 불러오지 못했습니다.") } }
        }
    }
}
