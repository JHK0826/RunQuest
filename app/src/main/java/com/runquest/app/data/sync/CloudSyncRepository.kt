package com.runquest.app.data.sync

import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.WriteBatch
import com.runquest.app.data.account.AccountPrefs
import com.runquest.app.data.settings.AppSettings
import com.runquest.app.data.settings.Settings
import com.runquest.app.data.sync.FirestorePaths.user
import com.runquest.app.data.sync.FirestorePaths.userCollection
import com.runquest.app.domain.LevelSystem
import com.runquest.app.domain.sync.DataSummary
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * 계정 단위의 일괄 동기화: 첫 로그인 판단, 전체 업로드·다운로드, 계정 데이터 삭제.
 * 네트워크가 필요한 작업이라 시간 제한을 두고, 실패하면 예외를 던져 화면에서 다시 시도하게 한다.
 */
class CloudSyncRepository(
    private val firestore: FirebaseFirestore,
    private val local: LocalDataStore,
    private val prefs: AccountPrefs,
    private val settings: AppSettings,
) {
    fun isSyncedWith(uid: String): Boolean = prefs.syncedUid == uid

    suspend fun localSummary(): DataSummary = local.summary()

    /** 클라우드에 저장된 데이터 요약. 아무것도 없으면 null. */
    suspend fun cloudSummary(uid: String): DataSummary? = network {
        val userDoc = firestore.user(uid).get().await()
        @Suppress("UNCHECKED_CAST")
        val character = (userDoc.get("character") as? Map<String, Any?>)?.let(FirestoreMappers::mapToCharacter)
        val distanceSum = AggregateField.sum("distanceMeters")
        val runsAgg = firestore.userCollection(uid, FirestorePaths.RUNS)
            .aggregate(AggregateField.count(), distanceSum)
            .get(AggregateSource.SERVER).await()
        val itemCount = firestore.userCollection(uid, FirestorePaths.ITEMS).count().get(AggregateSource.SERVER).await().count
        val heroes = firestore.userCollection(uid, FirestorePaths.HEROES).get().await().documents.mapNotNull { it.data }.map(FirestoreMappers::mapToHero)
        // 캐릭터별 경험치의 합 (v0.3 이하 계정은 단일 캐릭터 값)
        val xp = heroes.sumOf { it.totalXp } + (character?.totalXp ?: 0L)
        val summary = DataSummary(
            totalXp = xp,
            level = heroes.maxOfOrNull { it.level } ?: LevelSystem.levelInfo(xp).level,
            runCount = runsAgg.count.toInt(),
            totalDistanceMeters = runsAgg.getDouble(distanceSum) ?: 0.0,
            itemCount = itemCount.toInt(),
        )
        if (summary.isEmpty) null else summary
    }

    /**
     * 이 기기의 데이터를 클라우드에 올린다.
     * @param replaceCloud true 이면 클라우드의 기존 개인 데이터를 먼저 지운다 ("이 기기 데이터로 덮어쓰기").
     */
    suspend fun uploadAll(uid: String, replaceCloud: Boolean) = network {
        if (replaceCloud) deleteCollections(uid, FirestorePaths.USER_COLLECTIONS - FirestorePaths.FRIENDS)
        val snapshot = local.snapshot()
        val privacy = settings.settings.value
        val writes = ArrayList<(WriteBatch) -> Unit>()
        snapshot.runs.forEach { r ->
            writes += { b ->
                b.set(
                    firestore.userCollection(uid, FirestorePaths.RUNS).document(r.run.uuid),
                    FirestoreMappers.runToMap(r, includeRoute = privacy.uploadRoutes),
                )
            }
        }
        snapshot.items.forEach { (i, heroUuid) ->
            writes += { b -> b.set(firestore.userCollection(uid, FirestorePaths.ITEMS).document(i.uuid), FirestoreMappers.itemToMap(i, heroUuid)) }
        }
        snapshot.heroes.forEach { h ->
            writes += { b -> b.set(firestore.userCollection(uid, FirestorePaths.HEROES).document(h.uuid), FirestoreMappers.heroToMap(h)) }
        }
        snapshot.pets.forEach { (p, heroUuid) ->
            writes += { b -> b.set(firestore.userCollection(uid, FirestorePaths.PETS).document(p.uuid), FirestoreMappers.petToMap(p, heroUuid)) }
        }
        snapshot.eggs.forEach { (e, heroUuid) ->
            writes += { b -> b.set(firestore.userCollection(uid, FirestorePaths.EGGS).document(e.uuid), FirestoreMappers.eggToMap(e, heroUuid)) }
        }
        snapshot.quests.forEach { q ->
            writes += { b -> b.set(firestore.userCollection(uid, FirestorePaths.QUESTS).document(FirestoreMappers.questDocId(q)), FirestoreMappers.questToMap(q)) }
        }
        snapshot.achievements.forEach { a ->
            writes += { b -> b.set(firestore.userCollection(uid, FirestorePaths.ACHIEVEMENTS).document(a.id), FirestoreMappers.achievementToMap(a)) }
        }
        snapshot.character?.let { c ->
            writes += { b ->
                b.set(
                    firestore.user(uid),
                    mapOf(
                        "character" to FirestoreMappers.characterToMap(c, includeBody = privacy.uploadBodyInfo, activeHeroUuid = snapshot.activeHeroUuid),
                        "privacy" to FirestoreMappers.privacyToMap(privacy),
                        "updatedAt" to System.currentTimeMillis(),
                    ),
                    SetOptions.merge(),
                )
            }
        }
        writes.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { it(batch) }
            batch.commit().await()
        }
    }

    /** 클라우드 데이터를 내려받아 이 기기의 데이터를 바꾼다. */
    suspend fun downloadAll(uid: String) = network {
        val userDoc = firestore.user(uid).get().await()
        @Suppress("UNCHECKED_CAST")
        val characterMap = userDoc.get("character") as? Map<String, Any?>
        val character = characterMap?.let(FirestoreMappers::mapToCharacter)
            ?.let { FirestoreMappers.mergeBodyInfo(it, local.character()) }
            ?.let { if (settings.settings.value.consent.bodyInfo) it else FirestoreMappers.withoutBodyInfo(it) }
        // 계정에 저장된 개인정보 설정을 이 기기에도 적용한다 (동의 기록은 기기 값 유지)
        val cloudPrivacy = userDoc.get("privacy") as? Map<*, *>
        settings.update { FirestoreMappers.applyPrivacy(it, cloudPrivacy) }
        suspend fun docs(name: String) = firestore.userCollection(uid, name).get().await().documents.mapNotNull { it.data }
        val snapshot = LocalSnapshot(
            character = character,
            runs = docs(FirestorePaths.RUNS).map(FirestoreMappers::mapToRun),
            items = docs(FirestorePaths.ITEMS).map(FirestoreMappers::mapToItem),
            quests = docs(FirestorePaths.QUESTS).map(FirestoreMappers::mapToQuest),
            achievements = docs(FirestorePaths.ACHIEVEMENTS).map(FirestoreMappers::mapToAchievement),
            heroes = docs(FirestorePaths.HEROES).map(FirestoreMappers::mapToHero),
            activeHeroUuid = characterMap?.get("activeHeroUuid") as? String,
            pets = docs(FirestorePaths.PETS).map(FirestoreMappers::mapToPet),
            eggs = docs(FirestorePaths.EGGS).map(FirestoreMappers::mapToEgg),
        )
        local.replaceAll(snapshot)
    }

    /** 수동 동기화: 이 기기 데이터를 올린 뒤(병합) 클라우드 전체를 다시 받는다. */
    suspend fun syncNow(uid: String) {
        uploadAll(uid, replaceCloud = false)
        downloadAll(uid)
        markSynced(uid)
    }

    /** 계정에 저장된 개인정보 설정 (없으면 null) */
    suspend fun cloudPrivacy(uid: String): Settings? = network {
        (firestore.user(uid).get().await().get("privacy") as? Map<*, *>)?.let { FirestoreMappers.applyPrivacy(settings.settings.value, it) }
    }

    /** 클라우드에 이미 올라간 러닝 경로를 모두 지운다. 지운 러닝 수를 반환한다. */
    suspend fun deleteCloudRoutes(uid: String): Int = network {
        val refs = firestore.userCollection(uid, FirestorePaths.RUNS).get().await().documents.map { it.reference }
        refs.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.update(it, "route", FieldValue.delete()) }
            batch.commit().await()
        }
        refs.size
    }

    fun markSynced(uid: String) {
        prefs.syncedUid = uid
        prefs.lastSyncAt = System.currentTimeMillis()
    }

    /** 계정 삭제: 개인 데이터 컬렉션과 사용자 문서를 지운다. */
    suspend fun deleteUserData(uid: String) = network {
        deleteCollections(uid, FirestorePaths.USER_COLLECTIONS)
        firestore.user(uid).delete().await()
    }

    /** 오프라인에서 쌓인 쓰기가 서버에 모두 전달될 때까지 기다린다. 시간 안에 못 보내면 false. */
    suspend fun flushPendingWrites(timeoutMillis: Long = 8_000): Boolean =
        runCatching { withTimeout(timeoutMillis) { firestore.waitForPendingWrites().await() } }.isSuccess

    private suspend fun deleteCollections(uid: String, names: List<String>) {
        for (name in names) {
            val refs = firestore.userCollection(uid, name).get().await().documents.map { it.reference }
            refs.chunked(BATCH_LIMIT).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
        }
    }

    private suspend fun <T> network(block: suspend () -> T): T =
        try {
            withTimeout(NETWORK_TIMEOUT_MS) { block() }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw SyncException("서버에 연결하지 못했습니다. 네트워크 상태를 확인하고 다시 시도해 주세요.", e)
        }

    private companion object {
        const val BATCH_LIMIT = 400 // Firestore 일괄 쓰기 최대 500건
        const val NETWORK_TIMEOUT_MS = 30_000L
    }
}

class SyncException(message: String, cause: Throwable? = null) : Exception(message, cause)
