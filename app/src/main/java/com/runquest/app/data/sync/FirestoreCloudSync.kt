package com.runquest.app.data.sync

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.runquest.app.data.account.AccountPrefs
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.data.sync.FirestorePaths.leaderboardEntries
import com.runquest.app.data.sync.FirestorePaths.publicProfile
import com.runquest.app.data.sync.FirestorePaths.user
import com.runquest.app.data.sync.FirestorePaths.userCollection
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.social.Leaderboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/**
 * 로컬 변경을 Firestore 에 반영한다.
 * 쓰기를 기다리지 않으므로(오프라인이면 SDK 가 보관 후 전송) 화면이 멈추지 않는다.
 * 이 기기가 해당 계정과 동기화를 마친 뒤(첫 로그인 설정 완료)에만 동작한다.
 */
class FirestoreCloudSync(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val local: LocalDataStore,
    private val prefs: AccountPrefs,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) : CloudSync {

    private fun activeUid(): String? = auth.currentUser?.uid?.takeIf { it == prefs.syncedUid }

    private fun launchFor(block: suspend (uid: String) -> Unit) {
        val uid = activeUid() ?: return
        scope.launch {
            runCatching { block(uid) }.onFailure { Log.w(TAG, "클라우드 반영 실패", it) }
        }
    }

    override fun runSaved(runId: Long) = launchFor { uid ->
        val record = local.runRecord(runId) ?: return@launchFor
        val endedAt = record.run.endedAt
        val batch = firestore.batch()
        batch.set(
            firestore.userCollection(uid, FirestorePaths.RUNS).document(record.run.uuid),
            FirestoreMappers.runToMap(record, includeRoute = settings.settings.value.uploadRoutes),
        )
        local.itemsFromRun(runId).forEach {
            batch.set(firestore.userCollection(uid, FirestorePaths.ITEMS).document(it.uuid), FirestoreMappers.itemToMap(it))
        }
        // 이번 러닝으로 받은 퀘스트 보상·업적만 (기록 시각이 러닝 종료 시각과 같음)
        local.quests().filter { it.completedAt == endedAt }.forEach {
            batch.set(firestore.userCollection(uid, FirestorePaths.QUESTS).document(FirestoreMappers.questDocId(it)), FirestoreMappers.questToMap(it))
        }
        local.achievements().filter { it.unlockedAt == endedAt }.forEach {
            batch.set(firestore.userCollection(uid, FirestorePaths.ACHIEVEMENTS).document(it.id), FirestoreMappers.achievementToMap(it))
        }
        local.character()?.let {
            batch.set(firestore.user(uid), characterUpdate(it), SetOptions.merge())
        }
        batch.commit()
        pushStats(uid)
    }

    override fun runDeleted(runUuid: String) = launchFor { uid ->
        firestore.userCollection(uid, FirestorePaths.RUNS).document(runUuid).delete()
        pushStats(uid)
    }

    override fun itemsChanged(itemIds: List<Long>) = launchFor { uid ->
        val items = local.items(itemIds)
        if (items.isEmpty()) return@launchFor
        val batch = firestore.batch()
        items.forEach {
            batch.set(firestore.userCollection(uid, FirestorePaths.ITEMS).document(it.uuid), FirestoreMappers.itemToMap(it))
        }
        local.character()?.let { batch.set(firestore.user(uid), characterUpdate(it), SetOptions.merge()) }
        batch.commit()
    }

    override fun itemDeleted(itemUuid: String) = launchFor { uid ->
        val batch = firestore.batch()
        batch.delete(firestore.userCollection(uid, FirestorePaths.ITEMS).document(itemUuid))
        local.character()?.let { batch.set(firestore.user(uid), characterUpdate(it), SetOptions.merge()) }
        batch.commit()
    }

    override fun characterChanged() = launchFor { uid ->
        local.character()?.let { firestore.user(uid).set(characterUpdate(it), SetOptions.merge()) }
    }

    override fun refreshStats() = launchFor { uid -> pushStats(uid) }

    override fun privacyChanged() = launchFor { uid ->
        val s = settings.settings.value
        val update = mutableMapOf<String, Any?>("privacy" to FirestoreMappers.privacyToMap(s))
        local.character()?.let { update += characterUpdate(it) }
        firestore.user(uid).set(update, SetOptions.merge())
        pushStats(uid)
    }

    /** 이번 주 랭킹 항목과 공개 프로필(레벨)을 갱신한다. */
    private suspend fun pushStats(uid: String) {
        val now = Instant.now()
        val totals = Leaderboard.weeklyTotals(local.runs().map { it.toSummary() }, now, zone())
        val level = LevelSystem.levelInfo(local.character()?.totalXp ?: 0).level
        val nickname = prefs.nickname ?: "러너"
        val entry = firestore.leaderboardEntries(Leaderboard.weekKey(now, zone())).document(uid)
        if (!settings.settings.value.joinLeaderboard) {
            entry.delete() // 랭킹 참여 끔: 이번 주 항목을 지우고 올리지 않는다
        } else {
            entry.set(
                mapOf(
                    "nickname" to nickname,
                    "level" to level,
                    "distanceMeters" to totals.distanceMeters,
                    "runCount" to totals.runCount,
                    "updatedAt" to now.toEpochMilli(),
                ),
            )
        }
        firestore.publicProfile(uid).set(
            mapOf("nickname" to nickname, "level" to level, "title" to LevelSystem.tierFor(level).title),
            SetOptions.merge(),
        )
    }

    private fun characterUpdate(c: com.runquest.app.data.db.CharacterEntity) = mapOf(
        "character" to FirestoreMappers.characterToMap(c, includeBody = settings.settings.value.uploadBodyInfo),
        "updatedAt" to System.currentTimeMillis(),
    )

    private companion object {
        const val TAG = "CloudSync"
    }
}
