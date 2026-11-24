package com.runquest.app.domain

import com.runquest.app.domain.model.LatLng
import kotlin.math.roundToLong

/**
 * Google Encoded Polyline Algorithm (정밀도 1e-5).
 * 경로 좌표를 짧은 문자열로 바꿔 Firestore 문서(1MB 제한)에 저장할 때 쓴다.
 * https://developers.google.com/maps/documentation/utilities/polylinealgorithm
 */
object PolylineCodec {
    private const val FACTOR = 1e5

    fun encode(points: List<LatLng>): String {
        val sb = StringBuilder()
        var prevLat = 0L
        var prevLng = 0L
        for (p in points) {
            val lat = (p.latitude * FACTOR).roundToLong()
            val lng = (p.longitude * FACTOR).roundToLong()
            encodeValue(lat - prevLat, sb)
            encodeValue(lng - prevLng, sb)
            prevLat = lat
            prevLng = lng
        }
        return sb.toString()
    }

    fun decode(encoded: String): List<LatLng> {
        val result = ArrayList<LatLng>()
        var index = 0
        var lat = 0L
        var lng = 0L
        while (index < encoded.length) {
            val (dLat, i1) = decodeValue(encoded, index)
            val (dLng, i2) = decodeValue(encoded, i1)
            index = i2
            lat += dLat
            lng += dLng
            result += LatLng(lat / FACTOR, lng / FACTOR)
        }
        return result
    }

    private fun encodeValue(value: Long, sb: StringBuilder) {
        var v = if (value < 0) (value shl 1).inv() else value shl 1
        while (v >= 0x20) {
            sb.append(((0x20 or (v and 0x1f).toInt()) + 63).toChar())
            v = v shr 5
        }
        sb.append((v + 63).toInt().toChar())
    }

    private fun decodeValue(s: String, start: Int): Pair<Long, Int> {
        var result = 0L
        var shift = 0
        var i = start
        while (true) {
            require(i < s.length) { "잘못된 polyline 문자열" }
            val b = s[i++].code - 63
            result = result or ((b and 0x1f).toLong() shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val value = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        return value to i
    }
}
