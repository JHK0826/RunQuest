package com.runquest.app.data.places

import com.runquest.app.domain.StopKind
import com.runquest.app.domain.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 앱에 실제로 든 한국 거점 데이터(assets/stops_kr.bin)가 읽히고 쓸 만한지 */
class BundledStopsAssetTest {
    private val data: BundledStops by lazy {
        // 단위 테스트는 app 모듈 폴더에서 돈다
        val file = listOf("src/main/assets", "app/src/main/assets").map { File(it, BundledStops.ASSET) }.first { it.isFile }
        file.inputStream().use(BundledStops::read)
    }

    private val seoulCityHall = LatLng(37.5663, 126.9779)

    @Test
    fun coversKoreaOnly() {
        assertTrue("거점이 충분히 들어 있다 (${data.size})", data.size > 10_000)
        assertTrue("기준일 ${data.date}", data.date.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
        listOf(seoulCityHall, LatLng(35.1796, 129.0756), LatLng(33.4996, 126.5312), LatLng(37.8813, 127.7298)).forEach {
            assertTrue("서울·부산·제주·춘천 $it", data.covers(it))
        }
        listOf(LatLng(35.6812, 139.7671), LatLng(40.7128, -74.0060), LatLng(39.9042, 116.4074)).forEach {
            assertFalse("도쿄·뉴욕·베이징 $it", data.covers(it))
        }
    }

    @Test
    fun findsPlacesAroundSeoulCityHall() {
        val stops = data.near(seoulCityHall, 2_000.0)
        assertTrue("서울시청 주변 2 km 거점 ${stops.size}곳", stops.size >= 30)
        assertTrue(stops.zipWithNext().all { (a, b) -> a.distanceTo(seoulCityHall) <= b.distanceTo(seoulCityHall) })
        assertTrue("여러 종류", stops.map { it.kind }.toSet().containsAll(listOf(StopKind.PARK, StopKind.MUSEUM, StopKind.MONUMENT)))
        assertEquals("ID 는 겹치지 않는다", stops.size, stops.map { it.id }.toSet().size)
        assertTrue("ID 에 체크포인트 구분자가 없다", stops.none { '|' in it.id || ';' in it.id })
        assertTrue("반경 40~120 m", stops.all { it.radiusMeters in 40.0..120.0 })
    }
}
