package com.runquest.app.data.places

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.runquest.app.domain.model.LatLng
import kotlinx.coroutines.runBlocking
import org.json.JSONException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Overpass 요청: 한 서버가 바쁘거나(429·504) 처리 시간을 넘기면(200 + remark) 다음 서버로 넘어가고,
 * 모두 실패하면 화면에 보여 줄 이유를 담아 실패한다. 실제 서버 대신 기기 안 HTTP 서버를 쓴다.
 */
@RunWith(AndroidJUnit4::class)
class OverpassClientTest {
    private lateinit var server: ServerSocket
    private val hits = CopyOnWriteArrayList<String>()
    private val bodies = CopyOnWriteArrayList<String>()

    private val ok = """{"elements": [{"type": "node", "id": 7, "lat": 37.5, "lon": 127.0, "tags": {"amenity": "library", "name": "시립도서관"}}]}"""
    private val timedOut = """{"elements": [], "remark": "runtime error: Query timed out in \"query\" at line 3 after 21 seconds."}"""

    /** 경로별 응답 (상태 코드, 본문) */
    private val routes = mapOf(
        "/busy" to (429 to "rate_limited"),
        "/gateway" to (504 to "<html>504</html>"),
        "/timeout" to (200 to timedOut),
        "/ok" to (200 to ok),
    )

    /** 아주 작은 HTTP/1.1 서버 (요청 한 번에 연결 하나). 안드로이드 테스트 클래스패스에는 JDK 내장 서버가 없다. */
    @Before
    fun setUp() {
        server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        Thread {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                runCatching { socket.use(::serve) }
            }
        }.apply { isDaemon = true }.start()
    }

    private fun serve(socket: Socket) {
        val input = socket.getInputStream().buffered()
        fun line(): String = buildString {
            while (true) {
                val c = input.read()
                if (c < 0 || c == '\n'.code) break
                if (c != '\r'.code) append(c.toChar())
            }
        }
        val path = line().split(' ').getOrElse(1) { "/" }
        var length = 0
        while (true) {
            val header = line()
            if (header.isEmpty()) break
            if (header.lowercase().startsWith("content-length:")) length = header.substringAfter(':').trim().toInt()
        }
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) break
            read += n
        }
        hits += path
        bodies += String(body, Charsets.UTF_8)
        val (code, text) = routes[path] ?: (404 to "")
        val bytes = text.toByteArray(Charsets.UTF_8)
        val out = socket.getOutputStream()
        out.write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(bytes)
        out.flush()
    }

    @After
    fun tearDown() = server.close()

    private fun url(path: String) = "http://127.0.0.1:${server.localPort}$path"

    private fun client(vararg paths: String) = OverpassClient("test-agent", paths.map(::url), timeoutMillis = 5_000)

    @Test
    fun fallsBackToTheNextServerWhenBusyOrTimedOut() = runBlocking {
        val stops = client("/busy", "/timeout", "/ok").fetch(LatLng(37.5, 127.0), 2_000.0)
        assertEquals(listOf("node/7"), stops.map { it.id })
        assertEquals(listOf("/busy", "/timeout", "/ok"), hits)
        assertTrue("쿼리를 data= 로 보낸다", bodies.all { it.startsWith("data=") })
    }

    @Test
    fun firstServerAnsweringStopsTheSearch() = runBlocking {
        client("/ok", "/busy").fetch(LatLng(37.5, 127.0), 2_000.0)
        assertEquals(listOf("/ok"), hits)
    }

    @Test
    fun whenEveryServerFailsTheLastReasonIsShown() = runBlocking {
        val e = runCatching { client("/timeout", "/gateway").fetch(LatLng(37.5, 127.0), 2_000.0) }.exceptionOrNull()
        assertTrue(e is PlacesException)
        assertEquals("거점 서버가 바빠요 (504)", (e as PlacesException).reason)
        assertEquals(listOf("/timeout", "/gateway"), hits)

        val busy = runCatching { client("/busy").fetch(LatLng(37.5, 127.0), 2_000.0) }.exceptionOrNull() as PlacesException
        assertEquals("거점 서버에 요청이 많아요 (429)", busy.reason)
    }

    @Test
    fun errorsBecomeShortReasons() {
        assertEquals("거점 서버 응답 시간 초과", OverpassClient.classify(SocketTimeoutException()).reason)
        assertEquals("거점 서버 주소를 찾지 못했어요 (인터넷 연결 확인)", OverpassClient.classify(UnknownHostException()).reason)
        assertEquals("거점 서버 응답을 읽지 못했어요", OverpassClient.classify(JSONException("not json")).reason)
        assertEquals("거점 서버 응답 오류 (400)", OverpassClient.httpReason(400))
        assertEquals("거점 서버가 바빠요 (503)", OverpassClient.httpReason(503))
    }

    @Test
    fun defaultServersAreAllOverpassApiDe() {
        // 개인정보 처리방침에 적은 곳(overpass-api.de)으로만 보낸다
        assertTrue(OverpassClient.DEFAULT_ENDPOINTS.all { it.startsWith("https://") && it.substringAfter("://").substringBefore('/').endsWith("overpass-api.de") })
    }
}
