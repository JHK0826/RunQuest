package com.runquest.app.service

import android.os.SystemClock
import com.runquest.app.domain.CompletedRun
import com.runquest.app.domain.FilterConfig
import com.runquest.app.domain.LootRoller
import com.runquest.app.domain.TrackingSession
import com.runquest.app.domain.TrackingState
import com.runquest.app.domain.model.LocationSample
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 앱 전체에서 하나만 존재하는 러닝 상태 보관소.
 * Foreground Service 가 위치를 넣고, ViewModel 은 [state] 를 구독해 화면을 그린다.
 */
class TrackingManager(filterConfig: FilterConfig, lootRoller: LootRoller) {

    private val session = TrackingSession(filterConfig, lootRoller)
    private val _state = MutableStateFlow(session.snapshot())
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    private inline fun mutate(block: TrackingSession.() -> Unit) = synchronized(session) {
        session.block()
        _state.value = session.snapshot()
    }

    fun start(level: Int) = mutate { start(SystemClock.elapsedRealtime(), System.currentTimeMillis(), level) }
    fun pause() = mutate { pause(SystemClock.elapsedRealtime()) }
    fun resume() = mutate { resume(SystemClock.elapsedRealtime()) }
    fun tick() = mutate { tick(SystemClock.elapsedRealtime()) }
    fun onLocation(sample: LocationSample) = mutate { onLocation(sample) }

    fun finish(): CompletedRun? = synchronized(session) {
        val result = session.finish(SystemClock.elapsedRealtime(), System.currentTimeMillis())
        _state.value = session.snapshot()
        result
    }
}
