package com.runquest.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class StatsTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private fun at(y: Int, m: Int, d: Int, h: Int = 7) = LocalDateTime.of(y, m, d, h, 0).atZone(zone).toInstant()
    private fun run(id: Long, startedAt: java.time.Instant, km: Double, minutes: Long, splits: List<Split> = emptyList()) =
        RunRecordInput(id, startedAt.toEpochMilli(), startedAt.toEpochMilli() + minutes * 60_000, km * 1000, minutes * 60_000, splits)

    /** 1km 구간들: 페이스(초/km) 목록으로 만든다 */
    private fun splits(vararg paceSec: Int) = paceSec.mapIndexed { i, p -> Split(i, 1000.0, p * 1000L) }

    @Test
    fun weeklyTotalsStartOnMondayAndIncludeEmptyWeeks() {
        val now = at(2026, 11, 25) // 수요일
        val runs = listOf(
            run(1, at(2026, 11, 23), 5.0, 30), // 이번 주 월
            run(2, at(2026, 11, 25), 3.0, 18), // 이번 주 수
            run(3, at(2026, 11, 22, 23), 10.0, 60), // 지난주 일요일 밤
            run(4, at(2026, 9, 1), 7.0, 40), // 8주보다 오래됨
        )
        val totals = PeriodStats.totals(runs, StatsPeriod.WEEK, now, zone)
        assertEquals(8, totals.size)
        val current = totals.last()
        assertEquals(LocalDate.of(2026, 11, 23), current.start)
        assertEquals("11/23", current.label)
        assertEquals(8_000.0, current.distanceMeters, 0.0)
        assertEquals(2, current.runs)
        assertEquals(10_000.0, totals[6].distanceMeters, 0.0)
        assertEquals(LocalDate.of(2026, 10, 5), totals.first().start)
        assertEquals(0, totals.first().runs) // 러닝 없는 주도 0 으로
    }

    @Test
    fun monthlyTotals() {
        val now = at(2026, 11, 25)
        val runs = listOf(run(1, at(2026, 11, 1), 5.0, 30), run(2, at(2026, 10, 31), 4.0, 24), run(3, at(2026, 6, 1), 9.0, 50))
        val totals = PeriodStats.totals(runs, StatsPeriod.MONTH, now, zone)
        assertEquals(listOf("6월", "7월", "8월", "9월", "10월", "11월"), totals.map { it.label })
        assertEquals(listOf(9_000.0, 0.0, 0.0, 0.0, 4_000.0, 5_000.0), totals.map { it.distanceMeters })
    }

    @Test
    fun fastestWindowsUseConsecutiveFullSplits() {
        // 6km: 5'00 5'10 4'40 4'50 5'20 6'00 + 마지막 0.4km 부분 구간
        val s = splits(300, 310, 280, 290, 320, 360) + Split(6, 400.0, 100_000)
        val records = PersonalBests.ofRun(run(1, at(2026, 11, 20), 6.4, 37, s)).associateBy { it.kind }
        assertEquals(6_400.0, records.getValue(RecordKind.LONGEST).value, 0.0)
        assertEquals(280_000.0, records.getValue(RecordKind.FASTEST_1K).value, 0.0)
        // 연속 5km 중 가장 빠른 것: 1~5번(310+280+290+320+360=1560) vs 0~4번(300+310+280+290+320=1500)
        assertEquals(1_500_000.0, records.getValue(RecordKind.FASTEST_5K).value, 0.0)
        assertNull(records[RecordKind.FASTEST_10K]) // 10km 미만
        assertEquals("4'40\"", records.getValue(RecordKind.FASTEST_1K).display)
        assertEquals("25:00", records.getValue(RecordKind.FASTEST_5K).display)
    }

    @Test
    fun windowSkipsGapsInSplitIndexes() {
        // 3번 구간이 빠져 있으면(걸음 검사로 취소 등) 2·4번은 연속이 아니다
        val s = listOf(Split(0, 1000.0, 300_000), Split(1, 1000.0, 300_000), Split(3, 1000.0, 200_000), Split(4, 1000.0, 200_000), Split(5, 1000.0, 200_000))
        assertNull(PersonalBests.ofRun(run(1, at(2026, 11, 20), 6.0, 30, s)).firstOrNull { it.kind == RecordKind.FASTEST_5K })
    }

    @Test
    fun bestsAndNewRecords() {
        val first = run(1, at(2026, 11, 10), 5.0, 30, splits(360, 360, 360, 360, 360))
        val second = run(2, at(2026, 11, 12), 3.0, 15, splits(300, 300, 300))
        val bests = PersonalBests.compute(listOf(first, second))
        assertEquals(1L, bests.getValue(RecordKind.LONGEST).runId)
        assertEquals(2L, bests.getValue(RecordKind.FASTEST_1K).runId)
        assertEquals(1L, bests.getValue(RecordKind.FASTEST_5K).runId)

        // 세 번째 러닝: 10km 첫 기록 + 최장 거리 + 5km 최고
        val third = run(3, at(2026, 11, 20), 10.0, 55, splits(330, 330, 330, 330, 330, 330, 330, 330, 330, 330))
        val news = PersonalBests.newRecords(bests, third, hadEarlierRuns = true).associateBy { it.record.kind }
        assertEquals(setOf(RecordKind.LONGEST, RecordKind.FASTEST_5K, RecordKind.FASTEST_10K), news.keys)
        assertEquals(5_000.0, news.getValue(RecordKind.LONGEST).previous!!.value, 0.0)
        assertNull(news.getValue(RecordKind.FASTEST_10K).previous) // 첫 10km 기록

        // 같은 기록은 새 기록이 아니고, 첫 러닝은 기록 알림을 띄우지 않는다
        assertTrue(PersonalBests.newRecords(bests, second.copy(runId = 9), hadEarlierRuns = true).none { it.record.kind == RecordKind.FASTEST_1K })
        assertTrue(PersonalBests.newRecords(emptyMap(), first, hadEarlierRuns = false).isEmpty())
    }

    @Test
    fun implausibleSplitsAreNotRecords() {
        // 실기기 캡처(v0.6.1)의 기록: 1km 7'52", 2km 2'03"(GPS 끊김으로 운동 시간만 빠진 값), 마지막 0.8km 10'39"
        val captured = run(1, at(2026, 12, 3), 2.8, 18, listOf(Split(0, 1000.0, 472_000), Split(1, 1000.0, 123_000), Split(2, 800.0, 511_000)))
        assertTrue(!Split(1, 1000.0, 123_000).isPlausible)
        assertTrue(Split(0, 1000.0, 154_000).isPlausible) // 2'34" 는 사람이 낼 수 있는 한계 안
        assertEquals(472_000.0, PersonalBests.ofRun(captured).first { it.kind == RecordKind.FASTEST_1K }.value, 0.0)

        // 5km: 비현실적인 구간이 낀 창은 빼고 그 뒤로 이어진 5개 구간으로 계산한다
        val long = run(2, at(2026, 12, 5), 8.0, 40, splits(300, 300, 100, 290, 290, 290, 290, 290))
        assertEquals(1_450_000.0, PersonalBests.ofRun(long).first { it.kind == RecordKind.FASTEST_5K }.value, 0.0)
        assertEquals(290_000.0, PersonalBests.compute(listOf(captured, long)).getValue(RecordKind.FASTEST_1K).value, 0.0)
    }
}
