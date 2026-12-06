package com.runquest.app.data.places

import com.runquest.app.domain.StopKind
import com.runquest.app.domain.StopPoint
import com.runquest.app.domain.model.LatLng
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 불러온 거점 목록을 기기에 저장한다 (다시 불러오는 횟수를 줄이고, 네트워크가 없을 때도 쓰게).
 * 파일은 noBackupFilesDir 에 두어 기기 자동 백업에 들어가지 않는다. 언제든 다시 만들 수 있는 데이터다.
 */
class StopCache(private val file: File) {

    /** 저장된 목록: 불러온 중심과 시각, 거점 */
    data class Entry(val center: LatLng, val fetchedAt: Long, val stops: List<StopPoint>)

    /** 저장된 목록. 없거나 읽을 수 없으면 null */
    fun read(): Entry? = runCatching {
        if (!file.isFile) return null
        val o = JSONObject(file.readText())
        if (o.optInt("v") != VERSION) return null
        val arr = o.getJSONArray("stops")
        val stops = (0 until arr.length()).mapNotNull { i ->
            val s = arr.getJSONObject(i)
            val kind = StopKind.fromName(s.optString("kind")) ?: return@mapNotNull null
            StopPoint(s.getString("id"), s.getString("name"), kind, s.getDouble("lat"), s.getDouble("lng"), s.getDouble("r"))
        }
        Entry(LatLng(o.getDouble("lat"), o.getDouble("lng")), o.getLong("at"), stops)
    }.getOrNull()

    fun write(entry: Entry) {
        val arr = JSONArray()
        entry.stops.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("kind", s.kind.name)
                    .put("lat", s.latitude)
                    .put("lng", s.longitude)
                    .put("r", s.radiusMeters),
            )
        }
        val o = JSONObject()
            .put("v", VERSION)
            .put("lat", entry.center.latitude)
            .put("lng", entry.center.longitude)
            .put("at", entry.fetchedAt)
            .put("stops", arr)
        file.parentFile?.mkdirs()
        // 쓰는 도중 앱이 죽어도 이전 파일이 깨지지 않게 임시 파일에 쓴 뒤 바꾼다
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    fun clear() {
        file.delete()
        File(file.parentFile, file.name + ".tmp").delete()
    }

    private companion object {
        const val VERSION = 1
    }
}
