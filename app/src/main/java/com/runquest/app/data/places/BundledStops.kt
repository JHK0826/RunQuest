package com.runquest.app.data.places

import com.runquest.app.domain.GeoUtils
import com.runquest.app.domain.StopConfig
import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** 주변 거점(실제 장소)을 찾는 곳. 테스트에서는 가짜로 바꾼다. */
fun interface PlacesSource {
    /** [center] 반경 [radiusMeters] 안의 거점 (가까운 순). 실패하면 예외를 던진다([PlacesException] 이면 화면에 그 이유를 보여 준다). */
    suspend fun fetch(center: LatLng, radiusMeters: Double): List<StopPoint>
}

/** 거점을 찾지 못한 이유. [reason] 은 화면에 그대로 보여 줄 짧은 한국어 문장이다. */
open class PlacesException(val reason: String, cause: Throwable? = null) : IOException(reason, cause)

/** 앱에 든 거점 데이터의 범위(한국) 밖이다 */
class OutsideCoverageException : PlacesException("이 지역은 거점 데이터가 없어요 (한국만 지원)")

/**
 * 앱에 들어 있는 거점 데이터 (assets/[ASSET], [tools/build_stops.py] 로 OpenStreetMap 한국 추출본에서 만듦).
 * 위치를 어디에도 보내지 않고 기기 안에서만 찾는다.
 *
 * 파일 형식 (gzip, 빅 엔디언):
 * - "RQST", u8 형식 버전(1), u16 길이 + UTF-8 기준일, 범위 i32×4 (남·서·북·동, 도×1e6), i32 개수
 * - 거점마다: u8 요소 종류(0 점, 1 길, 2 관계), i64 OSM ID, u8 거점 종류([KIND_CODES] 순서), i32 위도, i32 경도(도×1e6),
 *   u8 방문 반경(m), 점이 아니면 경계 상자 i32×4, u16 길이 + UTF-8 이름(없으면 빈 문자열)
 * - 거점은 위도 순으로 정렬돼 있다 (위도 범위를 이분 탐색으로 찾는다)
 */
class BundledStops private constructor(
    /** 데이터 기준일 (OpenStreetMap 추출 시점, 예 "2026-12-06"). 모르면 빈 문자열 */
    val date: String,
    private val coverage: IntArray,
    private val lat: IntArray,
    private val lon: IntArray,
    private val kind: ByteArray,
    private val radius: ByteArray,
    private val type: ByteArray,
    private val osmId: LongArray,
    /** 면 거점의 경계 상자 시작 위치 ([boxes] 안, 점이면 -1) */
    private val boxAt: IntArray,
    private val boxes: IntArray,
    private val names: Array<String>,
) {
    val size: Int get() = lat.size

    /** [p] 가 데이터 범위 안인가 */
    fun covers(p: LatLng): Boolean {
        val la = e6(p.latitude)
        val lo = e6(p.longitude)
        return la in coverage[0]..coverage[2] && lo in coverage[1]..coverage[3]
    }

    /**
     * [center] 반경 [radiusMeters] 안의 거점을 가까운 순으로 최대 [max] 곳.
     * 면 거점은 경계 상자에서 가장 가까운 곳으로 판단한다(큰 공원 안에 있으면 들어간다).
     * 이름이 같은 같은 종류의 거점이 [DUPLICATE_METERS] 보다 가까우면 하나로 본다(점과 건물로 두 번 그려진 도서관 등).
     */
    fun near(center: LatLng, radiusMeters: Double, max: Int = StopConfig.MAX_STOPS): List<StopPoint> {
        val dLat = radiusMeters / METERS_PER_DEGREE
        // 큰 면 거점은 중심이 반경보다 멀 수 있으니 위도 범위를 넉넉히 잡고, 아래에서 정확히 거른다
        val from = lowerBound(e6(center.latitude - dLat - AREA_MARGIN_DEGREES))
        val to = lowerBound(e6(center.latitude + dLat + AREA_MARGIN_DEGREES) + 1)
        val found = ArrayList<Pair<StopPoint, Double>>()
        for (i in from until to) {
            if (nearestDistance(i, center) > radiusMeters) continue
            val stop = stopAt(i)
            found += stop to stop.distanceTo(center)
        }
        found.sortBy { it.second }
        val kept = ArrayList<StopPoint>()
        for ((s, _) in found) {
            if (kept.size >= max) break
            val duplicate = kept.any { it.kind == s.kind && it.name == s.name && it.distanceTo(s.latLng) < DUPLICATE_METERS }
            if (!duplicate) kept += s
        }
        return kept
    }

    private fun stopAt(i: Int): StopPoint {
        val k = KIND_CODES[kind[i].toInt()]
        val prefix = when (type[i].toInt()) {
            TYPE_NODE -> "node"
            TYPE_WAY -> "way"
            else -> "relation"
        }
        return StopPoint(
            id = "$prefix/${osmId[i]}",
            name = names[i].ifEmpty { k.label },
            kind = k,
            latitude = lat[i] / 1e6,
            longitude = lon[i] / 1e6,
            radiusMeters = (radius[i].toInt() and 0xFF).toDouble(),
        )
    }

    /** [center] 에서 거점까지 가장 가까운 거리: 점은 그 점, 면은 경계 상자에서 가장 가까운 곳 */
    private fun nearestDistance(i: Int, center: LatLng): Double {
        val b = boxAt[i]
        if (b < 0) return GeoUtils.distanceMeters(center.latitude, center.longitude, lat[i] / 1e6, lon[i] / 1e6)
        val la = center.latitude.coerceIn(boxes[b] / 1e6, boxes[b + 2] / 1e6)
        val lo = center.longitude.coerceIn(boxes[b + 1] / 1e6, boxes[b + 3] / 1e6)
        return GeoUtils.distanceMeters(center.latitude, center.longitude, la, lo)
    }

    /** 위도가 [value] 이상인 첫 거점의 위치 */
    private fun lowerBound(value: Int): Int {
        var lo = 0
        var hi = lat.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (lat[mid] < value) lo = mid + 1 else hi = mid
        }
        return lo
    }

    companion object {
        const val ASSET = "stops_kr.bin"
        private const val FORMAT_VERSION = 1
        private const val TYPE_NODE = 0
        private const val TYPE_WAY = 1
        private const val TYPE_RELATION = 2

        /** 파일의 거점 종류 코드 → [StopKind] (tools/build_stops.py 의 KINDS 와 같은 순서) */
        val KIND_CODES = listOf(
            StopKind.PARK, StopKind.MONUMENT, StopKind.ARTWORK, StopKind.LIBRARY,
            StopKind.VIEWPOINT, StopKind.MUSEUM, StopKind.FOUNTAIN,
        )

        /** 이름이 같은 같은 종류의 거점이 이보다 가까우면 하나로 본다 */
        private const val DUPLICATE_METERS = 60.0
        private const val METERS_PER_DEGREE = 111_195.0

        /** 큰 면 거점(공원)을 놓치지 않으려고 위도 범위에 더하는 여유 (약 5.5 km) */
        private const val AREA_MARGIN_DEGREES = 0.05

        private fun e6(v: Double): Int = Math.round(v * 1_000_000).toInt()

        /** gzip 으로 압축된 데이터 파일을 읽는다. 형식이 맞지 않으면 [IOException] */
        fun read(input: InputStream): BundledStops = DataInputStream(GZIPInputStream(input).buffered()).use { d ->
            val magic = ByteArray(4).also { d.readFully(it) }
            if (!magic.contentEquals("RQST".toByteArray())) throw IOException("거점 데이터 형식이 아닙니다")
            val version = d.readUnsignedByte()
            if (version != FORMAT_VERSION) throw IOException("거점 데이터 형식 버전 $version 을 읽을 수 없습니다")
            val date = readText(d)
            val coverage = IntArray(4) { d.readInt() }
            val n = d.readInt()
            if (n < 0) throw IOException("거점 수가 잘못됐습니다")
            val lat = IntArray(n)
            val lon = IntArray(n)
            val kind = ByteArray(n)
            val radius = ByteArray(n)
            val type = ByteArray(n)
            val osmId = LongArray(n)
            val boxAt = IntArray(n)
            var boxes = IntArray(1024)
            var boxCount = 0
            val names = arrayOfNulls<String>(n)
            for (i in 0 until n) {
                val t = d.readUnsignedByte()
                if (t > TYPE_RELATION) throw IOException("요소 종류 $t 이 잘못됐습니다")
                type[i] = t.toByte()
                osmId[i] = d.readLong()
                val k = d.readUnsignedByte()
                if (k >= KIND_CODES.size) throw IOException("거점 종류 $k 이 잘못됐습니다")
                kind[i] = k.toByte()
                lat[i] = d.readInt()
                lon[i] = d.readInt()
                radius[i] = d.readUnsignedByte().toByte()
                if (t == TYPE_NODE) {
                    boxAt[i] = -1
                } else {
                    if (boxCount + 4 > boxes.size) boxes = boxes.copyOf(boxes.size * 2)
                    boxAt[i] = boxCount
                    repeat(4) { boxes[boxCount++] = d.readInt() }
                }
                names[i] = readText(d)
                if (i > 0 && lat[i] < lat[i - 1]) throw IOException("거점이 위도 순으로 정렬돼 있지 않습니다")
            }
            @Suppress("UNCHECKED_CAST")
            BundledStops(date, coverage, lat, lon, kind, radius, type, osmId, boxAt, boxes.copyOf(boxCount), names as Array<String>)
        }

        private fun readText(d: DataInputStream): String {
            val bytes = ByteArray(d.readUnsignedShort())
            d.readFully(bytes)
            return String(bytes, Charsets.UTF_8)
        }
    }
}

/**
 * 앱에 든 거점 데이터에서 주변 거점을 찾는다. 처음 부를 때 한 번 읽어 메모리에 둔다.
 * @param open 데이터 파일을 연다 (앱에서는 assets). 파일이 없으면 null
 */
class BundledStopsSource(private val open: () -> InputStream?) : PlacesSource {
    @Volatile private var data: BundledStops? = null

    override suspend fun fetch(center: LatLng, radiusMeters: Double): List<StopPoint> = withContext(Dispatchers.IO) {
        val stops = load()
        if (!stops.covers(center)) throw OutsideCoverageException()
        stops.near(center, radiusMeters)
    }

    private fun load(): BundledStops = data ?: synchronized(this) {
        data ?: run {
            val input = try {
                open()
            } catch (e: IOException) {
                null
            } ?: throw PlacesException("이 빌드에는 거점 데이터가 없어요")
            try {
                BundledStops.read(input)
            } catch (e: IOException) {
                throw PlacesException("거점 데이터를 읽지 못했어요", e)
            }.also { data = it }
        }
    }
}
