package com.runquest.app.data.places

import com.runquest.app.domain.GeoUtils
import com.runquest.app.domain.StopConfig
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.model.LatLng
import org.json.JSONObject
import java.util.Locale
import kotlin.math.cos

/**
 * OpenStreetMap Overpass API 쿼리 만들기와 응답 읽기.
 * 거점 = 공원(이름 있는 것), 기념물·기념비, 조형물(공공미술), 도서관, 전망대, 박물관, 분수.
 * 출입이 제한된 곳(access=private/no)은 뺀다.
 */
object OverpassParser {
    /** 쿼리 한 번에 돌려받는 최대 개수 (점·면 각각). 가까운 순으로 다시 골라 [StopConfig.MAX_STOPS] 개만 쓴다. */
    private const val OUT_LIMIT = 1_000

    /** 이름이 같은 같은 종류의 거점이 이보다 가까우면 하나로 본다 (점과 건물로 두 번 그려진 도서관 등) */
    private const val DUPLICATE_METERS = 60.0

    /** 거점 이름 최대 길이 */
    private const val MAX_NAME = 40

    /** 서버 쪽 처리 시간 한도(초). 앱의 읽기 시간 한도(30초)보다 짧게 둬서, 넘기면 서버가 오류 문구로 먼저 답하게 한다. */
    private const val SERVER_TIMEOUT_SECONDS = 20

    /** 위도 1도의 거리(m) */
    private const val METERS_PER_DEGREE = 111_195.0

    /**
     * [center] 반경 [radiusMeters] 를 덮는 경계 상자 안의 거점을 찾는 Overpass QL.
     * 문장마다 around(원) 필터를 거는 것보다 전역 경계 상자 하나가 서버 부담이 훨씬 적다(바쁠 때 시간 초과가 덜 난다).
     * 상자 모서리의 반경 밖 거점은 [parse] 에서 뺀다.
     * 점(node)은 좌표와 태그를, 면(way·relation)은 태그와 경계 상자(bb)만 받는다(꼭짓점 목록은 받지 않는다).
     */
    fun query(center: LatLng, radiusMeters: Double): String {
        val dLat = radiusMeters / METERS_PER_DEGREE
        val dLon = radiusMeters / (METERS_PER_DEGREE * cos(Math.toRadians(center.latitude)).coerceAtLeast(0.01))
        val bbox = String.format(
            Locale.US, "%.6f,%.6f,%.6f,%.6f",
            center.latitude - dLat, center.longitude - dLon, center.latitude + dLat, center.longitude + dLon,
        )
        return """
            [out:json][timeout:$SERVER_TIMEOUT_SECONDS][bbox:$bbox];
            (
              node[tourism~"^(artwork|viewpoint|museum)$"];
              node[historic~"^(monument|memorial)$"];
              node[amenity~"^(library|fountain)$"];
              node[leisure=park][name];
            )->.points;
            (
              way[leisure=park][name];
              relation[leisure=park][name];
              way[amenity=library];
              way[tourism~"^(museum|viewpoint)$"];
              relation[tourism=museum];
              way[historic=monument];
            )->.areas;
            .points out body qt $OUT_LIMIT;
            .areas out tags bb qt $OUT_LIMIT;
        """.trimIndent()
    }

    /**
     * Overpass JSON 응답을 거점 목록으로 바꾼다. [center] 에서 가까운 순으로 최대 [max] 곳.
     * [radiusMeters] 를 주면 그보다 먼 거점(면은 경계 상자의 가장 가까운 곳 기준)은 뺀다.
     * 형식이 맞지 않는 요소는 건너뛴다. 응답 자체가 JSON 이 아니면 예외.
     * 서버가 처리 시간·메모리를 넘기면 200 과 함께 오류 문구(remark)와 일부 결과만 주므로, 이때는
     * 빈(또는 모자란) 목록을 7일 동안 저장하지 않도록 [PlacesException] 을 던진다.
     */
    fun parse(json: String, center: LatLng, max: Int = StopConfig.MAX_STOPS, radiusMeters: Double? = null): List<StopPoint> {
        val root = JSONObject(json)
        val remark = root.optString("remark")
        if (remark.contains("runtime error")) {
            throw PlacesException(if (remark.contains("timed out")) "거점 서버 처리 시간 초과" else "거점 서버가 요청을 처리하지 못했어요")
        }
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val stops = ArrayList<StopPoint>(elements.length())
        for (i in 0 until elements.length()) {
            val e = elements.optJSONObject(i) ?: continue
            val stop = element(e) ?: continue
            if (radiusMeters == null || nearestDistance(e, stop, center) <= radiusMeters) stops += stop
        }
        val sorted = stops.distinctBy { it.id }.sortedBy { it.distanceTo(center) }
        val kept = ArrayList<StopPoint>()
        for (s in sorted) {
            if (kept.size >= max) break
            val duplicate = kept.any { it.kind == s.kind && it.name == s.name && it.distanceTo(s.latLng) < DUPLICATE_METERS }
            if (!duplicate) kept += s
        }
        return kept
    }

    private fun element(e: JSONObject): StopPoint? {
        val type = e.optString("type")
        val id = e.optLong("id", -1)
        if (id < 0 || type !in setOf("node", "way", "relation")) return null
        val tags = e.optJSONObject("tags") ?: return null
        if (tags.optString("access") in setOf("private", "no")) return null
        val kind = kindOf(tags) ?: return null
        val name = nameOf(tags) ?: kind.label
        return if (type == "node") {
            if (!e.has("lat") || !e.has("lon")) return null
            StopPoint("node/$id", name, kind, e.getDouble("lat"), e.getDouble("lon"), StopConfig.POINT_RADIUS_METERS)
        } else {
            val b = e.optJSONObject("bounds") ?: return null
            val minLat = b.optDouble("minlat", Double.NaN)
            val minLon = b.optDouble("minlon", Double.NaN)
            val maxLat = b.optDouble("maxlat", Double.NaN)
            val maxLon = b.optDouble("maxlon", Double.NaN)
            if (listOf(minLat, minLon, maxLat, maxLon).any { it.isNaN() }) return null
            val lat = (minLat + maxLat) / 2
            val lon = (minLon + maxLon) / 2
            val width = GeoUtils.distanceMeters(lat, minLon, lat, maxLon)
            val height = GeoUtils.distanceMeters(minLat, lon, maxLat, lon)
            StopPoint("$type/$id", name, kind, lat, lon, StopConfig.areaRadius(width, height))
        }
    }

    /** [center] 에서 거점까지 가장 가까운 거리: 점은 그 점, 면은 경계 상자에서 가장 가까운 곳 (큰 공원 안에 있으면 0) */
    private fun nearestDistance(e: JSONObject, stop: StopPoint, center: LatLng): Double {
        val b = e.optJSONObject("bounds") ?: return stop.distanceTo(center)
        val (minLat, maxLat) = b.optDouble("minlat").let { a -> b.optDouble("maxlat").let { z -> minOf(a, z) to maxOf(a, z) } }
        val (minLon, maxLon) = b.optDouble("minlon").let { a -> b.optDouble("maxlon").let { z -> minOf(a, z) to maxOf(a, z) } }
        val lat = center.latitude.coerceIn(minLat, maxLat)
        val lon = center.longitude.coerceIn(minLon, maxLon)
        return GeoUtils.distanceMeters(center.latitude, center.longitude, lat, lon)
    }

    /** 태그로 거점 종류를 정한다. 여러 태그가 있으면 박물관 > 도서관 > 전망대 > 기념물 > 조형물 > 분수 > 공원 순. */
    internal fun kindOf(tags: JSONObject): StopKind? {
        val tourism = tags.optString("tourism")
        val amenity = tags.optString("amenity")
        val historic = tags.optString("historic")
        return when {
            tourism == "museum" -> StopKind.MUSEUM
            amenity == "library" -> StopKind.LIBRARY
            tourism == "viewpoint" -> StopKind.VIEWPOINT
            historic == "monument" || historic == "memorial" -> StopKind.MONUMENT
            tourism == "artwork" -> StopKind.ARTWORK
            amenity == "fountain" -> StopKind.FOUNTAIN
            tags.optString("leisure") == "park" -> StopKind.PARK
            else -> null
        }
    }

    /** 한국어 이름(name:ko)을 먼저 쓴다. 없으면 null (종류 이름으로 표시) */
    private fun nameOf(tags: JSONObject): String? =
        sequenceOf("name:ko", "name")
            .map { tags.optString(it).trim() }
            .firstOrNull { it.isNotEmpty() }
            ?.take(MAX_NAME)
}
