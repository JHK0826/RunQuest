package com.runquest.app.data.sync

import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.EggEntity
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.db.RunEntity
import com.runquest.app.data.settings.Settings
import com.runquest.app.domain.PetSpecies
import com.runquest.app.domain.PolylineCodec
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.Split

/**
 * Room 엔티티 ↔ Firestore 문서(Map) 변환.
 * Firebase 타입에 의존하지 않는 순수 함수라 JVM 단위 테스트로 검증한다.
 * Firestore 는 정수를 Long, 실수를 Double 로 돌려주므로 읽을 때 Number 로 받아 변환한다.
 */
object FirestoreMappers {

    /** @param includeRoute false 면 경로 좌표를 빼고 올린다 (개인정보 설정 "경로를 클라우드에 저장" 꺼짐) */
    fun runToMap(record: RunRecord, includeRoute: Boolean = true): Map<String, Any?> = with(record.run) {
        val map = mutableMapOf<String, Any?>(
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
            "heroUuid" to record.heroUuid,
            "dungeonDamage" to dungeonDamage,
            "dungeonRefPower" to dungeonRefPower,
            "dungeonGates" to dungeonGates,
        )
        if (!includeRoute) map.remove("route")
        map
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
            dungeonDamage = m.int("dungeonDamage"),
            dungeonRefPower = m.int("dungeonRefPower"),
            dungeonGates = m.int("dungeonGates"),
        )
        val route = (m["route"] as? List<*>).orEmpty().filterIsInstance<String>().map { PolylineCodec.decode(it) }
        val splits = (m["splits"] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>().mapIndexed { i, s ->
            Split(i, (s["distanceMeters"] as? Number)?.toDouble() ?: 0.0, (s["durationMillis"] as? Number)?.toLong() ?: 0L)
        }
        return RunRecord(run, route, splits, m["heroUuid"] as? String)
    }

    fun itemToMap(i: ItemEntity, heroUuid: String?): Map<String, Any?> = mapOf(
        "heroUuid" to heroUuid,
        "intelligence" to i.intelligence,
        "affix" to i.affix,
        "locked" to i.locked,
        "extraStat" to i.extraStat,
        "extraValue" to i.extraValue,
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

    fun mapToItem(m: Map<String, Any?>): ItemRecord = ItemRecord(mapToItemEntity(m), m["heroUuid"] as? String)

    private fun mapToItemEntity(m: Map<String, Any?>): ItemEntity = ItemEntity(
        uuid = m.str("uuid"),
        templateId = m.str("templateId"),
        rarity = m.str("rarity"),
        level = m.int("level"),
        strength = m.int("strength"),
        endurance = m.int("endurance"),
        agility = m.int("agility"),
        willpower = m.int("willpower"),
        intelligence = m.int("intelligence"),
        affix = m["affix"] as? String,
        locked = m["locked"] as? Boolean ?: false,
        extraStat = m["extraStat"] as? String,
        extraValue = m.int("extraValue"),
        enhanceLevel = m.int("enhanceLevel"),
        equipped = m["equipped"] as? Boolean ?: false,
        acquiredAt = m.long("acquiredAt"),
        sourceRunUuid = m["sourceRunUuid"] as? String,
    )

    /**
     * @param includeBody false 면 신체 정보(키·몸무게·출생 연도·성별)를 null 로 올려 클라우드에서 지운다
     *   (개인정보 설정 "신체 정보를 클라우드에 저장" 꺼짐).
     */
    fun characterToMap(c: CharacterEntity, includeBody: Boolean = true, activeHeroUuid: String? = null): Map<String, Any?> = mapOf(
        "activeHeroUuid" to activeHeroUuid,
        "name" to c.name,
        "totalXp" to c.totalXp,
        "gold" to c.gold,
        "createdAt" to c.createdAt,
        "heightCm" to c.heightCm.takeIf { includeBody },
        "weightKg" to c.weightKg.takeIf { includeBody },
        "birthYear" to c.birthYear.takeIf { includeBody },
        "sex" to c.sex.takeIf { includeBody },
    )

    /** 클라우드 데이터에 신체 정보가 없을 때, 기기에 있는 신체 정보를 지우지 않고 유지한다. */
    fun mergeBodyInfo(fromCloud: CharacterEntity, local: CharacterEntity?): CharacterEntity =
        if (fromCloud.toProfile() == null && local?.toProfile() != null) {
            fromCloud.copy(heightCm = local.heightCm, weightKg = local.weightKg, birthYear = local.birthYear, sex = local.sex)
        } else {
            fromCloud
        }

    /** 신체 정보 수집에 동의하지 않은 기기에는 클라우드의 신체 정보를 내려받지 않는다. */
    fun withoutBodyInfo(c: CharacterEntity): CharacterEntity = c.copy(heightCm = null, weightKg = null, birthYear = null, sex = null)

    fun privacyToMap(s: Settings): Map<String, Any?> = mapOf(
        "uploadRoutes" to s.uploadRoutes,
        "uploadBodyInfo" to s.uploadBodyInfo,
        "joinLeaderboard" to s.joinLeaderboard,
        // 동의 기록 (확인용으로만 올리고, 내려받을 때 기기 값을 덮어쓰지 않는다: 동의는 기기마다 받는다)
        "consentVersion" to s.consent.version,
        "consentAt" to s.consent.agreedAt,
        "bodyInfoConsent" to s.consent.bodyInfo,
    )

    /** 클라우드에 저장된 개인정보 설정을 기기 설정에 덮어쓴다. 없는 항목은 그대로 둔다. */
    fun applyPrivacy(s: Settings, m: Map<*, *>?): Settings {
        if (m == null) return s
        return s.copy(
            uploadRoutes = m["uploadRoutes"] as? Boolean ?: s.uploadRoutes,
            uploadBodyInfo = m["uploadBodyInfo"] as? Boolean ?: s.uploadBodyInfo,
            joinLeaderboard = m["joinLeaderboard"] as? Boolean ?: s.joinLeaderboard,
        )
    }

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

    fun heroToMap(h: HeroEntity): Map<String, Any?> = mapOf(
        "uuid" to h.uuid,
        "name" to h.name,
        "characterClass" to h.characterClass,
        "skin" to h.skin,
        "face" to h.face,
        "hairStyle" to h.hairStyle,
        "hairColor" to h.hairColor,
        "outfit" to h.outfit,
        "totalXp" to h.totalXp,
        "gold" to h.gold,
        "createdAt" to h.createdAt,
        "lastPlayedAt" to h.lastPlayedAt,
        "stones" to h.stones,
    )

    fun mapToHero(m: Map<String, Any?>): HeroEntity = HeroEntity(
        uuid = m.str("uuid"),
        name = m["name"] as? String ?: "러너",
        characterClass = m["characterClass"] as? String ?: "WARRIOR",
        skin = m.int("skin"),
        face = m.int("face"),
        hairStyle = m.int("hairStyle"),
        hairColor = m.int("hairColor"),
        outfit = m.int("outfit"),
        totalXp = m.long("totalXp"),
        gold = m.long("gold"),
        createdAt = m.long("createdAt"),
        lastPlayedAt = m.long("lastPlayedAt"),
        stones = m.int("stones"),
    )

    fun petToMap(p: PetEntity, heroUuid: String?): Map<String, Any?> = mapOf(
        "uuid" to p.uuid,
        "heroUuid" to heroUuid,
        "species" to p.species,
        "rarity" to p.rarity,
        "level" to p.level,
        "enhanceLevel" to p.enhanceLevel,
        "companion" to p.companion,
        "acquiredAt" to p.acquiredAt,
    )

    fun mapToPet(m: Map<String, Any?>): PetRecord = PetRecord(
        PetEntity(
            uuid = m.uuid(),
            species = m["species"] as? String ?: PetSpecies.CLOUD_RABBIT.name,
            rarity = m["rarity"] as? String ?: Rarity.COMMON.name,
            level = m.int("level").coerceAtLeast(1),
            enhanceLevel = m.int("enhanceLevel"),
            companion = m["companion"] as? Boolean ?: false,
            acquiredAt = m.long("acquiredAt"),
        ),
        m["heroUuid"] as? String,
    )

    fun eggToMap(e: EggEntity, heroUuid: String?): Map<String, Any?> = mapOf(
        "uuid" to e.uuid,
        "heroUuid" to heroUuid,
        "rarity" to e.rarity,
        "progressMeters" to e.progressMeters,
        "acquiredAt" to e.acquiredAt,
    )

    fun mapToEgg(m: Map<String, Any?>): EggRecord = EggRecord(
        EggEntity(
            uuid = m.uuid(),
            rarity = m["rarity"] as? String ?: Rarity.COMMON.name,
            progressMeters = m.double("progressMeters"),
            acquiredAt = m.long("acquiredAt"),
        ),
        m["heroUuid"] as? String,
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

    /** 문서의 uuid. 비어 있으면 새로 만든다 (uuid 는 기기 DB 에서 고유해야 한다). */
    private fun Map<String, Any?>.uuid(): String = (this["uuid"] as? String).orEmpty().ifEmpty { java.util.UUID.randomUUID().toString() }
    private fun Map<String, Any?>.long(key: String): Long = (this[key] as? Number)?.toLong() ?: 0L
    private fun Map<String, Any?>.int(key: String): Int = (this[key] as? Number)?.toInt() ?: 0
    private fun Map<String, Any?>.double(key: String): Double = (this[key] as? Number)?.toDouble() ?: 0.0
    private fun Map<String, Any?>.doubleOrNull(key: String): Double? = (this[key] as? Number)?.toDouble()
}
