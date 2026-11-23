package com.runquest.app.data.account

import android.content.Context

/** 계정·동기화 상태를 기기에 기억한다. 로그아웃하면 지운다. */
class AccountPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    /** 이 기기의 로컬 DB 가 어느 계정과 동기화되어 있는지. 첫 로그인 판단에 쓴다. */
    var syncedUid: String?
        get() = prefs.getString(KEY_SYNCED_UID, null)
        set(value) = prefs.edit().putString(KEY_SYNCED_UID, value).apply()

    var nickname: String?
        get() = prefs.getString(KEY_NICKNAME, null)
        set(value) = prefs.edit().putString(KEY_NICKNAME, value).apply()

    var friendCode: String?
        get() = prefs.getString(KEY_FRIEND_CODE, null)
        set(value) = prefs.edit().putString(KEY_FRIEND_CODE, value).apply()

    var lastSyncAt: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC, value).apply()

    fun clear() = prefs.edit().clear().apply()

    private companion object {
        const val KEY_SYNCED_UID = "synced_uid"
        const val KEY_NICKNAME = "nickname"
        const val KEY_FRIEND_CODE = "friend_code"
        const val KEY_LAST_SYNC = "last_sync_at"
    }
}
