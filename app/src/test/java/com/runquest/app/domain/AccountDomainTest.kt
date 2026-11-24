package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.RunSummary
import com.runquest.app.domain.social.FriendCode
import com.runquest.app.domain.social.Leaderboard
import com.runquest.app.domain.social.LeaderboardEntry
import com.runquest.app.domain.sync.DataSummary
import com.runquest.app.domain.sync.SyncAction
import com.runquest.app.domain.sync.SyncDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

class AccountDomainTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun at(d: Int, h: Int = 8) = LocalDateTime.of(2026, 11, d, h, 0).atZone(zone).toInstant()

    @Test
    fun `폴리라인 - 구글 공식 예제`() {
        val points = listOf(LatLng(38.5, -120.2), LatLng(40.7, -120.95), LatLng(43.252, -126.453))
        assertEquals("_p~iF~ps|U_ulLnnqC_mqNvxq`@", PolylineCodec.encode(points))
        val decoded = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@")
        assertEquals(3, decoded.size)
        decoded.zip(points).forEach { (a, b) ->
            assertEquals(b.latitude, a.latitude, 1e-9)
            assertEquals(b.longitude, a.longitude, 1e-9)
        }
    }

    @Test
    fun `폴리라인 - 왕복 변환은 1e-5 정밀도 이내`() {
        val random = Random(5)
        val points = List(500) { LatLng(37.5 + random.nextDouble() * 0.01, 127.0 + random.nextDouble() * 0.01) }
        val decoded = PolylineCodec.decode(PolylineCodec.encode(points))
        assertEquals(points.size, decoded.size)
        decoded.zip(points).forEach { (a, b) ->
            assertEquals(b.latitude, a.latitude, 0.6e-5)
            assertEquals(b.longitude, a.longitude, 0.6e-5)
        }
        assertEquals("", PolylineCodec.encode(emptyList()))
        assertTrue(PolylineCodec.decode("").isEmpty())
    }

    @Test
    fun `첫 로그인 동기화 결정`() {
        val empty = DataSummary()
        val some = DataSummary(totalXp = 300, level = 3, runCount = 2, totalDistanceMeters = 3000.0, itemCount = 1)
        assertEquals(SyncAction.NOTHING, SyncDecision.decide(empty, null))
        assertEquals(SyncAction.NOTHING, SyncDecision.decide(empty, empty))
        assertEquals(SyncAction.UPLOAD_LOCAL, SyncDecision.decide(some, null))
        assertEquals(SyncAction.DOWNLOAD_CLOUD, SyncDecision.decide(empty, some))
        assertEquals(SyncAction.ASK_USER, SyncDecision.decide(some, some))
        // 아이템만 있어도 데이터가 있는 것으로 본다
        assertFalse(DataSummary(itemCount = 1).isEmpty)
    }

    @Test
    fun `친구 코드 생성과 검증`() {
        val random = Random(9)
        repeat(1_000) {
            val code = FriendCode.generate(random)
            assertEquals(6, code.length)
            assertTrue(FriendCode.isValid(code))
            assertFalse(code.any { it in "IO01" })
        }
        assertEquals("ABC234", FriendCode.normalize(" abc-234 "))
        assertFalse(FriendCode.isValid("ABC23"))
        assertFalse(FriendCode.isValid("ABCD10")) // 1, 0 사용 안 함
    }

    @Test
    fun `주간 랭킹 합계 - 월요일부터 집계`() {
        val runs = listOf(
            RunSummary(1, at(22).toEpochMilli(), 0, 5_000.0, 1, 0), // 지난 주 일요일
            RunSummary(2, at(23).toEpochMilli(), 0, 3_000.0, 1, 0),
            RunSummary(3, at(25).toEpochMilli(), 0, 2_500.0, 1, 0),
        )
        val totals = Leaderboard.weeklyTotals(runs, at(26), zone)
        assertEquals(5_500.0, totals.distanceMeters, 0.0)
        assertEquals(2, totals.runCount)
        assertEquals("W2026-48", Leaderboard.weekKey(at(26), zone))
    }

    @Test
    fun `순위 - 거리 내림차순, 동점은 같은 순위`() {
        val ranked = Leaderboard.rank(
            listOf(
                LeaderboardEntry("a", "A", 1, 3_000.0, 1, updatedAt = 5),
                LeaderboardEntry("b", "B", 1, 9_000.0, 2, updatedAt = 1),
                LeaderboardEntry("c", "C", 1, 3_000.0, 1, updatedAt = 2),
                LeaderboardEntry("d", "D", 1, 1_000.0, 1, updatedAt = 3),
                LeaderboardEntry("b", "B", 1, 9_000.0, 2, updatedAt = 1), // 중복 제거
            ),
        )
        assertEquals(listOf("b", "c", "a", "d"), ranked.map { it.entry.uid })
        assertEquals(listOf(1, 2, 2, 4), ranked.map { it.rank })
    }
}
