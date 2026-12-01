package com.runquest.app.data.social

import java.time.ZoneId
import java.time.Instant
import com.runquest.app.domain.social.Rankings
import com.runquest.app.domain.social.RankingEntry
import com.runquest.app.data.sync.FirestorePaths.rankingEntries
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.runquest.app.data.account.AccountPrefs
import com.runquest.app.data.sync.FirestorePaths
import com.runquest.app.data.sync.FirestorePaths.friendCode
import com.runquest.app.data.sync.FirestorePaths.leaderboardEntries
import com.runquest.app.data.sync.FirestorePaths.publicProfile
import com.runquest.app.data.sync.FirestorePaths.user
import com.runquest.app.data.sync.FirestorePaths.userCollection
import com.runquest.app.data.sync.FirestorePaths.worldBossEntries
import com.runquest.app.domain.WorldBossEntry
import com.google.firebase.firestore.AggregateField
import com.runquest.app.domain.social.FriendCode
import kotlinx.coroutines.tasks.await

data class PublicProfile(
    val uid: String,
    val nickname: String,
    val level: Int,
    val title: String,
    val friendCode: String?,
)

enum class AddFriendResult(val message: String) {
    ADDED("친구를 추가했습니다."),
    INVALID_CODE("친구 코드는 6자리 영문·숫자입니다."),
    NOT_FOUND("해당 코드의 사용자를 찾을 수 없습니다."),
    SELF("내 코드는 추가할 수 없습니다."),
    ALREADY("이미 친구입니다."),
}

/** 공개 프로필, 친구 코드, 친구 목록, 주간 랭킹 */
class SocialRepository(
    private val firestore: FirebaseFirestore,
    private val prefs: AccountPrefs,
) {
    /** 클라우드에 저장된 내 닉네임·친구 코드 (없으면 null) */
    suspend fun loadProfile(uid: String): Pair<String?, String?> {
        val doc = firestore.user(uid).get().await()
        return doc.getString("nickname") to doc.getString("friendCode")
    }

    /** 첫 로그인 설정: 친구 코드를 확보하고 닉네임·공개 프로필을 저장한다. 친구 코드를 반환한다. */
    suspend fun setupProfile(uid: String, nickname: String, level: Int, title: String): String {
        val code = prefs.friendCode?.takeIf { prefs.syncedUid == uid }
            ?: firestore.user(uid).get().await().getString("friendCode")
            ?: claimNewFriendCode(uid)
        firestore.user(uid).set(mapOf("nickname" to nickname, "friendCode" to code), SetOptions.merge()).await()
        firestore.publicProfile(uid).set(
            mapOf("nickname" to nickname, "level" to level, "title" to title, "friendCode" to code),
            SetOptions.merge(),
        ).await()
        prefs.nickname = nickname
        prefs.friendCode = code
        return code
    }

    /** 겹치지 않는 친구 코드를 트랜잭션으로 선점한다. */
    private suspend fun claimNewFriendCode(uid: String): String {
        repeat(10) {
            val code = FriendCode.generate()
            val ref = firestore.friendCode(code)
            val claimed = firestore.runTransaction { tx ->
                if (tx.get(ref).exists()) false else {
                    tx.set(ref, mapOf("uid" to uid))
                    true
                }
            }.await()
            if (claimed) return code
        }
        throw IllegalStateException("친구 코드를 만들지 못했습니다. 잠시 후 다시 시도해 주세요.")
    }

    suspend fun updateNickname(uid: String, nickname: String, weekKey: String) {
        firestore.user(uid).set(mapOf("nickname" to nickname), SetOptions.merge()).await()
        firestore.publicProfile(uid).set(mapOf("nickname" to nickname), SetOptions.merge()).await()
        // 이번 주 직업별 랭킹에 이미 올라가 있으면 이름도 바꾼다 (없으면 무시)
        for (key in boardKeys(weekKey)) {
            runCatching { firestore.leaderboardEntries(key).document(uid).update("nickname", nickname).await() }
        }
        runCatching { firestore.worldBossEntries(weekKey).document(uid).update("nickname", nickname).await() }
        for (key in Rankings.allBoardKeys(Instant.now(), ZoneId.systemDefault())) {
            runCatching { firestore.rankingEntries(key).document(uid).update("nickname", nickname).await() }
        }
        prefs.nickname = nickname
    }

    suspend fun addFriend(uid: String, input: String): AddFriendResult {
        val code = FriendCode.normalize(input)
        if (!FriendCode.isValid(code)) return AddFriendResult.INVALID_CODE
        val friendUid = firestore.friendCode(code).get().await().getString("uid") ?: return AddFriendResult.NOT_FOUND
        if (friendUid == uid) return AddFriendResult.SELF
        val ref = firestore.userCollection(uid, FirestorePaths.FRIENDS).document(friendUid)
        if (ref.get().await().exists()) return AddFriendResult.ALREADY
        ref.set(mapOf("addedAt" to System.currentTimeMillis())).await()
        return AddFriendResult.ADDED
    }

    suspend fun removeFriend(uid: String, friendUid: String) {
        firestore.userCollection(uid, FirestorePaths.FRIENDS).document(friendUid).delete().await()
    }

    suspend fun friendUids(uid: String): List<String> =
        firestore.userCollection(uid, FirestorePaths.FRIENDS).get().await().documents.map { it.id }

    suspend fun friends(uid: String): List<PublicProfile> {
        val ids = friendUids(uid)
        return ids.chunked(WHERE_IN_LIMIT).flatMap { chunk ->
            firestore.collection(FirestorePaths.PUBLIC_PROFILES)
                .whereIn(FieldPath.documentId(), chunk).get().await().documents.map { d ->
                    PublicProfile(
                        uid = d.id,
                        nickname = d.getString("nickname") ?: "?",
                        level = d.getLong("level")?.toInt() ?: 1,
                        title = d.getString("title") ?: "",
                        friendCode = d.getString("friendCode"),
                    )
                }
        }.sortedBy { it.nickname }
    }

    /** 랭킹 상위 [limit] 명. [boardKey] 는 [Rankings.boardKey] */
    suspend fun ranking(boardKey: String, limit: Long = 50): List<RankingEntry> =
        firestore.rankingEntries(boardKey)
            .orderBy("value", Query.Direction.DESCENDING)
            .limit(limit)
            .get().await().documents.map { it.toRankingEntry() }

    /** 나와 친구들의 랭킹 */
    suspend fun friendsRanking(uid: String, boardKey: String): List<RankingEntry> {
        val ids = (friendUids(uid) + uid).distinct()
        return ids.chunked(WHERE_IN_LIMIT).flatMap { chunk ->
            firestore.rankingEntries(boardKey).whereIn(FieldPath.documentId(), chunk).get().await().documents.map { it.toRankingEntry() }
        }
    }

    /** 내 항목과 전체 순위 (나보다 값이 큰 사람 수 + 1). 없으면 null. */
    suspend fun myRanking(uid: String, boardKey: String): Pair<RankingEntry, Int>? {
        val doc = firestore.rankingEntries(boardKey).document(uid).get().await()
        if (!doc.exists()) return null
        val me = doc.toRankingEntry()
        val ahead = firestore.rankingEntries(boardKey).whereGreaterThan("value", me.value)
            .count().get(AggregateSource.SERVER).await().count
        return me to (ahead.toInt() + 1)
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toRankingEntry() = RankingEntry(
        uid = id,
        nickname = getString("nickname") ?: "?",
        level = getLong("level")?.toInt() ?: 1,
        value = (get("value") as? Number)?.toDouble() ?: 0.0,
        characterClass = getString("characterClass"),
        updatedAt = getLong("updatedAt") ?: 0L,
    )

    /** 월드보스 피해 순위 상위 [limit] 명 */
    suspend fun worldBossTop(weekKey: String, limit: Long = 10): List<WorldBossEntry> =
        firestore.worldBossEntries(weekKey)
            .orderBy("damage", Query.Direction.DESCENDING)
            .limit(limit)
            .get().await().documents.map { it.toBossEntry() }

    /** 내 월드보스 항목과 순위 (나보다 피해가 큰 사람 수 + 1). 없으면 null. */
    suspend fun worldBossMe(uid: String, weekKey: String): Pair<WorldBossEntry, Int>? {
        val doc = firestore.worldBossEntries(weekKey).document(uid).get().await()
        if (!doc.exists()) return null
        val me = doc.toBossEntry()
        val ahead = firestore.worldBossEntries(weekKey).whereGreaterThan("damage", me.damage)
            .count().get(AggregateSource.SERVER).await().count
        return me to (ahead.toInt() + 1)
    }

    /** 월드보스 참여자 수와 모두가 준 피해 합계 */
    suspend fun worldBossTotals(weekKey: String): Pair<Int, Long> {
        val snap = firestore.worldBossEntries(weekKey)
            .aggregate(AggregateField.count(), AggregateField.sum("damage"))
            .get(AggregateSource.SERVER).await()
        return snap.count.toInt() to ((snap.get(AggregateField.sum("damage")) as? Number)?.toLong() ?: 0L)
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toBossEntry() = WorldBossEntry(
        uid = id,
        nickname = getString("nickname") ?: "?",
        level = getLong("level")?.toInt() ?: 1,
        damage = getLong("damage") ?: 0L,
        runCount = getLong("runCount")?.toInt() ?: 0,
    )

    /** 계정 삭제 시 공개 데이터(프로필·친구 코드·이번 주 랭킹)를 지운다. */
    suspend fun deleteSocialData(uid: String, weekKey: String) {
        val code = firestore.user(uid).get().await().getString("friendCode") ?: prefs.friendCode
        firestore.publicProfile(uid).delete().await()
        code?.let { runCatching { firestore.friendCode(it).delete().await() } }
        for (key in boardKeys(weekKey)) runCatching { firestore.leaderboardEntries(key).document(uid).delete().await() }
        runCatching { firestore.worldBossEntries(weekKey).document(uid).delete().await() }
        // 랭킹: 지금 기간의 모든 보드 + 기간이 없는 전투력·레벨 보드
        for (key in Rankings.allBoardKeys(Instant.now(), ZoneId.systemDefault())) {
            runCatching { firestore.rankingEntries(key).document(uid).delete().await() }
        }
    }

    /** 이번 주의 직업별 랭킹 키 (v0.3 이하가 쓰던 통합 랭킹 키 포함) */
    private fun boardKeys(weekKey: String) =
        listOf(weekKey) + com.runquest.app.domain.CharacterClass.entries.map { FirestorePaths.classBoardKey(weekKey, it) }

    private companion object {
        const val WHERE_IN_LIMIT = 30
    }
}
