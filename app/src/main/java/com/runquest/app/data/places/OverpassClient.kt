package com.runquest.app.data.places

import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** 주변 거점(실제 장소)을 불러오는 곳. 테스트에서는 가짜로 바꾼다. */
fun interface PlacesSource {
    /** [center] 반경 [radiusMeters] 안의 거점 (가까운 순). 실패하면 예외를 던진다([PlacesException] 이면 화면에 그 이유를 보여 준다). */
    suspend fun fetch(center: LatLng, radiusMeters: Double): List<StopPoint>
}

/** 거점을 불러오지 못한 이유. [reason] 은 화면에 그대로 보여 줄 짧은 한국어 문장이다. */
class PlacesException(val reason: String, cause: Throwable? = null) : IOException(reason, cause)

/**
 * OpenStreetMap Overpass API(overpass-api.de)에서 거점을 불러온다.
 * 보내는 것은 쿼리(내 위치 주변 영역)와 앱 이름(User-Agent)뿐이고, 계정 정보는 보내지 않는다.
 *
 * 공개 서버라 바쁠 때는 요청을 거절(429)하거나 시간 초과(504)로 답하고, 처리 시간을 넘기면 200 과 함께
 * 오류 문구(remark)만 돌려주기도 한다. 그래서 한 서버가 실패하면 같은 운영 주체의 다른 서버([endpoints])로
 * 한 번씩 더 시도하고, 모두 실패하면 마지막 이유를 담아 [PlacesException] 을 던진다.
 */
class OverpassClient(
    private val userAgent: String,
    private val endpoints: List<String> = DEFAULT_ENDPOINTS,
    private val timeoutMillis: Int = 30_000,
) : PlacesSource {

    override suspend fun fetch(center: LatLng, radiusMeters: Double): List<StopPoint> = withContext(Dispatchers.IO) {
        val body = "data=" + URLEncoder.encode(OverpassParser.query(center, radiusMeters), "UTF-8")
        var last: PlacesException? = null
        for (endpoint in endpoints) {
            try {
                return@withContext OverpassParser.parse(request(endpoint, body), center, radiusMeters = radiusMeters)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = classify(e)
            }
        }
        throw last ?: PlacesException("거점 서버가 설정되지 않았어요")
    }

    private fun request(endpoint: String, body: String): String {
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
            if (code != HttpURLConnection.HTTP_OK) throw PlacesException(httpReason(code))
            return readLimited(conn)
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
                if (out.size() > MAX_RESPONSE_BYTES) throw PlacesException("거점 서버 응답이 너무 커요")
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        /** 같은 운영 주체(FOSSGIS)의 서버: 기본 주소가 바쁘면 개별 서버로 한 번씩 더 시도한다 */
        val DEFAULT_ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://lz4.overpass-api.de/api/interpreter",
            "https://z.overpass-api.de/api/interpreter",
        )
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024

        fun httpReason(code: Int): String = when (code) {
            429 -> "거점 서버에 요청이 많아요 (429)"
            502, 503, 504 -> "거점 서버가 바빠요 ($code)"
            else -> "거점 서버 응답 오류 ($code)"
        }

        /** 예외를 화면에 보여 줄 이유로 바꾼다 */
        fun classify(e: Throwable): PlacesException = when (e) {
            is PlacesException -> e
            is SocketTimeoutException -> PlacesException("거점 서버 응답 시간 초과", e)
            is UnknownHostException -> PlacesException("거점 서버 주소를 찾지 못했어요 (인터넷 연결 확인)", e)
            is SSLException -> PlacesException("거점 서버와 보안 연결을 만들지 못했어요", e)
            is ConnectException -> PlacesException("거점 서버에 연결하지 못했어요", e)
            is JSONException -> PlacesException("거점 서버 응답을 읽지 못했어요", e)
            is IOException -> PlacesException("거점 서버 연결이 끊겼어요", e)
            else -> PlacesException("거점을 불러오는 중 오류가 났어요", e)
        }
    }
}
