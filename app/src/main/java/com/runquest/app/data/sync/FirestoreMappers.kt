package com.runquest.app.data.sync

import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.db.RunEntity
import com.runquest.app.domain.PolylineCodec
import com.runquest.app.domain.Split

/**
 * Room 엔티티 ↔ Firestore 문서(Map) 변환.
 * Firebase 타입에 의존하지 않는 순수 함수라 JVM 단위 테스트로 검증한다.
 * Firestore 는 정수를 Long, 실수를 Double 로 돌려주므로 읽을 때 Number 로 받아 변환한다.
 */
object FirestoreMappers {

    fun runToMap(record: RunRecord): Map<String, Any?> = with(record.run) {
        mapOf(
            "uuid" to uuid,
            "startedAt" to startedAt,
            "endedAt" to endedAt,
            "distanceMeters" to distanceMeters,
            "activeMillis" to activeMillis,
            "xpEarned" to xpEarned,
            "paceMultiplier" to paceMultiplier,
            "rejectedPoints" to rejectedPoints,
            "flaggedDistanceMeters" to flaggedDistanceMeters,
            "caloriesKcal" to caloriesKcal,
            "goldEarned" to goldEarned,
            "itemsFound" to itemsFound,
            // 배열 안의 배열은 저장할 수 없으므로 구간마다 encoded polyline 문자열 1개
            "route" to record.segments.map { PolylineCodec.encode(it) },
            "splits" to record.splits.map { mapOf("distanceMeters" to it.distanceMeters, "durationMillis" to it.durationMillis) },
            "steps" to steps,
        )
    }

    fun mapToRun(m: Map<String, Any?>): RunRecord {
        val run = RunEntity(
            uuid = m.str("uuid"),
            startedAt = m.long("startedAt"),
            endedAt = m.long("endedAt"),
            distanceMeters = m.double("distanceMeters"),
            activeMillis = m.long("activeMillis"),
            xpEarned = m.int("xpEarned"),
            paceMultiplier = m.double("paceMultiplier"),
            rejectedPoints = m.int("rejectedPoints"),
            flaggedDistanceMeters = m.double("flaggedDistanceMeters"),
            caloriesKcal = m.doubleOrNull("caloriesKcal"),
            goldEarned = m.int("goldEarned"),
            itemsFound = m.int("itemsFound"),
            steps = (m["steps"] as? Number)?.toInt(),
        )
        val route = (m["route"] as? List<*>).orEmpty().filterIsInstance<String>().map { PolylineCodec.decode(it) }
        val splits = (m["splits"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapIndexed { i, s ->
            Split(i, (s["distanceMeters"] as? Number)?.toDouble() ?: 0.0, (s["durationMillis"] as? Number)?.toLong() ?: 0L)
        }
        return RunRecord(run, route, splits)
    }

    fun itemToMap(i: ItemEntity): Map<String, Any?> = mapOf(
        "uuid" to i.uuid,
        "templateId" to i.templateId,
        "rarity" to i.rarity,
        "level" to i.level,
        "strength" to i.strength,
        "endurance" to i.endurance,
        "agility" to i.agility,
        "willpower" to i.willpower,
        "enhanceLevel" to i.enhanceLevel,
        "equipped" to i.equipped,
        "acquiredAt" to i.acquiredAt,
        "sourceRunUuid" to i.sourceRunUuid,
    )

    fun mapToItem(m: Map<String, Any?>): ItemEntity = ItemEntity(
        uuid = m.str("uuid"),
        templateId = m.str("templateId"),
        rarity = m.str("rarity"),
        level = m.int("level"),
        strength = m.int("strength"),
        endurance = m.int("endurance"),
        agility = m.int("agility"),
        willpower = m.int("willpower"),
        enhanceLevel = m.int("enhanceLevel"),
        equipped = m["equipped"] as? Boolean ?: false,
        acquiredAt = m.long("acquiredAt"),
        sourceRunUuid = m["sourceRunUuid"] as? String,
    )

    fun characterToMap(c: CharacterEntity): Map<String, Any?> = mapOf(
        "name" to c.name,
        "totalXp" to c.totalXp,
        "gold" to c.gold,
        "createdAt" to c.createdAt,
        "heightCm" to c.heightCm,
        "weightKg" to c.weightKg,
        "birthYear" to c.birthYear,
        "sex" to c.sex,
    )

    fun mapToCharacter(m: Map<String, Any?>): CharacterEntity = CharacterEntity(
        name = m["name"] as? String ?: "러너",
        totalXp = m.long("totalXp"),
        gold = m.long("gold"),
        createdAt = m.long("createdAt"),
        heightCm = m.doubleOrNull("heightCm"),
        weightKg = m.doubleOrNull("weightKg"),
        birthYear = (m["birthYear"] as? Number)?.toInt(),
        sex = m["sex"] as? String,
    )

    fun questDocId(q: QuestCompletionEntity) = "${q.questId}_${q.periodKey}"

    fun questToMap(q: QuestCompletionEntity): Map<String, Any?> = mapOf(
        "questId" to q.questId,
        "periodKey" to q.periodKey,
        "completedAt" to q.completedAt,
        "rewardXp" to q.rewardXp,
    )

    fun mapToQuest(m: Map<String, Any?>) = QuestCompletionEntity(
        questId = m.str("questId"),
        periodKey = m.str("periodKey"),
        completedAt = m.long("completedAt"),
        rewardXp = m.int("rewardXp"),
    )

    fun achievementToMap(a: AchievementEntity): Map<String, Any?> = mapOf("id" to a.id, "unlockedAt" to a.unlockedAt)

    fun mapToAchievement(m: Map<String, Any?>) = AchievementEntity(id = m.str("id"), unlockedAt = m.long("unlockedAt"))

    private fun Map<String, Any?>.str(key: String): String = this[key] as? String ?: ""
    private fun Map<String, Any?>.long(key: String): Long = (this[key] as? Number)?.toLong() ?: 0L
    private fun Map<String, Any?>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0
    private fun Map<String, Any?>.double(key: String): Double = (this[key] as? Number)?.toDouble() ?: 0.0
    private fun Map<String, Any?>.doubleOrNull(key: String): Double? = (this[key] as? Number)?.toDouble()
}
