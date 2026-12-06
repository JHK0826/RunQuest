package com.runquest.app.data.places

import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 주변 거점(실제 장소)을 불러오는 곳. 테스트에서는 가짜로 바꾼다. */
fun interface PlacesSource {
    /** [center] 반경 [radiusMeters] 안의 거점 (가까운 순). 실패하면 예외를 던진다. */
    suspend fun fetch(center: LatLng, radiusMeters: Double): List<StopPoint>
}

/**
 * OpenStreetMap Overpass API(overpass-api.de)에서 거점을 불러온다.
 * 보내는 것은 쿼리(내 위치 주변 반경)와 앱 이름(User-Agent)뿐이고, 계정 정보는 보내지 않는다.
 */
class OverpassClient(
    private val userAgent: String,
    private val endpoint: String = DEFAULT_ENDPOINT,
    private val timeoutMillis: Int = 30_000,
) : PlacesSource {

    override suspend fun fetch(center: LatLng, radiusMeters: Double): List<StopPoint> = withContext(Dispatchers.IO) {
        val body = "data=" + URLEncoder.encode(OverpassParser.query(center, radiusMeters), "UTF-8")
        val conn = URL(endpoint).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.connectTimeout = timeoutMillis
            conn.readTimeout = timeoutMillis
            conn.setRequestProperty("User-Agent", userAgent)
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("Overpass 응답 $code")
            OverpassParser.parse(readLimited(conn), center)
        } finally {
            conn.disconnect()
        }
    }

    /** 응답을 최대 [MAX_RESPONSE_BYTES] 까지만 읽는다 (비정상적으로 큰 응답 방지) */
    private fun readLimited(conn: HttpURLConnection): String {
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_RESPONSE_BYTES) throw IOException("Overpass 응답이 너무 큽니다")
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://overpass-api.de/api/interpreter"
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
    }
}
