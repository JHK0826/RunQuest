package com.runquest.app.domain

/**
 * 진행 중 러닝을 DB 한 행에 저장하기 위한 구간·전리품 문자열 직렬화.
 * 숫자는 Kotlin 의 toString(로케일과 무관)으로 쓴다.
 *
 * 구간:   "1000.0:372000;1000.0:365000"            (거리:시간, 순서대로)
 * 전리품: "G|20|500.0;I|gloves|RARE|3|4,0,4,0|1000.0"  (종류|값...|드롭 지점 거리)
 */
object CheckpointCodec {

    fun encodeSplits(splits: List<Split>): String =
        splits.joinToString(";") { "${it.distanceMeters}:${it.durationMillis}" }

    fun decodeSplits(text: String): List<Split> =
        text.split(';').filter { it.isNotBlank() }.mapIndexed { i, part ->
            val (d, t) = part.split(':')
            Split(i, d.toDouble(), t.toLong())
        }

    fun encodeLoot(loot: List<LootRecord>): String = loot.joinToString(";") { r ->
        when (val d = r.drop) {
            is Drop.Gold -> "G|${d.amount}|${r.atDistanceMeters}"
            is Drop.NewItem -> {
                val s = d.stats
                "I|${d.templateId}|${d.rarity.name}|${d.level}|${s.strength},${s.endurance},${s.agility},${s.willpower}|${r.atDistanceMeters}"
            }
        }
    }

    fun decodeLoot(text: String): List<LootRecord> =
        text.split(';').filter { it.isNotBlank() }.mapNotNull { part ->
            val f = part.split('|')
            runCatching {
                when (f[0]) {
                    "G" -> LootRecord(Drop.Gold(f[1].toInt()), f[2].toDouble())
                    "I" -> {
                        val (str, end, agi, wil) = f[4].split(',').map { it.toInt() }
                        LootRecord(
                            Drop.NewItem(f[1], Rarity.valueOf(f[2]), f[3].toInt(), CharacterStats(str, end, agi, wil)),
                            f[5].toDouble(),
                        )
                    }
                    else -> null
                }
            }.getOrNull()
        }
}
