package com.runquest.app.domain

import com.runquest.app.domain.model.LocationSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalsTest {
    @Test
    fun labelsAndProgress() {
        val fiveK = RunGoal.Distance(5_000.0)
        assertEquals("5 km", fiveK.label)
        assertEquals("하프", RunGoal.Distance(RunGoal.HALF_MARATHON_METERS).label)
        assertEquals("2.5 km", RunGoal.Distance(2_500.0).label)
        assertEquals(0.5, fiveK.progress(2_500.0, 0), 1e-9)
        assertEquals("1.20 km 남음", fiveK.remaining(3_800.0, 0))
        assertNull(fiveK.remaining(5_000.0, 0))

        val thirty = RunGoal.Time(30 * 60_000L)
        assertEquals("30분", thirty.label)
        assertEquals(0.25, thirty.progress(0.0, 450_000), 1e-9)
        assertEquals("12:30 남음", thirty.remaining(0.0, 30 * 60_000L - 750_000))
        assertNull(thirty.remaining(0.0, 30 * 60_000L))
    }

    @Test
    fun encodeDecodeRoundTrip() {
        (RunGoal.DISTANCE_PRESETS + RunGoal.TIME_PRESETS).forEach {
            assertEquals(it, RunGoal.decode(RunGoal.encode(it)))
        }
        assertNull(RunGoal.encode(null))
        assertNull(RunGoal.decode(null))
        assertNull(RunGoal.decode("X:1"))
        assertNull(RunGoal.decode("D:abc"))
        assertNull(RunGoal.decode("D:-5")) // 0 이하는 잘못된 값
    }

    @Test
    fun milestonesAreCrossedOnce() {
        assertEquals(listOf(GoalMilestone.HALF), GoalMilestone.crossed(0.49, 0.5))
        assertEquals(emptyList<GoalMilestone>(), GoalMilestone.crossed(0.5, 0.7))
        assertEquals(listOf(GoalMilestone.REACHED), GoalMilestone.crossed(0.99, 1.02))
        assertEquals(GoalMilestone.entries.toList(), GoalMilestone.crossed(0.4, 1.1))
    }

    @Test
    fun voiceScripts() {
        assertEquals("목표의 절반, 2.5킬로미터를 달렸습니다.", VoiceScript.goal(RunGoal.Distance(5_000.0), GoalMilestone.HALF))
        assertEquals("목표 10킬로미터 달성! 수고했어요.", VoiceScript.goal(RunGoal.Distance(10_000.0), GoalMilestone.REACHED))
        assertEquals("목표 하프 마라톤 달성! 수고했어요.", VoiceScript.goal(RunGoal.Distance(RunGoal.HALF_MARATHON_METERS), GoalMilestone.REACHED))
        assertEquals("목표 시간의 절반, 15분이 지났습니다.", VoiceScript.goal(RunGoal.Time(30 * 60_000L), GoalMilestone.HALF))
        assertEquals("목표 1시간 달성! 수고했어요.", VoiceScript.goal(RunGoal.Time(60 * 60_000L), GoalMilestone.REACHED))
    }

    @Test
    fun goalTravelsWithTheSessionThroughCheckpointAndFinish() {
        val goal = RunGoal.Distance(1_000.0)
        val session = TrackingSession(FilterConfig.RAW)
        session.start(0, 1_700_000_000_000, level = 1, goal = goal)
        for (sec in 0..150) {
            session.onLocation(LocationSample(37.0 + sec * 4.0 / 111_195.0, 127.0, sec * 1000L, 5f))
            session.tick(sec * 1000L)
        }
        val state = session.snapshot()
        assertEquals(goal, state.goal)
        assertEquals(0.6, state.goalProgress!!, 0.01)

        // 강제 종료 후 복원해도 목표가 남는다
        val restored = TrackingSession(FilterConfig.RAW)
        restored.restore(session.checkpoint(150_000)!!)
        assertEquals(goal, restored.snapshot().goal)

        val done = session.finish(150_000, 1_700_000_150_000)!!
        assertEquals(goal, done.goal)
        assertTrue(done.goalProgress!! < 1.0)
        assertNull(session.snapshot().goal) // 종료 후에는 목표도 비운다
    }
}
