package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random

/** 거점 종류. OpenStreetMap 태그로 정한다 (tools/build_stops.py, 앱에서는 data/places/BundledStops). */
enum class StopKind(val label: String, val emoji: String) {
    PARK("공원", "🌳"),
    MONUMENT("기념물", "🗿"),
    ARTWORK("조형물", "🎨"),
    LIBRARY("도서관", "📚"),
    VIEWPOINT("전망대", "🔭"),
    MUSEUM("박물관", "🏛️"),
    FOUNTAIN("분수", "⛲"),
    ;

    companion object {
        fun fromName(name: String?): StopKind? = entries.firstOrNull { it.name == name }
    }
}

/**
 * 거점 1곳: 러닝 중 지나가면 골드와 (확률로) 펫 알을 받는 실제 장소.
 * @param id OpenStreetMap 요소 ID ("node/123", "way/456"). 체크포인트 문자열에 들어가므로 '|' 와 ';' 를 쓰지 않는다.
 * @param radiusMeters 좌표가 이 안에 들어오면 방문한 것으로 본다
 */
data class StopPoint(
    val id: String,
    val name: String,
    val kind: StopKind,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double = StopConfig.POINT_RADIUS_METERS,
) {
    val latLng: LatLng get() = LatLng(latitude, longitude)

    fun distanceTo(p: LatLng): Double = GeoUtils.distanceMeters(latitude, longitude, p.latitude, p.longitude)

    fun contains(p: LatLng): Boolean {
        // 먼저 위도 차이로 거른다 (위도 0.0001° ≈ 11 m)
        if (abs(p.latitude - latitude) * 111_000 > radiusMeters) return false
        return distanceTo(p) <= radiusMeters
    }
}

object StopConfig {
    /** 점 거점(동상·조형물·분수 등)의 방문 반경 */
    const val POINT_RADIUS_METERS = 40.0

    /** 면 거점(공원·건물)의 방문 반경 범위: 짧은 변의 절반을 이 범위로 자른다 */
    const val AREA_MIN_RADIUS_METERS = 40.0
    const val AREA_MAX_RADIUS_METERS = 120.0

    /** 내 위치 주변 이 반경의 거점을 불러온다 */
    const val FETCH_RADIUS_METERS = 2_000.0

    /** 불러온 중심에서 이만큼 벗어나면 다시 불러온다 */
    const val REFETCH_DISTANCE_METERS = 1_000.0

    /** 이보다 오래 지난 캐시는 다시 불러온다 */
    const val CACHE_MAX_AGE_MILLIS = 7L * 24 * 60 * 60 * 1000

    /** 한 번에 불러오는 최대 개수 (가까운 순) */
    const val MAX_STOPS = 300

    /** 거점 골드 = 랜덤(20~40) × 레벨 보정 ([LootConfig.levelScaled]) */
    val GOLD_RANGE = 20..40

    /** 거점에서 알이 나올 확률 */
    const val EGG_CHANCE = 0.20

    /** 면 거점의 방문 반경 */
    fun areaRadius(widthMeters: Double, heightMeters: Double): Double =
        (min(widthMeters, heightMeters) / 2).coerceIn(AREA_MIN_RADIUS_METERS, AREA_MAX_RADIUS_METERS)
}

/** 거점 보상: 골드는 확정, 알은 확률 */
data class StopReward(val gold: Int, val egg: Rarity? = null)

/** 거점 보상 추첨기. 테스트에서 결과를 고정할 수 있도록 인터페이스로 둔다. */
fun interface StopRewardRoller {
    fun roll(level: Int): StopReward
}

class RandomStopRewardRoller(private val random: Random = Random.Default) : StopRewardRoller {
    override fun roll(level: Int): StopReward {
        val gold = LootConfig.levelScaled(random.nextInt(StopConfig.GOLD_RANGE.first, StopConfig.GOLD_RANGE.last + 1), level)
        val egg = if (random.nextDouble() < StopConfig.EGG_CHANCE) EggRules.rollRarity(random) else null
        return StopReward(gold, egg)
    }
}

/** 이번 러닝의 거점 방문 1회 (러닝 화면 배너·음성·결과 창) */
data class StopVisit(
    val stopId: String,
    /** 거점 이름. 거점 목록을 아직 받지 못했으면(강제 종료 후 복원 직후) "거점" */
    val name: String,
    val kind: StopKind?,
    val gold: Int,
    val egg: Rarity?,
    /** 방문한 거리 지점 (m) */
    val atDistanceMeters: Double,
)

/** 거점 재사용 주기: 하루 (자정에 초기화, 모든 캐릭터 공통) */
object StopDay {
    fun key(instant: Instant, zone: ZoneId): String = instant.atZone(zone).toLocalDate().toString()
}
