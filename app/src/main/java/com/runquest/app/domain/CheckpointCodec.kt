package com.runquest.app.domain

/**
 * 진행 중 러닝을 DB 한 행에 저장하기 위한 구간·전리품 문자열 직렬화.
 * 숫자는 Kotlin 의 toString(로케일과 무관)으로 쓴다.
 *
 * 구간:   "1000.0:372000;1000.0:365000"            (거리:시간, 순서대로)
 * 전리품: "G|20|500.0;I|gloves|RARE|3|4,0,4,0,0|1000.0"  (종류|값...|드롭 지점 거리, 능력치 = 힘,지구력,민첩,의지,지력)
 * 거점 보상(v0.7): "G|32|1234.5|node/42;E|RARE|1234.5|node/42"  (골드·알 뒤에 거점 ID. 예전 문자열은 거점 ID 없이 읽는다)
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
        val stop = r.stopId?.let { "|$it" }.orEmpty()
        when (val d = r.drop) {
            is Drop.Gold -> "G|${d.amount}|${r.atDistanceMeters}$stop"
            is Drop.Egg -> "E|${d.rarity.name}|${r.atDistanceMeters}$stop"
            is Drop.NewItem -> {
                val s = d.stats
                "I|${d.templateId}|${d.rarity.name}|${d.level}|${s.strength},${s.endurance},${s.agility},${s.willpower},${s.intelligence}|${r.atDistanceMeters}|${d.affix?.id.orEmpty()}"
            }
        }
    }

    fun decodeLoot(text: String): List<LootRecord> =
        text.split(';').filter { it.isNotBlank() }.mapNotNull { part ->
            val f = part.split('|')
            runCatching {
                when (f[0]) {
                    "G" -> LootRecord(Drop.Gold(f[1].toInt()), f[2].toDouble(), stopId(f, 3))
                    "E" -> LootRecord(Drop.Egg(Rarity.valueOf(f[1])), f[2].toDouble(), stopId(f, 3))
                    "I" -> {
                        val v = f[4].split(',').map { it.toInt() } // v0.3 이하 체크포인트는 지력 없이 4개
                        LootRecord(
                            Drop.NewItem(
                                f[1], Rarity.valueOf(f[2]), f[3].toInt(), CharacterStats(v[0], v[1], v[2], v[3], v.getOrElse(4) { 0 }),
                                ItemAffix.fromId(f.getOrNull(6)), // v0.4 이하 체크포인트는 수식어 없음
                            ),
                            f[5].toDouble(),
                        )
                    }
                    else -> null
                }
            }.getOrNull()
        }

    private fun stopId(fields: List<String>, index: Int): String? = fields.getOrNull(index)?.takeIf { it.isNotBlank() }
}
