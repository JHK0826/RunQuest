package com.runquest.app.domain

import java.util.Locale

/**
 * 러닝 목표: 거리 또는 시간. 러닝을 시작하기 전에 고르고, 러닝 중 진행률을 보여 준다.
 * 절반과 달성 시점에 음성으로 알린다([GoalMilestone]).
 */
sealed interface RunGoal {
    /** "5 km", "하프", "30분" */
    val label: String

    /** 진행률 (1.0 = 달성, 넘으면 1 보다 크다) */
    fun progress(distanceMeters: Double, activeMillis: Long): Double

    /** 남은 양 ("1.20 km 남음", "12:30 남음"). 달성했으면 null. */
    fun remaining(distanceMeters: Double, activeMillis: Long): String?

    data class Distance(val meters: Double) : RunGoal {
        init { require(meters > 0) }

        override val label: String
            get() = if (meters == HALF_MARATHON_METERS) "하프" else "${Formatters.distanceLabel(meters)} km"

        override fun progress(distanceMeters: Double, activeMillis: Long) = distanceMeters / meters

        override fun remaining(distanceMeters: Double, activeMillis: Long): String? =
            (meters - distanceMeters).takeIf { it > 0.5 }?.let { "${Formatters.km(it)} km 남음" }
    }

    data class Time(val millis: Long) : RunGoal {
        init { require(millis > 0) }

        override val label: String get() = "${millis / 60_000}분"

        override fun progress(distanceMeters: Double, activeMillis: Long) = activeMillis.toDouble() / millis

        override fun remaining(distanceMeters: Double, activeMillis: Long): String? =
            (millis - activeMillis).takeIf { it >= 1_000 }?.let { "${Formatters.duration(it)} 남음" }
    }

    companion object {
        const val HALF_MARATHON_METERS = 21_097.5

        val DISTANCE_PRESETS: List<RunGoal> = listOf(3_000.0, 5_000.0, 10_000.0, HALF_MARATHON_METERS).map(::Distance)
        val TIME_PRESETS: List<RunGoal> = listOf(20, 30, 45, 60).map { Time(it * 60_000L) }

        /** 저장용 문자열: "D:5000.0", "T:1800000". null 은 목표 없음. */
        fun encode(goal: RunGoal?): String? = when (goal) {
            null -> null
            is Distance -> "D:${goal.meters}"
            is Time -> "T:${goal.millis}"
        }

        fun decode(text: String?): RunGoal? {
            if (text == null || text.length < 3 || text[1] != ':') return null
            val value = text.substring(2)
            return runCatching {
                when (text[0]) {
                    'D' -> Distance(value.toDouble())
                    'T' -> Time(value.toLong())
                    else -> null
                }
            }.getOrNull()
        }
    }
}

/** 음성으로 알리는 목표 지점 */
enum class GoalMilestone(val fraction: Double) {
    HALF(0.5),
    REACHED(1.0),
    ;

    companion object {
        /** 진행률이 [before] 에서 [after] 로 바뀌면서 새로 넘은 지점 (보통 0개, 가끔 1개) */
        fun crossed(before: Double, after: Double): List<GoalMilestone> =
            entries.filter { before < it.fraction && after >= it.fraction }
    }
}

internal fun Formatters.distanceLabel(meters: Double): String {
    val km = meters / 1000.0
    return if (km == Math.floor(km)) km.toLong().toString() else String.format(Locale.US, "%.1f", km)
}
