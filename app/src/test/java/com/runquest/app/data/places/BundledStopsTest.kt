package com.runquest.app.data.places

import com.runquest.app.domain.StopKind
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.zip.GZIPOutputStream

/**
 * 앱에 든 거점 데이터 읽기·주변 찾기.
 * stops_sample.bin 은 tools/build_stops.py 가 stops_sample.osm 으로 만든 파일이다(스크립트와 앱의 형식이 맞는지 확인).
 */
class BundledStopsTest {
    private val center = LatLng(37.5, 127.0)

    private fun sample(): BundledStops =
        BundledStops.read(javaClass.classLoader!!.getResourceAsStream("stops_sample.bin")!!)

    @Test
    fun readsTheFileMadeByTheBuildScript() {
        val data = sample()
        assertEquals("2026-12-07", data.date)
        // 출입 제한 분수, 이름 없는 공원(way/101), 빵집은 스크립트에서 빠졌다
        assertEquals(4, data.size)
        assertTrue(data.covers(center))
        assertFalse("추출본 범위(37~38°N, 126.5~127.5°E) 밖", data.covers(LatLng(35.1, 129.0)))
    }

    @Test
    fun nearestFirstWithKindNameAndRadius() {
        val stops = sample().near(center, 2_000.0)
        assertEquals(listOf("node/1", "node/3", "relation/300", "way/100"), stops.map { it.id })
        assertEquals(listOf(StopKind.ARTWORK, StopKind.MONUMENT, StopKind.PARK, StopKind.PARK), stops.map { it.kind })
        // 한국어 이름을 먼저, 이름이 없으면 종류 이름
        assertEquals(listOf("스프링", "기념물", "큰공원", "작은공원"), stops.map { it.name })
        // 점은 40 m, 면은 짧은 변의 절반(작은공원: 세로 111 m → 56 m), 큰 공원은 120 m 로 자른다
        assertEquals(listOf(40.0, 40.0, 120.0, 56.0), stops.map { it.radiusMeters })
        assertEquals(37.5105, stops[3].latitude, 1e-9)
        assertEquals(127.011, stops[3].longitude, 1e-9)
    }

    @Test
    fun areasCountByTheirNearestEdge() {
        // 300 m: 큰공원은 중심이 710 m 떨어져 있지만 내 위치를 덮고 있어 들어가고, 작은공원(1.4 km)은 빠진다
        assertEquals(listOf("node/1", "node/3", "relation/300"), sample().near(center, 300.0).map { it.id })
        // 큰공원 경계에서 1.4 km 떨어진 곳에서는 아무것도 없다
        assertTrue(sample().near(LatLng(37.53, 127.03), 500.0).isEmpty())
        assertEquals(listOf("node/1"), sample().near(center, 2_000.0, max = 1).map { it.id })
    }

    @Test
    fun duplicatesWithTheSameNameAndKindAreMerged() {
        val data = BundledStops.read(
            file(
                Rec(0, 1, 3, 37.5, 127.0, name = "시립도서관"),
                // 같은 도서관이 건물(길)로도 그려져 있다 (30 m 거리)
                Rec(1, 2, 3, 37.50027, 127.0, box = doubleArrayOf(37.5002, 126.9999, 37.5003, 127.0001), name = "시립도서관"),
                Rec(0, 3, 6, 37.5005, 127.0, name = "시립도서관"), // 이름은 같아도 분수라 다른 거점
            ),
        )
        assertEquals(listOf("node/1", "node/3"), data.near(center, 1_000.0).map { it.id })
    }

    @Test
    fun brokenFilesAreRejected() {
        fun fails(bytes: ByteArray) = runCatching { BundledStops.read(ByteArrayInputStream(bytes)) }.exceptionOrNull() is IOException
        assertTrue("gzip 이 아님", fails("hello".toByteArray()))
        assertTrue("형식 표시가 다름", fails(gzip { it.writeBytes("NOPE") }))
        assertTrue("위도 순이 아님", fails(file(Rec(0, 1, 0, 37.6, 127.0), Rec(0, 2, 0, 37.5, 127.0)).readBytes()))
        assertTrue("거점 종류 코드가 범위 밖", fails(file(Rec(0, 1, 9, 37.5, 127.0)).readBytes()))
        val cut = file(Rec(0, 1, 0, 37.5, 127.0, name = "공원")).readBytes()
        assertTrue("중간에 끊긴 파일", fails(gzip { it.write(ungzip(cut).copyOf(40)) }))
    }

    @Test
    fun sourceSaysWhenOutsideKoreaOrWithoutData() = runBlocking {
        val source = BundledStopsSource { javaClass.classLoader!!.getResourceAsStream("stops_sample.bin") }
        assertEquals(4, source.fetch(center, 2_000.0).size)
        val outside = runCatching { source.fetch(LatLng(35.68, 139.76), 2_000.0) }.exceptionOrNull()
        assertTrue(outside is OutsideCoverageException)

        val missing = runCatching { BundledStopsSource { null }.fetch(center, 2_000.0) }.exceptionOrNull()
        assertEquals("이 빌드에는 거점 데이터가 없어요", (missing as PlacesException).reason)
        val broken = runCatching { BundledStopsSource { ByteArrayInputStream(ByteArray(3)) }.fetch(center, 2_000.0) }.exceptionOrNull()
        assertEquals("거점 데이터를 읽지 못했어요", (broken as PlacesException).reason)
    }

    // --- 테스트용 파일 만들기 (형식은 BundledStops 주석과 tools/build_stops.py) ---

    private class Rec(
        val type: Int,
        val id: Long,
        val kind: Int,
        val lat: Double,
        val lon: Double,
        val radius: Int = 40,
        val box: DoubleArray? = null,
        val name: String = "",
    )

    private fun e6(v: Double) = Math.round(v * 1_000_000).toInt()

    private fun gzip(write: (DataOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(GZIPOutputStream(bytes)).use(write)
        return bytes.toByteArray()
    }

    private fun ungzip(bytes: ByteArray): ByteArray = java.util.zip.GZIPInputStream(ByteArrayInputStream(bytes)).readBytes()

    private fun file(vararg recs: Rec): ByteArrayInputStream = ByteArrayInputStream(
        gzip { d ->
            d.writeBytes("RQST")
            d.writeByte(1)
            "2026-12-07".toByteArray().let { d.writeShort(it.size); d.write(it) }
            listOf(37.0, 126.5, 38.0, 127.5).forEach { d.writeInt(e6(it)) }
            d.writeInt(recs.size)
            recs.forEach { r ->
                d.writeByte(r.type)
                d.writeLong(r.id)
                d.writeByte(r.kind)
                d.writeInt(e6(r.lat))
                d.writeInt(e6(r.lon))
                d.writeByte(r.radius)
                if (r.type != 0) r.box!!.forEach { d.writeInt(e6(it)) }
                r.name.toByteArray().let { d.writeShort(it.size); d.write(it) }
            }
        },
    )
}
