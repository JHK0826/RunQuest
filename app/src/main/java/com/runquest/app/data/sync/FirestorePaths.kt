package com.runquest.app.data.sync

import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore

/** Firestore 경로. 구조와 권한은 저장소 루트의 firestore.rules 와 README 참고. */
object FirestorePaths {
    const val USERS = "users"
    const val RUNS = "runs"
    const val ITEMS = "items"
    const val QUESTS = "quests"
    const val ACHIEVEMENTS = "achievements"
    const val HEROES = "heroes"
    const val FRIENDS = "friends"
    const val PUBLIC_PROFILES = "public_profiles"
    const val FRIEND_CODES = "friend_codes"
    const val LEADERBOARDS = "leaderboards"
    const val ENTRIES = "entries"
    const val WORLD_BOSS = "world_boss"
    const val RANKINGS = "rankings"
    const val PETS = "pets"
    const val EGGS = "eggs"

    /** 사용자 문서 아래 개인 데이터 컬렉션 */
    val USER_COLLECTIONS = listOf(RUNS, ITEMS, QUESTS, ACHIEVEMENTS, FRIENDS, HEROES, PETS, EGGS)

    fun FirebaseFirestore.user(uid: String): DocumentReference = collection(USERS).document(uid)
    fun FirebaseFirestore.userCollection(uid: String, name: String): CollectionReference = user(uid).collection(name)
    fun FirebaseFirestore.publicProfile(uid: String): DocumentReference = collection(PUBLIC_PROFILES).document(uid)
    fun FirebaseFirestore.friendCode(code: String): DocumentReference = collection(FRIEND_CODES).document(code)
    fun FirebaseFirestore.leaderboardEntries(weekKey: String): CollectionReference =
        collection(LEADERBOARDS).document(weekKey).collection(ENTRIES)

    /** 주간 월드보스 피해 랭킹: world_boss/{주 키}/entries/{uid} */
    fun FirebaseFirestore.worldBossEntries(weekKey: String): CollectionReference =
        collection(WORLD_BOSS).document(weekKey).collection(ENTRIES)

    /** 랭킹(월간·주간·일간 거리, 전투력, 레벨 × 전체·직업별): rankings/{보드 키}/entries/{uid} */
    fun FirebaseFirestore.rankingEntries(boardKey: String): CollectionReference =
        collection(RANKINGS).document(boardKey).collection(ENTRIES)

    /** 직업별 주간 랭킹 (v0.5 이하): leaderboards/{주 키}_{직업}/entries/{uid} */
    fun classBoardKey(weekKey: String, cls: com.runquest.app.domain.CharacterClass) = "${weekKey}_${cls.name}"
}
