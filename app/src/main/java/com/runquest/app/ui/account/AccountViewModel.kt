package com.runquest.app.ui.account

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.runquest.app.FirebaseServices
import com.runquest.app.data.account.AccountPrefs
import com.runquest.app.data.account.AuthRepository
import com.runquest.app.data.social.PublicProfile
import com.runquest.app.data.sync.LocalDataStore
import com.runquest.app.domain.social.Leaderboard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

data class AccountUiState(
    val localOnly: Boolean = false,
    val email: String? = null,
    val nickname: String = "",
    val friendCode: String? = null,
    val friends: List<PublicProfile> = emptyList(),
    val friendsLoading: Boolean = false,
    val lastSyncAt: Long = 0,
    val busy: Boolean = false,
    /** 오프라인이라 미전송 데이터가 남은 채 로그아웃하려 할 때 확인 */
    val confirmOfflineSignOut: Boolean = false,
    val message: String? = null,
)

class AccountViewModel(
    private val auth: AuthRepository,
    private val firebase: FirebaseServices?,
    private val prefs: AccountPrefs,
    private val local: LocalDataStore,
) : ViewModel() {

    private val _state = MutableStateFlow(
        AccountUiState(
            localOnly = firebase == null,
            email = auth.currentUser.value?.email,
            nickname = prefs.nickname ?: "",
            friendCode = prefs.friendCode,
            lastSyncAt = prefs.lastSyncAt,
        ),
    )
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    private val uid: String? get() = auth.currentUser.value?.uid

    init {
        refreshFriends()
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun refreshFriends() {
        val fb = firebase ?: return
        val uid = uid ?: return
        viewModelScope.launch {
            _state.update { it.copy(friendsLoading = true) }
            runCatching { fb.socialRepository.friends(uid) }
                .onSuccess { list -> _state.update { it.copy(friends = list, friendsLoading = false) } }
                .onFailure { e -> _state.update { it.copy(friendsLoading = false, message = "친구 목록을 불러오지 못했습니다: ${e.message}") } }
        }
    }

    fun updateNickname(nickname: String) = work("닉네임을 바꿨습니다.") { fb, uid ->
        val name = nickname.trim().take(SessionViewModel.NICKNAME_MAX)
        require(name.isNotEmpty()) { "닉네임을 입력해 주세요." }
        fb.socialRepository.updateNickname(uid, name, Leaderboard.weekKey(Instant.now(), ZoneId.systemDefault()))
        _state.update { it.copy(nickname = name) }
    }

    fun addFriend(code: String) = work(null) { fb, uid ->
        val result = fb.socialRepository.addFriend(uid, code)
        _state.update { it.copy(message = result.message) }
        if (result == com.runquest.app.data.social.AddFriendResult.ADDED) refreshFriends()
    }

    fun removeFriend(friendUid: String) = work("친구를 삭제했습니다.") { fb, uid ->
        fb.socialRepository.removeFriend(uid, friendUid)
        _state.update { s -> s.copy(friends = s.friends.filterNot { it.uid == friendUid }) }
    }

    fun syncNow() = work("동기화했습니다.") { fb, uid ->
        fb.syncRepository.syncNow(uid)
        fb.cloudSync.refreshStats()
        _state.update { it.copy(lastSyncAt = prefs.lastSyncAt) }
    }

    /** 미전송 데이터를 보낸 뒤 로그아웃하고 이 기기의 데이터를 지운다. [force] 면 미전송 데이터를 버린다. */
    fun signOut(force: Boolean = false) = work(null) { fb, _ ->
        _state.update { it.copy(confirmOfflineSignOut = false) }
        if (!force && !fb.syncRepository.flushPendingWrites()) {
            _state.update { it.copy(confirmOfflineSignOut = true) }
            return@work
        }
        clearDeviceAndSignOut()
    }

    fun dismissOfflineSignOut() = _state.update { it.copy(confirmOfflineSignOut = false) }

    /** 본인 확인 후 클라우드 데이터·공개 정보·계정을 모두 삭제한다. */
    fun deleteAccount(activityContext: Context) = work(null) { fb, uid ->
        auth.reauthenticate(activityContext)
        fb.socialRepository.deleteSocialData(uid, Leaderboard.weekKey(Instant.now(), ZoneId.systemDefault()))
        fb.syncRepository.deleteUserData(uid)
        local.clearAll()
        prefs.clear()
        auth.deleteCurrentUser()
        auth.signOut()
    }

    private suspend fun clearDeviceAndSignOut() {
        local.clearAll()
        prefs.clear()
        auth.signOut()
    }

    private fun work(successMessage: String?, block: suspend (FirebaseServices, String) -> Unit) {
        val fb = firebase ?: return
        val uid = uid ?: return
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            runCatching { block(fb, uid) }
                .onSuccess { successMessage?.let { m -> _state.update { it.copy(message = m) } } }
                .onFailure { e -> _state.update { it.copy(message = e.message ?: "작업에 실패했습니다.") } }
            _state.update { it.copy(busy = false) }
        }
    }
}
