package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import com.runquest.app.domain.model.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 구간 기록, 자동 일시정지, 걸음 검사, 체크포인트, 음성 문구 */
class TrackingFeaturesTest {

    private fun north(meters: Double, t: Long, acc: Float = 5f, speed: Float? = null) =
        LocationSample(37.0 + meters / 111_195.0, 127.0, t, acc, speed)

    /** [fromSec]~[toSec] 초 동안 1초마다 [mps] 속도로 북쪽으로 달리며 tick 한다. 시작 위치는 [startMeters]. */
    private fun TrackingSession.runFor(fromSec: Int, toSec: Int, mps: Double, startMeters: Double = 0.0, stepsPerSec: Int? = null, stepBase: Long = 0) {
        for (sec in fromSec..toSec) {
            val t = sec * 1000L
            onLocation(north(startMeters + (sec - fromSec) * mps, t))
            stepsPerSec?.let { onSteps(stepBase + sec.toLong() * it) }
            tick(t)
        }
    }

    @Test
    fun `1km 구간 시간은 경계 지점을 보간해 계산하고 종료 시 부분 구간을 더한다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        // 3 m/s, 10초마다 30m
        for (i in 0..84) {
            s.onLocation(north(i * 30.0, i * 10_000L))
            s.tick(i * 10_000L)
        }
        val state = s.snapshot()
        assertEquals(2, state.splits.size)
        assertEquals(333_333.0, state.splits[0].durationMillis.toDouble(), 1_500.0)
        assertEquals(333_333.0, state.splits[1].durationMillis.toDouble(), 1_500.0)

        val result = s.finish(840_000, 840_000)!!
        assertEquals(3, result.splits.size)
        val last = result.splits.last()
        assertEquals(2, last.index)
        assertEquals(result.distanceMeters - 2_000.0, last.distanceMeters, 1e-6)
        assertEquals(result.activeMillis, result.splits.sumOf { it.durationMillis })
    }

    @Test
    fun `멈추면 자동 일시정지하고 기다린 시간은 운동 시간에서 뺀다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.runFor(0, 100, mps = 4.0) // 400m
        // 30초 동안 제자리 (0.5m 흔들림)
        for (sec in 101..130) {
            s.onLocation(north(400.0 + (sec % 2) * 0.5, sec * 1000L))
            s.tick(sec * 1000L)
        }
        val paused = s.snapshot()
        assertEquals(TrackingStatus.PAUSED, paused.status)
        assertTrue(paused.autoPaused)
        assertEquals(100_000, paused.activeMillis) // 마지막으로 움직인 100초 시점으로 거슬러 올라감

        // GPS 흔들림(2m)으로는 재개하지 않는다
        s.onLocation(north(402.0, 140_000))
        assertEquals(TrackingStatus.PAUSED, s.snapshot().status)

        // 2초 동안 10m 더 가서 12m 이동하면 자동 재개하고 그 거리도 인정한다
        s.onLocation(north(412.0, 142_000))
        s.tick(143_000)
        val resumed = s.snapshot()
        assertEquals(TrackingStatus.RUNNING, resumed.status)
        assertFalse(resumed.autoPaused)
        assertEquals(412.0, resumed.distanceMeters, 0.5)
        assertEquals(103_000, resumed.activeMillis) // 직전의 정확한 좌표(140초)부터 다시 센다
        assertEquals(1, resumed.segments.size) // 자동 일시정지는 경로를 잇는다
    }

    @Test
    fun `GPS 신호가 끊긴 동안 계속 달리면 일시정지하지 않고 그 시간도 운동 시간으로 센다`() {
        // 결함 11 재현: 6'35"/km 로 1,500초 달리며 2분씩 세 번 신호가 약해진다(정확도 ±735m 좌표는 버림).
        // v0.6.1 은 끊길 때마다 자동 일시정지해 운동 시간이 1,137초로 줄고 구간이 4'35"로 계산됐다.
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        val mps = 1000.0 / 395.0
        for (sec in 1..1500) {
            val t = sec * 1000L
            val outage = sec in 200..320 || sec in 600..720 || sec in 900..1020
            s.onLocation(north(sec * mps, t, acc = if (outage) 735f else 5f, speed = if (outage) null else mps.toFloat()))
            s.tick(t)
        }
        val st = s.snapshot()
        assertEquals(TrackingStatus.RUNNING, st.status)
        assertEquals(1_500_000, st.activeMillis)
        // 끊긴 동안 달린 거리도 신호가 돌아오면 더한다 (3m 문턱 때문에 마지막 1초분 2.5m 는 아직 안 더해졌을 수 있다)
        assertEquals(1499 * mps, st.distanceMeters, 3.0)
        assertEquals(3, st.splits.size)
        st.splits.forEach {
            assertEquals(395_000.0, it.durationMillis.toDouble(), 2_000.0) // 6'35"
            assertTrue(it.isPlausible)
        }
    }

    @Test
    fun `신호가 약한 동안 멈춰 있었으면 신호가 돌아온 뒤 자동 일시정지하고 멈춘 시간을 뺀다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.runFor(0, 100, mps = 4.0) // 400m
        for (sec in 101..160) { // 1분 동안 신호 약함, 제자리
            s.onLocation(north(400.0, sec * 1000L, acc = 735f))
            s.tick(sec * 1000L)
        }
        assertEquals(TrackingStatus.RUNNING, s.snapshot().status) // 멈췄는지 알 수 없으므로 일시정지하지 않는다
        for (sec in 161..163) { // 신호가 돌아오니 제자리
            s.onLocation(north(400.5, sec * 1000L))
            s.tick(sec * 1000L)
        }
        val st = s.snapshot()
        assertTrue(st.autoPaused)
        assertEquals(100_000, st.activeMillis) // 마지막으로 움직인 100초 시점으로 거슬러 올라간다
        assertEquals(400.0, st.distanceMeters, 0.5)
    }

    @Test
    fun `자동 일시정지 중 신호가 끊긴 동안 계속 움직였으면 그 거리와 시간을 함께 센다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.runFor(0, 100, mps = 4.0) // 400m
        for (sec in 101..115) { // 제자리 → 110초에 자동 일시정지
            s.onLocation(north(400.0, sec * 1000L))
            s.tick(sec * 1000L)
        }
        assertTrue(s.snapshot().autoPaused)
        for (sec in 116..235) { // 2분 동안 신호 끊김, 그사이 다시 달려 300m 이동 (2.5 m/s)
            s.onLocation(north(400.0 + (sec - 115) * 2.5, sec * 1000L, acc = 735f))
            s.tick(sec * 1000L)
        }
        assertTrue(s.snapshot().autoPaused) // 좌표가 없으니 움직였는지 아직 모른다
        s.runFor(236, 360, mps = 4.0, startMeters = 700.0) // 신호가 돌아온 뒤 124초 동안 496m
        val st = s.snapshot()
        assertEquals(TrackingStatus.RUNNING, st.status)
        assertEquals(1196.0, st.distanceMeters, 1.0) // 400 + 끊긴 동안 300 + 496
        assertEquals(1, st.segments.size)
        // 100초 + 끊긴 121초(마지막으로 멈춰 있던 115초부터, 평균 2.5 m/s 로 계속 움직였으므로 전부) + 124초
        assertEquals(345_000, st.activeMillis)
        assertEquals(296_000.0, st.splits.single().durationMillis.toDouble(), 1_000.0) // 1km 는 311초 지점
        assertTrue(st.splits.single().isPlausible)
    }

    @Test
    fun `신호가 안 잡히는 건물 안에 머물다 나와 조금 움직인 뒤 신호가 돌아오면 머문 시간은 뺀다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.runFor(0, 200, mps = 4.0) // 800m, 평균 4 m/s
        for (sec in 201..2000) { // 30분 동안 건물 안 (신호 약함)
            s.onLocation(north(800.0, sec * 1000L, acc = 735f))
            s.tick(sec * 1000L)
        }
        assertEquals(TrackingStatus.RUNNING, s.snapshot().status) // 멈췄는지 알 수 없어 시간은 계속 센다
        s.runFor(2001, 2100, mps = 4.0, startMeters = 840.0) // 나와서 40m 간 뒤 신호가 돌아오고 99초 더 달림
        val st = s.snapshot()
        assertEquals(TrackingStatus.RUNNING, st.status)
        assertEquals(1236.0, st.distanceMeters, 1.0) // 800 + 40 + 396
        // 30분 동안 40m 뿐이면 대부분 멈춰 있던 것: 40m 를 평균 속도(4 m/s)로 간 10초만 인정 → 200초 + 10초 + 99초
        assertEquals(309_000.0, st.activeMillis.toDouble(), 50.0)
        assertEquals(250_000.0, st.splits.single().durationMillis.toDouble(), 1_000.0) // 4'10" (달린 속도 그대로)
    }

    @Test
    fun `신호가 안 잡히는 곳에서 멈춘 채 종료하면 마지막으로 움직인 때까지만 센다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.runFor(0, 100, mps = 4.0)
        for (sec in 101..400) { // 건물에 들어가 5분 뒤에 종료 (신호 약함)
            s.onLocation(north(400.0, sec * 1000L, acc = 735f))
            s.tick(sec * 1000L)
        }
        assertEquals(400_000, s.snapshot().activeMillis) // 화면 시간은 계속 흐르지만
        assertEquals(100_000, s.checkpoint(400_000)!!.activeMillis) // 강제 종료 대비 저장값과
        val result = s.finish(400_000, 400_000)!!
        assertEquals(100_000, result.activeMillis) // 기록은 마지막으로 움직인 100초까지
        assertEquals(400.0, result.distanceMeters, 0.5)

        // 자동 일시정지를 끈 사용자는 모든 시간을 센다
        val off = TrackingSession(FilterConfig.RAW, config = TrackingConfig(autoPause = false))
        off.start(0, 0)
        off.runFor(0, 100, mps = 4.0)
        for (sec in 101..400) off.onLocation(north(400.0, sec * 1000L, acc = 735f))
        assertEquals(400_000, off.finish(400_000, 400_000)!!.activeMillis)
    }

    @Test
    fun `자동 일시정지 중 사람이 달릴 수 없는 좌표 튐으로는 재개하지 않는다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.runFor(0, 100, mps = 4.0)
        for (sec in 101..115) {
            s.onLocation(north(400.0, sec * 1000L))
            s.tick(sec * 1000L)
        }
        assertTrue(s.snapshot().autoPaused)
        s.onLocation(north(460.0, 116_000)) // 1초 만에 60m 튐
        val jumped = s.snapshot()
        assertEquals(TrackingStatus.PAUSED, jumped.status)
        assertEquals(400.0, jumped.distanceMeters, 0.5)
        assertEquals(60.0, jumped.flaggedDistanceMeters, 0.5)
        s.onLocation(north(400.0, 117_000)) // 제자리로 돌아온 좌표는 새 기준점일 뿐 재개하지 않는다
        assertEquals(TrackingStatus.PAUSED, s.snapshot().status)
        assertEquals(400.0, s.snapshot().distanceMeters, 0.5)
    }

    @Test
    fun `수동 일시정지와 설정 꺼짐에서는 자동 재개·자동 일시정지를 하지 않는다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.runFor(0, 20, mps = 4.0)
        for (sec in 21..40) { // 제자리 (정확한 좌표가 들어와야 멈춘 것을 안다)
            s.onLocation(north(80.0, sec * 1000L))
            s.tick(sec * 1000L)
        }
        assertTrue(s.snapshot().autoPaused)
        s.pause(41_000) // 수동으로 전환
        s.onLocation(north(200.0, 42_000))
        assertEquals(TrackingStatus.PAUSED, s.snapshot().status)
        assertFalse(s.snapshot().autoPaused)

        val off = TrackingSession(FilterConfig.RAW, config = TrackingConfig(autoPause = false))
        off.start(0, 0)
        off.runFor(0, 20, mps = 4.0)
        for (sec in 21..60) off.tick(sec * 1000L)
        assertEquals(TrackingStatus.RUNNING, off.snapshot().status)
        assertEquals(60_000, off.snapshot().activeMillis)
    }

    @Test
    fun `걸음 없이 1분 이상 이동하면 그 거리를 제외한다`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.start(0, 0)
        s.onSteps(10_000) // 기준점만 (센서 있음)
        s.runFor(0, 90, mps = 4.0)
        val state = s.snapshot()
        assertEquals(0, state.steps)
        assertEquals(240.0, state.noStepFlaggedMeters, 1.0) // 0~60초 두 창
        assertEquals(120.0, state.distanceMeters, 1.0) // 60~90초 창은 아직 1회만 의심
        val result = s.finish(90_000, 90_000)!!
        assertEquals(240.0, result.flaggedDistanceMeters, 1.0)
    }

    @Test
    fun `걸음이 충분하거나 센서가 없으면 제외하지 않는다`() {
        val running = TrackingSession(FilterConfig.RAW)
        running.start(0, 0)
        running.runFor(0, 90, mps = 4.0, stepsPerSec = 3, stepBase = 5_000) // 180 spm
        assertEquals(360.0, running.snapshot().distanceMeters, 1.0)
        assertEquals(0.0, running.snapshot().noStepFlaggedMeters, 0.0)
        assertEquals(270, running.snapshot().steps)
        assertEquals(180.0, running.snapshot().cadenceSpm!!, 1.0)

        val noSensor = TrackingSession(FilterConfig.RAW)
        noSensor.start(0, 0)
        noSensor.runFor(0, 90, mps = 4.0)
        assertEquals(360.0, noSensor.snapshot().distanceMeters, 1.0)
        assertNull(noSensor.snapshot().steps)
    }

    @Test
    fun `걸음은 달리는 중에만 세고 센서 값이 줄면 기준점을 다시 잡는다`() {
        val s = TrackingSession(FilterConfig.RAW, config = TrackingConfig(autoPause = false))
        s.start(0, 0)
        s.onSteps(100) // 기준점
        s.onSteps(150)
        s.pause(1_000)
        s.onSteps(200) // 일시정지 중 50걸음은 세지 않음
        s.resume(2_000)
        s.onSteps(230)
        s.onSteps(5) // 재부팅 등으로 감소 → 기준점 재설정
        s.onSteps(25)
        assertEquals(50 + 30 + 20, s.snapshot().steps)
    }

    @Test
    fun `걸음 검사 창은 두 번 연속 의심일 때만 제외한다`() {
        val g = CadenceGuard()
        g.reset(0)
        g.onDistance(100.0)
        assertEquals(0.0, g.evaluate(30_000, enabled = true), 0.0)
        g.onDistance(100.0)
        g.onSteps(80) // 160 spm: 정상 → 연속 끊김
        assertEquals(0.0, g.evaluate(60_000, enabled = true), 0.0)
        g.onDistance(100.0)
        assertEquals(0.0, g.evaluate(90_000, enabled = true), 0.0)
        g.onDistance(100.0)
        assertEquals(200.0, g.evaluate(120_000, enabled = true), 0.0)
        g.onDistance(100.0)
        assertEquals(0.0, g.evaluate(150_000, enabled = false), 0.0)
    }

    @Test
    fun `체크포인트로 복원하면 일시정지 상태로 이어서 달릴 수 있다`() {
        val roller = LootRoller { Drop.Gold(10) }
        val s = TrackingSession(FilterConfig.RAW, lootRoller = roller)
        s.start(0, 1_000_000, level = 4)
        s.runFor(0, 300, mps = 4.0) // 1,200m: 구간 1개, 드롭 2개
        val cp = s.checkpoint(300_000)!!

        val restored = TrackingSession(FilterConfig.RAW, lootRoller = roller)
        restored.restore(cp)
        val st = restored.snapshot()
        assertEquals(TrackingStatus.PAUSED, st.status)
        assertTrue(st.recovered)
        assertEquals(1_200.0, st.distanceMeters, 1.0)
        assertEquals(2, st.drops.size)
        assertEquals(1, st.splits.size)
        assertEquals(300_000, st.activeMillis)

        restored.resume(1_000_000)
        assertFalse(restored.snapshot().recovered)
        restored.runFor(1_000, 1_075, mps = 4.0, startMeters = 5_000.0) // 다른 곳에서 300m 더
        val result = restored.finish(1_075_000, 2_000_000)!!
        assertEquals(1_500.0, result.distanceMeters, 1.0)
        assertEquals(3, result.drops.size) // 500, 1000, 1500
        assertEquals(2, result.segments.size) // 복원 후 새 구간
        assertEquals(375_000, result.activeMillis) // 죽어 있던 시간은 넣지 않음
        assertEquals(1_000_000, result.startedAt)
        assertEquals(2, result.splits.size)
    }

    @Test
    fun `체크포인트 문자열 왕복`() {
        val splits = listOf(Split(0, 1000.0, 372_000), Split(1, 1000.0, 365_500))
        assertEquals(splits, CheckpointCodec.decodeSplits(CheckpointCodec.encodeSplits(splits)))
        assertTrue(CheckpointCodec.decodeSplits("").isEmpty())

        val loot = listOf(
            LootRecord(Drop.Gold(23), 500.0),
            LootRecord(Drop.NewItem("gloves", Rarity.EPIC, 7, CharacterStats(9, 0, 8, 0)), 1000.0),
        )
        assertEquals(loot, CheckpointCodec.decodeLoot(CheckpointCodec.encodeLoot(loot)))
        assertEquals(1, CheckpointCodec.decodeLoot("G|5|500.0;X|broken").size) // 깨진 항목은 건너뜀
    }

    @Test
    fun `음성 안내 문구`() {
        assertEquals("1시간 2분 3초", VoiceScript.duration(3_723_000))
        assertEquals("18분 5초", VoiceScript.duration(1_085_000))
        assertEquals("45초", VoiceScript.duration(45_000))
        assertEquals("0초", VoiceScript.duration(0))
        assertEquals("6분", VoiceScript.duration(360_000))
        assertEquals("3킬로미터. 시간 18분 5초. 구간 페이스 6분 2초.", VoiceScript.kilometer(Split(2, 1000.0, 362_000), 1_085_000))
        val epic = Drop.NewItem("plain_dagger", Rarity.EPIC, 15, CharacterStats(1, 0, 4, 0))
        assertTrue(VoiceScript.shouldAnnounce(epic))
        assertFalse(VoiceScript.shouldAnnounce(epic.copy(rarity = Rarity.UNCOMMON)))
        assertFalse(VoiceScript.shouldAnnounce(Drop.Gold(10)))
        assertEquals("영웅 등급, 구리 단검 획득!", VoiceScript.itemDrop(epic))
    }

    @Test
    fun `복원 위치는 마지막 경로 좌표`() {
        val s = TrackingSession(FilterConfig.RAW)
        s.restore(
            SessionCheckpoint(0, 0, 0.0, listOf(listOf(LatLng(1.0, 2.0), LatLng(3.0, 4.0))), 0, 0.0, 0.0, emptyList(), emptyList(), 1, null),
        )
        assertEquals(LatLng(3.0, 4.0), s.snapshot().lastLocation)
    }
}
