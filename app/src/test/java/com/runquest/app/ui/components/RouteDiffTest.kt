package com.runquest.app.ui.components

import com.runquest.app.domain.model.LatLng
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 지도 경로를 다시 그릴지, 새 좌표만 덧붙일지 판단 */
class RouteDiffTest {
    private fun p(i: Int) = LatLng(37.0 + i * 0.0001, 127.0)
    private fun seg(range: IntRange) = range.map(::p)
    private fun drawn(vararg segments: List<LatLng>) = segments.map(RouteDiff::drawn)

    @Test
    fun appendingPointsToTheLastSegmentIsIncremental() {
        val before = drawn(seg(0..9))
        assertTrue(RouteDiff.isAppendOnly(before, listOf(seg(0..10))))
        assertTrue(RouteDiff.isAppendOnly(before, listOf(seg(0..9)))) // 변화 없음
    }

    @Test
    fun newSegmentAfterPauseIsIncremental() {
        val before = drawn(seg(0..9))
        assertTrue(RouteDiff.isAppendOnly(before, listOf(seg(0..9), seg(20..21))))
        assertTrue(RouteDiff.isAppendOnly(emptyList(), listOf(seg(0..3))))
    }

    @Test
    fun anyOtherChangeRedrawsEverything() {
        val before = drawn(seg(0..9), seg(20..25))
        // 새 러닝 시작 (경로가 비었거나 더 짧아짐)
        assertFalse(RouteDiff.isAppendOnly(before, emptyList()))
        assertFalse(RouteDiff.isAppendOnly(before, listOf(seg(0..9))))
        // 이미 닫힌 앞 구간이 바뀜
        assertFalse(RouteDiff.isAppendOnly(before, listOf(seg(0..10), seg(20..25))))
        // 다른 기록(첫 좌표가 다름)
        assertFalse(RouteDiff.isAppendOnly(before, listOf(seg(1..10), seg(20..25))))
        // 마지막 구간의 기존 좌표가 바뀜
        assertFalse(RouteDiff.isAppendOnly(before, listOf(seg(0..9), seg(20..24) + p(99) + p(100))))
    }
}
