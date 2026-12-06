package com.runquest.app.ui.run

import com.runquest.app.domain.Egg
import com.runquest.app.domain.Rarity
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopVisit
import com.runquest.app.domain.TrackingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 러닝 화면의 알 줄 ("🥚 알 N개 · 다음 부화까지 x km") 계산 */
class RunUiStateTest {

    private fun visit(egg: Rarity?, at: Double) = StopVisit("node/${at.toInt()}", "거점", StopKind.PARK, 30, egg, at)

    @Test
    fun `알 수는 가진 알과 이번 러닝에서 거점에서 얻은 알을 더한다`() {
        val s = RunUiState(
            tracking = TrackingState(distanceMeters = 1_000.0, stopVisits = listOf(visit(Rarity.RARE, 300.0), visit(null, 600.0))),
            eggs = listOf(Egg(1, Rarity.COMMON, 500.0)),
        )
        assertEquals(2, s.eggCount)
        assertEquals(0, RunUiState().eggCount)
    }

    @Test
    fun `다음 부화 - 가진 알에는 이번 거리 전체가, 이번에 얻은 알에는 얻은 지점 이후 거리가 쌓인다`() {
        // 가진 고급 알(3 km): 1 km 쌓임 → 남은 2 km − 이번 1.5 km = 500 m
        // 500 m 지점에서 얻은 일반 알(2 km): 2 km − (1.5 km − 0.5 km) = 1 km
        val s = RunUiState(
            tracking = TrackingState(distanceMeters = 1_500.0, stopVisits = listOf(visit(Rarity.COMMON, 500.0))),
            eggs = listOf(Egg(1, Rarity.UNCOMMON, 1_000.0)),
        )
        assertEquals(Rarity.UNCOMMON to 500.0, s.nextHatch)

        // 가진 알이 없으면 이번에 얻은 알이 다음 부화
        val onlyFound = s.copy(eggs = emptyList())
        assertEquals(Rarity.COMMON to 1_000.0, onlyFound.nextHatch)
    }

    @Test
    fun `부화 거리를 채운 알은 0 (종료하면 부화), 알이 없으면 null`() {
        val ready = RunUiState(tracking = TrackingState(distanceMeters = 2_500.0), eggs = listOf(Egg(1, Rarity.COMMON, 0.0), Egg(2, Rarity.EPIC, 0.0)))
        assertEquals(Rarity.COMMON to 0.0, ready.nextHatch)
        assertNull(RunUiState().nextHatch)
        assertNull(RunUiState(tracking = TrackingState(stopVisits = listOf(visit(null, 100.0)))).nextHatch)
    }
}
