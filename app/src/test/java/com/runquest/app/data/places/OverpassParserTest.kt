package com.runquest.app.data.places

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.domain.StopConfig
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.model.LatLng
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Overpass 응답 읽기: 종류·이름·면 반경·출입 제한·중복·가까운 순 (org.json 이라 Robolectric) */
@RunWith(AndroidJUnit4::class)
class OverpassParserTest {
    private val center = LatLng(37.5, 127.0)

    /** 중심(37.5, 127.0)에서 북쪽으로 0 m, 111 m, 222 m … 에 놓인 거점과 거점이 아닌 요소 */
    private val response = """
        {
          "version": 0.6,
          "elements": [
            {"type": "node", "id": 2, "lat": 37.5030, "lon": 127.0, "tags": {"historic": "memorial"}},
            {"type": "node", "id": 1, "lat": 37.5020, "lon": 127.0, "tags": {"tourism": "artwork", "name": "Spring", "name:ko": "스프링"}},
            {"type": "node", "id": 5, "lat": 37.5000, "lon": 127.0, "tags": {"tourism": "museum", "amenity": "library", "name": "복합관"}},
            {"type": "way", "id": 10, "bounds": {"minlat": 37.5005, "minlon": 126.9995, "maxlat": 37.5015, "maxlon": 127.0005},
             "tags": {"leisure": "park", "name": "작은공원"}},
            {"type": "node", "id": 4, "lat": 37.5040, "lon": 127.0, "tags": {"amenity": "library", "name": "시립도서관"}},
            {"type": "way", "id": 11, "bounds": {"minlat": 37.50415, "minlon": 126.99995, "maxlat": 37.50425, "maxlon": 127.00005},
             "tags": {"amenity": "library", "building": "yes", "name": "시립도서관"}},
            {"type": "relation", "id": 20, "bounds": {"minlat": 37.49, "minlon": 126.99, "maxlat": 37.52, "maxlon": 127.02},
             "tags": {"leisure": "park", "name": "큰공원"}},
            {"type": "node", "id": 3, "lat": 37.5050, "lon": 127.0, "tags": {"amenity": "fountain", "name": "정원 분수", "access": "private"}},
            {"type": "way", "id": 12, "tags": {"leisure": "park", "name": "경계 없음"}},
            {"type": "node", "id": 6, "tags": {"tourism": "artwork"}},
            {"type": "node", "id": 7, "lat": 37.5060, "lon": 127.0, "tags": {"shop": "bakery", "name": "빵집"}},
            {"type": "node", "id": 8, "lat": 37.5070, "lon": 127.0},
            {"type": "node", "id": 1, "lat": 37.5020, "lon": 127.0, "tags": {"tourism": "artwork", "name": "Spring"}}
          ]
        }
    """.trimIndent()

    @Test
    fun parsesStopsNearestFirstWithKindNameAndRadius() {
        val stops = OverpassParser.parse(response, center)
        assertEquals(listOf("node/5", "way/10", "node/1", "node/2", "node/4", "relation/20"), stops.map { it.id })
        assertEquals(
            listOf(StopKind.MUSEUM, StopKind.PARK, StopKind.ARTWORK, StopKind.MONUMENT, StopKind.LIBRARY, StopKind.PARK),
            stops.map { it.kind },
        )
        // 한국어 이름을 먼저, 이름이 없으면 종류 이름
        assertEquals(listOf("복합관", "작은공원", "스프링", "기념물", "시립도서관", "큰공원"), stops.map { it.name })

        // 점은 40 m, 면은 짧은 변의 절반(작은공원: 가로 88 m → 44 m), 큰 공원은 120 m 로 자른다
        val park = stops[1]
        assertEquals(37.5010, park.latitude, 1e-9)
        assertEquals(127.0, park.longitude, 1e-9)
        assertEquals(44.1, park.radiusMeters, 0.5)
        assertEquals(StopConfig.POINT_RADIUS_METERS, stops[0].radiusMeters, 0.0)
        assertEquals(StopConfig.AREA_MAX_RADIUS_METERS, stops[5].radiusMeters, 0.0)
    }

    @Test
    fun skipsPrivateBrokenAndDuplicatePlaces() {
        val ids = OverpassParser.parse(response, center).map { it.id }
        assertTrue("출입 제한", "node/3" !in ids)
        assertTrue("경계 상자 없는 면", "way/12" !in ids)
        assertTrue("좌표 없는 점", "node/6" !in ids)
        assertTrue("거점 종류가 아님", "node/7" !in ids && "node/8" !in ids)
        assertTrue("점과 건물로 두 번 그려진 같은 도서관은 하나만", "way/11" !in ids)
        assertEquals("같은 요소는 한 번만", 1, ids.count { it == "node/1" })
    }

    @Test
    fun keepsOnlyTheNearestUpToMax() {
        assertEquals(listOf("node/5", "way/10", "node/1"), OverpassParser.parse(response, center, max = 3).map { it.id })
        assertTrue(OverpassParser.parse("{}", center).isEmpty())
        assertTrue(OverpassParser.parse("""{"elements": []}""", center).isEmpty())
        val error = runCatching { OverpassParser.parse("<html>busy</html>", center) }.exceptionOrNull()
        assertTrue("JSON 이 아니면 예외 (저장된 목록을 계속 쓴다)", error is JSONException)
    }

    @Test
    fun kindPriorityWhenTagsOverlap() {
        fun kind(vararg tags: Pair<String, String>) = OverpassParser.kindOf(JSONObject(tags.toMap()))
        assertEquals(StopKind.MUSEUM, kind("tourism" to "museum", "amenity" to "library"))
        assertEquals(StopKind.LIBRARY, kind("amenity" to "library", "leisure" to "park"))
        assertEquals(StopKind.VIEWPOINT, kind("tourism" to "viewpoint", "historic" to "monument"))
        assertEquals(StopKind.MONUMENT, kind("historic" to "monument", "tourism" to "artwork"))
        assertEquals(StopKind.ARTWORK, kind("tourism" to "artwork", "amenity" to "fountain"))
        assertEquals(StopKind.FOUNTAIN, kind("amenity" to "fountain", "leisure" to "park"))
        assertEquals(StopKind.PARK, kind("leisure" to "park"))
        assertNull(kind("historic" to "castle"))
    }

    @Test
    fun queryAsksABoundingBoxAroundTheCenterForEveryKind() {
        val q = OverpassParser.query(LatLng(37.5, 127.0), 2_000.0)
        assertTrue(q.startsWith("[out:json]"))
        // 반경 2 km 를 덮는 전역 경계 상자 (위도 ±0.017986°, 위도 37.5° 에서 경도 ±0.022671°). 소수점은 항상 '.'
        assertTrue(q, q.contains("[bbox:37.482014,126.977329,37.517986,127.022671]"))
        assertTrue("문장마다 원 필터를 걸지 않는다 (서버 부담)", !q.contains("around:"))
        listOf("artwork", "viewpoint", "museum", "monument", "memorial", "library", "fountain", "leisure=park").forEach {
            assertTrue(it, q.contains(it))
        }
        // 면은 꼭짓점 없이 경계 상자만 받는다
        assertTrue(q.contains(".areas out tags bb"))
    }

    @Test
    fun dropsPlacesOutsideTheRadius() {
        // 반경 150 m: node/5(0 m)·way/10(경계까지 56 m)는 남고, node/1(222 m)·node/2·node/4 는 빠진다.
        // 큰공원(relation/20)은 중심이 700 m 넘게 떨어져 있지만 내 위치를 덮고 있어(거리 0) 남는다
        // (면은 반경 120 m 로 잘라 판정하지만, 범위 안에 있는지는 경계 상자로 본다)
        val ids = OverpassParser.parse(response, center, radiusMeters = 150.0).map { it.id }
        assertEquals(listOf("node/5", "way/10", "relation/20"), ids)
    }

    @Test
    fun serverRuntimeErrorIsAFailureNotAnEmptyList() {
        val timedOut = """{"elements": [], "remark": "runtime error: Query timed out in \"query\" at line 3 after 21 seconds."}"""
        val e = runCatching { OverpassParser.parse(timedOut, center) }.exceptionOrNull()
        assertTrue("시간 초과 응답은 빈 목록으로 저장하지 않는다", e is PlacesException)
        assertEquals("거점 서버 처리 시간 초과", (e as PlacesException).reason)
        val memory = """{"elements": [{"type": "node", "id": 1, "lat": 37.5, "lon": 127.0, "tags": {"tourism": "artwork"}}],
            "remark": "runtime error: Query run out of memory using about 2048 MB of RAM."}"""
        assertTrue(runCatching { OverpassParser.parse(memory, center) }.exceptionOrNull() is PlacesException)
        // 오류가 아닌 안내 문구는 그대로 읽는다
        assertEquals(1, OverpassParser.parse("""{"elements": [{"type": "node", "id": 1, "lat": 37.5, "lon": 127.0, "tags": {"tourism": "artwork"}}], "remark": "note"}""", center).size)
    }
}
