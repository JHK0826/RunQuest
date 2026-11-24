package com.runquest.app.domain

/** 음성 안내(TTS) 문구. 화면을 보지 않고 들어도 알 수 있게 숫자를 말로 풀어 쓴다. */
object VoiceScript {
    const val AUTO_PAUSED = "자동 일시정지"
    const val AUTO_RESUMED = "다시 출발합니다"
    const val STARTED = "모험을 시작합니다"

    /** 3723000 → "1시간 2분 3초", 1085000 → "18분 5초", 45000 → "45초" */
    fun duration(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        val parts = buildList {
            if (h > 0) add("${h}시간")
            if (m > 0) add("${m}분")
            if (s > 0 || isEmpty()) add("${s}초")
        }
        return parts.joinToString(" ")
    }

    /** 362.0 초/km → "6분 2초" */
    fun pace(secPerKm: Double?): String? {
        if (secPerKm == null || secPerKm.isNaN() || secPerKm.isInfinite() || secPerKm >= 3600) return null
        return duration(Math.round(secPerKm) * 1000)
    }

    /** km 구간 안내: "3킬로미터. 시간 18분 5초. 구간 페이스 6분 2초." */
    fun kilometer(split: Split, totalActiveMillis: Long): String = buildString {
        append("${split.index + 1}킬로미터. ")
        append("시간 ${duration(totalActiveMillis)}. ")
        pace(split.paceSecPerKm)?.let { append("구간 페이스 $it.") }
    }.trim()

    /** 이 등급 이상의 아이템만 안내한다 (일반·고급은 너무 자주 나와서 생략). */
    val ANNOUNCE_MIN_RARITY = Rarity.RARE

    fun shouldAnnounce(drop: Drop): Boolean = drop is Drop.NewItem && drop.rarity.ordinal >= ANNOUNCE_MIN_RARITY.ordinal

    /** "희귀 등급, 질풍의 단검 획득!" */
    fun itemDrop(drop: Drop.NewItem): String = "${drop.rarity.label} 등급, ${drop.template?.name ?: "아이템"} 획득!"
}
