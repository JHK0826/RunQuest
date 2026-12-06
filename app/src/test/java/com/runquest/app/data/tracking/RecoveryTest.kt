package com.runquest.app.data.tracking

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.RecordingCloudSync
import com.runquest.app.data.TestData
import com.runquest.app.data.addHero
import com.runquest.app.data.repository.RunRepository
import com.runquest.app.data.db.AppDatabase
import com.runquest.app.domain.Drop
import com.runquest.app.domain.FilterConfig
import com.runquest.app.domain.LootRoller
import com.runquest.app.domain.TrackingStatus
import com.runquest.app.domain.model.LocationSample
import com.runquest.app.service.TrackingClock
import com.runquest.app.service.TrackingManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId

/** 러닝 중 앱이 강제 종료되는 상황: 체크포인트 저장 → 새 TrackingManager 로 복원 → 이어 달리고 종료 */
@RunWith(AndroidJUnit4::class)
class RecoveryTest {
    private lateinit var db: AppDatabase
    private lateinit var scope: CoroutineScope
    private val clock = FakeClock()

    class FakeClock : TrackingClock {
        var now = 0L
        override fun elapsed() = now
        override fun wall() = 1_700_000_000_000L + now
    }

    @Before
    fun setUp() {
        db = TestData.inMemoryDb()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        kotlinx.coroutines.runBlocking { db.addHero() }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun manager() = TrackingManager(FilterConfig.RAW, LootRoller { Drop.Gold(10) }, ActiveRunStore(db), scope, clock)

    private fun north(meters: Double, t: Long) = LocationSample(37.0 + meters / 111_195.0, 127.0, t, 5f)

    private fun TrackingManager.run(fromSec: Int, toSec: Int, startMeters: Double, mps: Double = 4.0) {
        for (sec in fromSec..toSec) {
            clock.now = sec * 1000L
            onLocation(north(startMeters + (sec - fromSec) * mps, clock.now))
            tick()
        }
    }

    @Test
    fun runSurvivesProcessDeath() = runBlocking {
        val first = manager()
        first.start(level = 3)
        first.run(0, 300, startMeters = 0.0) // 1,200m
        first.awaitPersisted()

        // 프로세스 사망 → 새 매니저가 DB 에서 복원
        val second = manager()
        assertTrue(second.restoreFromStore())
        val restored = second.state.value
        assertEquals(TrackingStatus.PAUSED, restored.status)
        assertTrue(restored.recovered)
        assertEquals(1_200.0, restored.distanceMeters, 1.0)
        assertEquals(2, restored.drops.size)
        assertEquals(1, restored.splits.size)
        assertEquals(301, restored.segments.single().size)

        clock.now = 1_000_000
        second.resume()
        second.run(1_000, 1_075, startMeters = 3_000.0) // 300m 더
        second.awaitPersisted()
        val result = second.finish()!!
        second.awaitPersisted()

        assertEquals(1_500.0, result.distanceMeters, 1.0)
        assertEquals(3, result.drops.size)
        assertEquals(2, result.segments.size)
        assertEquals(375_000, result.activeMillis)

        // 종료만 해서는 체크포인트가 남는다 (저장 전에 앱이 죽어도 되살릴 수 있게)
        assertEquals(1_500.0, ActiveRunStore(db).load()!!.distanceMeters, 1.0)
        repository().saveRun(result)
        assertNull(ActiveRunStore(db).load()) // 기록 저장과 함께 삭제
        assertEquals(false, manager().restoreFromStore())
        assertEquals(1, db.runDao().getAll().size)
    }

    private fun repository() = RunRepository(db, RecordingCloudSync()) { ZoneId.of("Asia/Seoul") }

    @Test
    fun saveFailureRestoresTheRunAndRetrySucceeds() = runBlocking {
        val m = manager()
        m.start(level = 1)
        m.run(0, 300, startMeters = 0.0) // 1,200m
        val first = m.finish()!!
        assertEquals(TrackingStatus.IDLE, m.state.value.status)

        // 저장 트랜잭션 끝(체크포인트 삭제)에서 실패 → 트랜잭션 전체가 되돌아가야 한다
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_save BEFORE DELETE ON active_run BEGIN SELECT RAISE(ABORT, 'disk full'); END",
        )
        m.awaitPersisted()
        assertTrue(runCatching { repository().saveRun(first) }.isFailure)
        assertEquals(0, db.runDao().getAll().size)
        assertEquals(0, db.heroDao().getAll().single().gold)

        // 러닝을 일시정지 상태로 되돌린다 (거리·전리품·구간 그대로)
        assertTrue(m.restoreUnsaved())
        val restored = m.state.value
        assertEquals(TrackingStatus.PAUSED, restored.status)
        assertTrue(restored.recovered)
        assertTrue(restored.saveFailed)
        assertEquals(first.distanceMeters, restored.distanceMeters, 0.01)
        assertEquals(first.drops, restored.drops)
        assertEquals(first.activeMillis, restored.activeMillis)

        // 다시 종료하면 같은 기록으로 저장된다
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_save")
        val second = m.finish()!!
        m.awaitPersisted()
        assertEquals(first.distanceMeters, second.distanceMeters, 0.01)
        assertEquals(first.activeMillis, second.activeMillis)
        repository().saveRun(second)
        assertEquals(1, db.runDao().getAll().size)
        assertEquals(20, db.heroDao().getAll().single().gold) // 500m·1,000m 지점 골드 10 × 2 (한 번만 지급)
        assertNull(ActiveRunStore(db).load())
    }

    @Test
    fun processDeathAfterFinishBeforeSaveKeepsTheRun() = runBlocking {
        val m = manager()
        m.start(level = 1)
        m.run(0, 200, startMeters = 0.0) // 800m
        m.finish()!!
        m.awaitPersisted()

        // 저장하기 전에 프로세스 사망 → 다음 실행에서 종료 직전 상태로 복원
        val next = manager()
        assertTrue(next.restoreFromStore())
        assertEquals(800.0, next.state.value.distanceMeters, 1.0)
        assertEquals(false, next.state.value.saveFailed)
    }

    @Test
    fun shortRunIsDiscardedAndNextRunStartsFresh() = runBlocking {
        val m = manager()
        m.start(level = 1)
        m.run(0, 1, startMeters = 0.0)
        m.finish()
        m.discardFinished()
        m.awaitPersisted()
        assertNull(ActiveRunStore(db).load())

        // 저장한 러닝 다음에 시작한 러닝도 처음 좌표부터 모두 체크포인트에 들어간다
        m.start(level = 1)
        m.run(10, 60, startMeters = 0.0)
        repository().saveRun(m.finish()!!.also { m.awaitPersisted() })
        clock.now = 100_000
        m.start(level = 1)
        m.run(100, 130, startMeters = 0.0)
        m.awaitPersisted()
        assertEquals(31, ActiveRunStore(db).load()!!.segments.single().size)
    }
}
