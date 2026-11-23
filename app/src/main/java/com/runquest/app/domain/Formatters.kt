package com.runquest.app.domain

import java.util.Locale

/** 화면 표시용 포맷터. 테스트하기 쉽도록 도메인에 둔다. */
object Formatters {
    /** 1234.5 m -> "1.23" */
    fun km(distanceMeters: Double): String = String.format(Locale.US, "%.2f", distanceMeters / 1000.0)

    /** 3723000 ms -> "1:02:03", 125000 ms -> "02:05" */
    fun duration(millis: Long): String {
        val totalSec = (millis / 1000).coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    /** 123.4 kcal -> "123", null -> "—" */
    fun kcal(value: Double?): String = if (value == null) "—" else String.format(Locale.US, "%,d", Math.round(value))

    /** 330.0 초/km -> "5'30\"", null 또는 비정상 값 -> "-'--\"" */
    fun pace(secPerKm: Double?): String {
        if (secPerKm == null || secPerKm.isNaN() || secPerKm.isInfinite() || secPerKm >= 60 * 60) return "-'--\""
        val total = Math.round(secPerKm)
        return String.format(Locale.US, "%d'%02d\"", total / 60, total % 60)
    }
}
