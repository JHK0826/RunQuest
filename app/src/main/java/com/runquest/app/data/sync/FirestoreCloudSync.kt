package com.runquest.app.data.sync

import com.runquest.app.domain.social.RankingRun
import com.runquest.app.domain.social.RankingHero
import com.runquest.app.domain.social.Rankings
import com.runquest.app.data.sync.FirestorePaths.rankingEntries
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
import com.runquest.app.data.sync.FirestorePaths.worldBossEntries
import com.runquest.app.domain.Raid
import com.runquest.app.domain.Equipment
import com.runquest.app.domain.Combat
import com.runquest.app.domain.ClassGrowth
import com.runquest.app.domain.CharacterClass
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
            batch.set(firestore.userCollection(uid, FirestorePaths.ITEMS).document(it.uuid), FirestoreMappers.itemToMap(it, record.heroUuid))
        }
        local.hero(record.run.heroId)?.let { putHero(batch, uid, it) }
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
            batch.set(firestore.userCollection(uid, FirestorePaths.ITEMS).document(it.uuid), FirestoreMappers.itemToMap(it, local.heroUuid(it.heroId)))
        }
        items.mapNotNull { it.heroId }.distinct().forEach { id -> local.hero(id)?.let { putHero(batch, uid, it) } } // 골드
        batch.commit()
        pushStats(uid) // 장비가 바뀌면 전투력 → 월드보스 피해가 바뀐다
    }

    override fun itemDeleted(itemUuid: String) = launchFor { uid ->
        val batch = firestore.batch()
        batch.delete(firestore.userCollection(uid, FirestorePaths.ITEMS).document(itemUuid))
        local.activeHero()?.let { putHero(batch, uid, it) } // 판매 골드
        batch.commit()
    }

    override fun itemsDeleted(itemUuids: List<String>) = launchFor { uid ->
        // 한 배치는 최대 500건: 캐릭터(골드) 1건을 위해 자리를 남긴다
        itemUuids.chunked(400).forEachIndexed { i, chunk ->
            val batch = firestore.batch()
            chunk.forEach { batch.delete(firestore.userCollection(uid, FirestorePaths.ITEMS).document(it)) }
            if (i == 0) local.activeHero()?.let { putHero(batch, uid, it) } // 판매 골드
            batch.commit()
        }
    }

    override fun characterChanged() = launchFor { uid ->
        val batch = firestore.batch()
        local.character()?.let { batch.set(firestore.user(uid), characterUpdate(it), SetOptions.merge()) }
        local.heroes().forEach { putHero(batch, uid, it) }
        batch.commit()
        pushStats(uid) // 캐릭터를 바꾸면 전투력이 바뀐다
    }

    private fun putHero(batch: com.google.firebase.firestore.WriteBatch, uid: String, hero: com.runquest.app.data.db.HeroEntity) {
        batch.set(firestore.userCollection(uid, FirestorePaths.HEROES).document(hero.uuid), FirestoreMappers.heroToMap(hero))
    }

    override fun refreshStats() = launchFor { uid -> pushStats(uid) }

    override fun questCompleted(questId: String, periodKey: String) = launchFor { uid ->
        val q = local.quests().firstOrNull { it.questId == questId && it.periodKey == periodKey } ?: return@launchFor
        firestore.userCollection(uid, FirestorePaths.QUESTS).document(FirestoreMappers.questDocId(q)).set(FirestoreMappers.questToMap(q))
    }

    override fun privacyChanged() = launchFor { uid ->
        val s = settings.settings.value
        val update = mutableMapOf<String, Any?>("privacy" to FirestoreMappers.privacyToMap(s))
        local.character()?.let { update += characterUpdate(it) }
        firestore.user(uid).set(update, SetOptions.merge())
        pushStats(uid)
    }

    /**
     * 이번 주 직업별 랭킹 항목과 공개 프로필을 갱신한다.
     * 캐릭터마다 그 캐릭터로 달린 거리를 그 직업 랭킹(leaderboards/{주}_{직업})에 올린다.
     * 같은 직업 캐릭터가 여럿이면 거리를 합친다(한 사람은 직업마다 한 줄).
     */
    private suspend fun pushStats(uid: String) {
        val now = Instant.now()
        val heroes = local.heroes()
        val runs = local.runs()
        val items = local.items()
        val nickname = prefs.nickname ?: "러너"
        val join = settings.settings.value.joinLeaderboard
        fun powerOf(h: com.runquest.app.data.db.HeroEntity): Int {
            val equipped = items.filter { it.heroId == h.id && it.equipped }.map { it.toItem() }
            return Combat.compute(h.cls, h.level, ClassGrowth.baseStats(h.cls, h.level) + Equipment.totalBonus(equipped)).combatPower
        }
        // 랭킹: 월간·주간·일간 거리, 전투력, 레벨 × 전체·직업별 (랭킹 참여를 끄거나 기간 기록이 없으면 지운다)
        val clsById = heroes.associate { it.id to it.cls }
        val uploads = Rankings.uploads(
            heroes = heroes.map { RankingHero(it.cls, it.level, powerOf(it)) },
            runs = runs.map { RankingRun(it.heroId?.let(clsById::get), it.endedAt, it.distanceMeters) },
            now = now,
            zone = zone(),
        )
        uploads.chunked(400).forEach { chunk ->
            val batch = firestore.batch()
            chunk.forEach { u ->
                val ref = firestore.rankingEntries(u.boardKey).document(uid)
                if (!join || u.value == null) {
                    batch.delete(ref)
                } else {
                    batch.set(
                        ref,
                        mapOf(
                            "nickname" to nickname,
                            "level" to u.level,
                            "value" to u.value,
                            "characterClass" to u.characterClass,
                            "updatedAt" to now.toEpochMilli(),
                        ),
                    )
                }
            }
            batch.commit()
        }
        // 주간 월드보스: 이번 주 총 거리(모든 캐릭터) × 지금 캐릭터 전투력 (랭킹 참여를 끄면 지운다)
        val bossEntry = firestore.worldBossEntries(Raid.weekKey(now, zone())).document(uid)
        val raidRuns = runs.map { it.toRaidInput() }
        val active = local.activeHero()
        val power = active?.let(::powerOf) ?: 0
        val damage = Raid.weekDamage(raidRuns, power, now, zone())
        if (!join || damage <= 0) {
            bossEntry.delete()
        } else {
            bossEntry.set(
                mapOf(
                    "nickname" to nickname,
                    "level" to (local.activeHero()?.level ?: 1),
                    "damage" to damage,
                    "runCount" to Raid.weekRunCount(raidRuns, now, zone()),
                    "updatedAt" to now.toEpochMilli(),
                ),
            )
        }
        val hero = local.activeHero()
        val level = hero?.level ?: 1
        firestore.publicProfile(uid).set(
            mapOf(
                "nickname" to nickname,
                "level" to level,
                "title" to (hero?.title ?: "견습 모험가"),
                "characterClass" to hero?.characterClass,
            ),
            SetOptions.merge(),
        )
    }

    private suspend fun characterUpdate(c: com.runquest.app.data.db.CharacterEntity) = mapOf(
        "character" to FirestoreMappers.characterToMap(
            c, includeBody = settings.settings.value.uploadBodyInfo, activeHeroUuid = local.activeHero()?.uuid,
        ),
        "updatedAt" to System.currentTimeMillis(),
    )

    private companion object {
        const val TAG = "CloudSync"
    }
}
