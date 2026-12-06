package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/** 거점 방문 판정·보상·체크포인트 */
class StopsTest {

    private val metersPerDegLat = 111_195.0

    private fun north(meters: Double, t: Long, mock: Boolean = false) =
        LocationSample(37.0 + meters / metersPerDegLat, 127.0, t, 5f, isMock = mock)

    /** 출발점에서 북쪽 [meters] m, 동쪽 [eastMeters] m 지점의 거점 */
    private fun stop(id: String, meters: Double, eastMeters: Double = 0.0, name: String = "시립도서관", radius: Double = 40.0) =
        StopPoint(
            id, name, StopKind.LIBRARY,
            latitude = 37.0 + meters / metersPerDegLat,
            longitude = 127.0 + eastMeters / (metersPerDegLat * Math.cos(Math.toRadians(37.0))),
            radiusMeters = radius,
        )

    private val fixedReward = StopRewardRoller { StopReward(gold = 30, egg = Rarity.RARE) }

    private fun session(roller: StopRewardRoller = fixedReward, filter: FilterConfig = FilterConfig.RAW) =
        TrackingSession(filter, stopRewardRoller = roller)

    /** [fromSec]~[toSec] 초 동안 1초마다 [mps] 로 북쪽(음수면 남쪽)으로 달린다 */
    private fun TrackingSession.runFor(fromSec: Int, toSec: Int, mps: Double, startMeters: Double = 0.0, stepsPerSec: Int? = null, stepBase: Long = 0, mock: Boolean = false) {
        for (sec in fromSec..toSec) {
            val t = sec * 1000L
            onLocation(north(startMeters + (sec - fromSec) * mps, t, mock))
            stepsPerSec?.let { onSteps(stepBase + sec.toLong() * it) }
            tick(t)
        }
    }

    @Test
    fun `거점 반경 안을 지나가면 골드와 알을 받고 한 러닝에 한 번만 받는다`() {
        val levels = mutableListOf<Int>()
        val s = session(StopRewardRoller { level -> levels += level; StopReward(30, Rarity.RARE) })
        s.setStops(listOf(stop("node/1", 100.0)), visitedToday = emptySet())
        s.start(0, 0, level = 4)
        s.runFor(0, 75, mps = 4.0) // 0 → 300 m
        s.runFor(76, 150, mps = -4.0, startMeters = 300.0) // 다시 출발점 쪽으로 (거점을 또 지난다)

        val state = s.snapshot()
        assertEquals(listOf(4), levels)
        assertEquals(1, state.stopVisits.size)
        val visit = state.stopVisits.single()
        assertEquals("node/1", visit.stopId)
        assertEquals("시립도서관", visit.name)
        assertEquals(StopKind.LIBRARY, visit.kind)
        assertEquals(30, visit.gold)
        assertEquals(Rarity.RARE, visit.egg)
        assertEquals(62.0, visit.atDistanceMeters, 4.0) // 반경 40 m 에 처음 들어온 지점 (60~64 m)
        assertEquals(listOf(Drop.Gold(30), Drop.Egg(Rarity.RARE)), state.drops)
        assertTrue("거점 보상은 드롭 배너에 다시 띄우지 않는다", state.nonStopDrops.isEmpty())
        assertEquals(30, state.goldCollected)
        assertEquals(1, state.eggsCollected)

        val result = s.finish(150_000, 150_000)!!
        assertEquals(state.stopVisits, result.stopVisits)
        assertEquals(state.drops, result.drops)
    }

    @Test
    fun `달리며 주운 드롭과 거점 보상을 구분한다`() {
        val s = TrackingSession(FilterConfig.RAW, lootRoller = LootRoller { Drop.Gold(5) }, stopRewardRoller = fixedReward)
        s.setStops(listOf(stop("node/1", 520.0)), emptySet())
        s.start(0, 0)
        s.runFor(0, 150, mps = 4.0) // 0 → 600 m: 500 m 드롭 뒤에 거점 (480 m 에서 반경 진입)
        val state = s.snapshot()
        assertEquals(listOf(Drop.Gold(30), Drop.Egg(Rarity.RARE), Drop.Gold(5)), state.drops)
        assertEquals(listOf<Drop>(Drop.Gold(5)), state.nonStopDrops)
    }

    @Test
    fun `반경 밖으로 지나가면 받지 않는다`() {
        val s = session()
        s.setStops(listOf(stop("node/1", 100.0, eastMeters = 60.0), stop("way/2", 150.0, eastMeters = 100.0, radius = 120.0)), emptySet())
        s.start(0, 0)
        s.runFor(0, 75, mps = 4.0)
        val visits = s.snapshot().stopVisits
        assertEquals(listOf("way/2"), visits.map { it.stopId }) // 60 m 옆 점 거점은 못 받고, 100 m 옆 큰 공원(반경 120 m)은 받는다
    }

    @Test
    fun `오늘 이미 받은 거점은 건너뛴다`() {
        val s = session()
        s.setStops(listOf(stop("node/1", 100.0), stop("node/2", 200.0)), visitedToday = setOf("node/1"))
        s.start(0, 0)
        s.runFor(0, 75, mps = 4.0)
        assertEquals(listOf("node/2"), s.snapshot().stopVisits.map { it.stopId })
    }

    @Test
    fun `일시정지 중이나 모의 위치로는 받지 않는다`() {
        val paused = session()
        paused.setStops(listOf(stop("node/1", 100.0)), emptySet())
        paused.start(0, 0)
        paused.onLocation(north(0.0, 0))
        paused.pause(1_000)
        for (sec in 2..60) paused.onLocation(north(sec * 4.0, sec * 1000L))
        assertTrue(paused.snapshot().stopVisits.isEmpty())

        val mocked = session(filter = FilterConfig())
        mocked.setStops(listOf(stop("node/1", 100.0)), emptySet())
        mocked.start(0, 0)
        mocked.runFor(0, 75, mps = 4.0, mock = true)
        assertTrue(mocked.snapshot().stopVisits.isEmpty())
        assertTrue(mocked.snapshot().drops.isEmpty())
    }

    @Test
    fun `러닝 중에 거점 목록이 들어와도 그때부터 받는다`() {
        val s = session()
        s.start(0, 0)
        s.runFor(0, 10, mps = 4.0) // 0 → 40 m
        assertTrue(s.snapshot().stopVisits.isEmpty())
        s.setStops(listOf(stop("node/1", 100.0)), emptySet())
        s.runFor(11, 40, mps = 4.0, startMeters = 44.0)
        assertEquals(1, s.snapshot().stopVisits.size)
    }

    @Test
    fun `걸음 없는 이동으로 거리가 차감되면 거점 보상도 취소되고 다시 받을 수 있다`() {
        val s = session()
        s.setStops(listOf(stop("node/1", 100.0)), emptySet())
        s.start(0, 0)
        s.onSteps(10_000) // 기준점만 (센서 있음)
        s.runFor(0, 59, mps = 4.0) // 0 → 236 m, 걸음 없음
        assertEquals(1, s.snapshot().stopVisits.size)
        s.runFor(60, 61, mps = 4.0, startMeters = 240.0) // 두 번째 30초 창이 끝나며 앞 240 m 를 뺀다
        val flagged = s.snapshot()
        assertTrue(flagged.noStepFlaggedMeters > 200)
        assertTrue(flagged.stopVisits.isEmpty())
        assertFalse(flagged.drops.any { it is Drop.Egg })

        // 걸어서 다시 거점으로 돌아가면 받는다
        s.runFor(62, 140, mps = -2.0, startMeters = 244.0, stepsPerSec = 3, stepBase = 10_000)
        assertEquals(1, s.snapshot().stopVisits.size)
    }

    @Test
    fun `강제 종료 후 복원해도 이번 러닝에 받은 거점을 기억하고, 목록을 받으면 이름이 붙는다`() {
        val s = session()
        s.setStops(listOf(stop("node/1", 100.0)), emptySet())
        s.start(0, 0)
        s.runFor(0, 50, mps = 4.0) // 0 → 200 m
        val cp = s.checkpoint(50_000)!!
        val restoredLoot = CheckpointCodec.decodeLoot(CheckpointCodec.encodeLoot(cp.loot))
        assertEquals(cp.loot, restoredLoot)

        val again = session()
        again.restore(cp.copy(loot = restoredLoot))
        assertEquals("거점", again.snapshot().stopVisits.single().name) // 거점 목록을 받기 전
        again.setStops(listOf(stop("node/1", 100.0)), emptySet())
        assertEquals("시립도서관", again.snapshot().stopVisits.single().name)
        again.resume(60_000)
        again.runFor(60, 110, mps = -4.0, startMeters = 200.0) // 같은 거점을 다시 지나도
        assertEquals(1, again.snapshot().stopVisits.size)
    }

    @Test
    fun `체크포인트 문자열 - 거점 ID 와 알, 예전 형식`() {
        val loot = listOf(
            LootRecord(Drop.Gold(20), 500.0),
            LootRecord(Drop.Gold(32), 1234.5, "node/42"),
            LootRecord(Drop.Egg(Rarity.EPIC), 1234.5, "node/42"),
        )
        val text = CheckpointCodec.encodeLoot(loot)
        assertEquals("G|20|500.0;G|32|1234.5|node/42;E|EPIC|1234.5|node/42", text)
        assertEquals(loot, CheckpointCodec.decodeLoot(text))
        // v0.6 이하 체크포인트
        assertEquals(listOf(LootRecord(Drop.Gold(20), 500.0)), CheckpointCodec.decodeLoot("G|20|500.0"))
    }

    @Test
    fun `거점 보상 - 골드 20~40 x 레벨 보정 확정, 알은 20 퍼센트`() {
        val roller = RandomStopRewardRoller(Random(5))
        val n = 20_000
        val rewards = (1..n).map { roller.roll(level = 11) } // ×2.0
        assertTrue(rewards.all { it.gold in 40..80 })
        val eggRate = rewards.count { it.egg != null } / n.toDouble()
        assertEquals(StopConfig.EGG_CHANCE, eggRate, 0.01)
        assertEquals(40, LootConfig.levelScaled(20, 11))
        assertEquals(20, LootConfig.levelScaled(20, 0))
    }

    @Test
    fun `면 거점 반경은 짧은 변의 절반을 40~120 m 로 자른다`() {
        assertEquals(40.0, StopConfig.areaRadius(30.0, 500.0), 0.0)
        assertEquals(75.0, StopConfig.areaRadius(150.0, 400.0), 0.0)
        assertEquals(120.0, StopConfig.areaRadius(900.0, 600.0), 0.0)
        val p = stop("node/9", 0.0)
        assertTrue(p.contains(LatLng(p.latitude + 39.0 / metersPerDegLat, p.longitude)))
        assertFalse(p.contains(LatLng(p.latitude + 41.0 / metersPerDegLat, p.longitude)))
    }

    @Test
    fun `하루 키는 현지 날짜, 음성 안내 문구`() {
        val zone = ZoneId.of("Asia/Seoul")
        assertEquals("2026-12-06", StopDay.key(Instant.parse("2026-12-05T15:30:00Z"), zone)) // 서울 00:30
        assertEquals("2026-12-05", StopDay.key(Instant.parse("2026-12-05T14:59:00Z"), zone))
        val visit = StopVisit("node/1", "시립도서관", StopKind.LIBRARY, 32, Rarity.RARE, 100.0)
        assertEquals("거점, 시립도서관. 골드 32. 희귀 알을 얻었어요!", VoiceScript.stopVisit(visit))
        assertEquals("거점, 시립도서관. 골드 32.", VoiceScript.stopVisit(visit.copy(egg = null)))
    }
}
