package com.runquest.app.data.sync

import com.runquest.app.data.db.CharacterEntity
import com.runquest.app.data.db.RunEntity
import com.runquest.app.data.settings.Settings
import com.runquest.app.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrivacyTest {
    private val run = RunEntity(uuid = "u", startedAt = 0, endedAt = 1, distanceMeters = 10.0, activeMillis = 1, xpEarned = 0,
        paceMultiplier = 1.0, rejectedPoints = 0, flaggedDistanceMeters = 0.0)

    @Test
    fun routeIsOmittedWhenUploadIsOff() {
        val record = RunRecord(run, listOf(listOf(LatLng(37.5, 127.0), LatLng(37.6, 127.1))))
        assertTrue(FirestoreMappers.runToMap(record).containsKey("route"))
        val withoutRoute = FirestoreMappers.runToMap(record, includeRoute = false)
        assertFalse(withoutRoute.containsKey("route"))
        assertEquals(10.0, withoutRoute["distanceMeters"])
        assertTrue(FirestoreMappers.mapToRun(withoutRoute).segments.isEmpty())
    }

    @Test
    fun bodyInfoIsClearedWhenUploadIsOff() {
        val c = CharacterEntity(name = "러너", totalXp = 10, createdAt = 1, heightCm = 170.0, weightKg = 60.0, birthYear = 2000, sex = "MALE")
        val map = FirestoreMappers.characterToMap(c, includeBody = false)
        assertTrue(map.containsKey("weightKg")) // null 로 덮어써서 클라우드 값을 지운다
        assertNull(map["weightKg"])
        assertNull(map["sex"])
        assertEquals(10L, map["totalXp"])
    }

    @Test
    fun downloadedCharacterWithoutBodyInfoKeepsLocalBodyInfo() {
        val local = CharacterEntity(name = "a", totalXp = 1, createdAt = 1, heightCm = 170.0, weightKg = 60.0, birthYear = 2000, sex = "MALE")
        val cloud = CharacterEntity(name = "a", totalXp = 99, createdAt = 1)
        val merged = FirestoreMappers.mergeBodyInfo(cloud, local)
        assertEquals(99L, merged.totalXp)
        assertEquals(60.0, merged.weightKg!!, 0.0)
        // 클라우드에 신체 정보가 있으면 클라우드 값을 쓴다
        val cloudWithBody = cloud.copy(heightCm = 180.0, weightKg = 75.0, birthYear = 1999, sex = "FEMALE")
        assertEquals(75.0, FirestoreMappers.mergeBodyInfo(cloudWithBody, local).weightKg!!, 0.0)
    }

    @Test
    fun privacyRoundTripAndPartialMaps() {
        val s = Settings(uploadRoutes = false, uploadBodyInfo = true, joinLeaderboard = false)
        assertEquals(s, FirestoreMappers.applyPrivacy(Settings(), FirestoreMappers.privacyToMap(s)))
        assertEquals(Settings(), FirestoreMappers.applyPrivacy(Settings(), null))
        assertEquals(Settings(joinLeaderboard = false), FirestoreMappers.applyPrivacy(Settings(), mapOf("joinLeaderboard" to false)))
    }

    @Test
    fun inAppPrivacyPolicyMatchesRepositoryDocument() {
        // 단위 테스트의 작업 폴더는 app 모듈
        val repoDoc = File("../PRIVACY.md").readText()
        val appDoc = File("src/main/res/raw/privacy_policy.md").readText()
        assertEquals("앱 안 처리방침(res/raw/privacy_policy.md)과 PRIVACY.md 내용이 다릅니다", repoDoc, appDoc)
    }
}
