package com.runquest.app.data.tracking

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.data.TestData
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
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun manager() = TrackingManager(FilterConfig(), LootRoller { Drop.Gold(10) }, ActiveRunStore(db), scope, clock)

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
        assertNull(ActiveRunStore(db).load()) // 종료하면 체크포인트 삭제
        assertEquals(false, manager().restoreFromStore())
    }
}
