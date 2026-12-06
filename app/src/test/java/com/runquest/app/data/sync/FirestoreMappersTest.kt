package com.runquest.app.data.sync

import com.runquest.app.data.db.AchievementEntity
import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.EggEntity
import com.runquest.app.data.db.PetEntity
import com.runquest.app.data.db.HeroEntity
import com.runquest.app.data.db.ItemEntity
import com.runquest.app.data.db.QuestCompletionEntity
import com.runquest.app.data.db.RunEntity
import com.runquest.app.domain.Split
import com.runquest.app.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FirestoreMappersTest {

    @Test
    fun `러닝 문서 왕복 - 경로는 구간별 폴리라인`() {
        val run = RunEntity(
            id = 42, uuid = "run-uuid", startedAt = 1_000, endedAt = 2_000, distanceMeters = 3_210.5,
            activeMillis = 1_200_000, xpEarned = 417, paceMultiplier = 1.3, rejectedPoints = 3,
            flaggedDistanceMeters = 45.0, caloriesKcal = 210.4, goldEarned = 35, itemsFound = 2, steps = 3_400,
            dungeonDamage = 1_234, dungeonRefPower = 580, dungeonGates = 3,
        )
        val splits = listOf(Split(0, 1000.0, 372_000), Split(1, 1000.0, 365_000), Split(2, 1210.5, 463_000))
        val segments = listOf(
            listOf(LatLng(37.5, 127.0), LatLng(37.5001, 127.0002)),
            listOf(LatLng(37.51, 127.01)),
        )
        val map = FirestoreMappers.runToMap(RunRecord(run, segments, splits))
        assertEquals(2, (map["route"] as List<*>).size)

        // Firestore 는 정수를 Long 으로 돌려준다
        val fromFirestore = map.mapValues { (_, v) -> if (v is Int) v.toLong() else v }
        // 구간 목록 안의 숫자도 Firestore 는 Long/Double 로 돌려준다 (그대로 두어도 Number 로 읽음)
        val back = FirestoreMappers.mapToRun(fromFirestore)
        assertEquals(run.copy(id = 0), back.run)
        assertEquals(segments.size, back.segments.size)
        assertEquals(37.5001, back.segments[0][1].latitude, 1e-9)
        assertEquals(splits, back.splits)
    }

    @Test
    fun `칼로리가 없는 러닝은 null 유지`() {
        val run = RunEntity(uuid = "u", startedAt = 0, endedAt = 0, distanceMeters = 0.0, activeMillis = 0, xpEarned = 0,
            paceMultiplier = 1.0, rejectedPoints = 0, flaggedDistanceMeters = 0.0, caloriesKcal = null)
        assertNull(FirestoreMappers.mapToRun(FirestoreMappers.runToMap(RunRecord(run, emptyList()))).run.caloriesKcal)
    }

    @Test
    fun `아이템 문서 왕복 - 로컬 id 대신 러닝 uuid 로 연결`() {
        val item = ItemEntity(
            id = 7, uuid = "item-uuid", templateId = "gloves", rarity = "RARE", level = 3,
            strength = 4, endurance = 0, agility = 4, willpower = 0, intelligence = 2, enhanceLevel = 2, equipped = true,
            acquiredAt = 99, sourceRunId = 42, sourceRunUuid = "run-uuid", heroId = 3, affix = "STRENGTH+INTELLIGENCE", locked = true, extraStat = "AGILITY", extraValue = 7,
        )
        // 기기마다 다른 캐릭터 id 대신 캐릭터 uuid 로 연결한다
        val back = FirestoreMappers.mapToItem(FirestoreMappers.itemToMap(item, heroUuid = "hero-uuid"))
        assertEquals(ItemRecord(item.copy(id = 0, sourceRunId = null, heroId = null), "hero-uuid"), back)
    }

    @Test
    fun `캐릭터 문서 왕복`() {
        val c = CharacterEntity(name = "질주왕", totalXp = 1234, createdAt = 5, heightCm = 172.5, weightKg = 64.0,
            birthYear = 2001, sex = "FEMALE", gold = 880)
        assertEquals(c, FirestoreMappers.mapToCharacter(FirestoreMappers.characterToMap(c)))
        // 신체 정보가 없는 캐릭터
        val bare = CharacterEntity(name = "러너", totalXp = 0, createdAt = 1)
        assertEquals(bare, FirestoreMappers.mapToCharacter(FirestoreMappers.characterToMap(bare)))
        assertEquals("hero-1", FirestoreMappers.characterToMap(bare, activeHeroUuid = "hero-1")["activeHeroUuid"])
        // 캐릭터(직업·외형·경험치·골드)
        val hero = HeroEntity(id = 9, uuid = "hero-1", name = "바람", characterClass = "MAGE", skin = 3, face = 2, hairStyle = 4,
            hairColor = 6, outfit = 1, totalXp = 777, gold = 55, createdAt = 10, lastPlayedAt = 20, stones = 4)
        assertEquals(hero.copy(id = 0), FirestoreMappers.mapToHero(FirestoreMappers.heroToMap(hero)))
    }

    @Test
    fun `펫·알 문서 왕복 - 캐릭터 uuid 로 연결`() {
        val pet = PetEntity(
            id = 4, uuid = "pet-uuid", heroId = 3, species = "MOSS_TURTLE", rarity = "LEGENDARY", level = 12,
            enhanceLevel = 6, companion = true, acquiredAt = 77,
        )
        assertEquals(PetRecord(pet.copy(id = 0, heroId = null), "hero-uuid"), FirestoreMappers.mapToPet(FirestoreMappers.petToMap(pet, "hero-uuid")))
        val egg = EggEntity(id = 5, uuid = "egg-uuid", heroId = 3, rarity = "EPIC", progressMeters = 4_321.5, acquiredAt = 78)
        assertEquals(EggRecord(egg.copy(id = 0, heroId = null), "hero-uuid"), FirestoreMappers.mapToEgg(FirestoreMappers.eggToMap(egg, "hero-uuid")))
        // 빠진 값은 기본값, uuid 가 없으면 새로 만든다
        val sparse = FirestoreMappers.mapToPet(mapOf("uuid" to "p", "level" to 0L))
        assertEquals("CLOUD_RABBIT", sparse.pet.species)
        assertEquals(1, sparse.pet.level)
        assertTrue(FirestoreMappers.mapToEgg(emptyMap()).egg.uuid.isNotEmpty())
    }

    @Test
    fun `퀘스트·업적 문서 왕복`() {
        val q = QuestCompletionEntity("daily_warmup", "D2026-11-23", 10, 30)
        assertEquals("daily_warmup_D2026-11-23", FirestoreMappers.questDocId(q))
        assertEquals(q, FirestoreMappers.mapToQuest(FirestoreMappers.questToMap(q)))
        val a = AchievementEntity("first_run", 11)
        assertEquals(a, FirestoreMappers.mapToAchievement(FirestoreMappers.achievementToMap(a)))
    }
}
