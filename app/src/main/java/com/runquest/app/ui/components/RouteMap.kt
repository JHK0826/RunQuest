package com.runquest.app.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.MotionEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.runquest.app.domain.model.LatLng
import com.runquest.app.ui.theme.AppTheme
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

/** OpenStreetMap 저작권 안내 (타일 이용 정책: 지도 위에 보이게 표시하고 저작권 페이지로 연결) */
const val OSM_ATTRIBUTION = "© OpenStreetMap contributors"
private const val OSM_COPYRIGHT_URL = "https://www.openstreetmap.org/copyright"

/** 지도 화면을 어떻게 움직일지 */
enum class MapCamera {
    /** 현재 위치를 따라 이동 (러닝 중) */
    FOLLOW,

    /** 움직이지 않음 (러닝 중 사용자가 지도를 끌어 둘러보는 동안) */
    FREE,

    /** 처음 한 번 전체 경로가 보이도록 맞춤 (기록 상세) */
    FIT_ROUTE,
}

/**
 * OpenStreetMap(osmdroid) 기반 경로 지도. API 키가 필요 없다.
 *
 * 러닝 중에는 경로가 1초마다 길어지므로, 이미 그린 좌표는 그대로 두고 새 좌표만 덧붙인다([RouteDiff]).
 *
 * @param onUserPan 사용자가 지도를 손가락으로 끌었을 때 (따라가기를 끄는 데 쓴다)
 */
@Composable
fun RouteMap(
    segments: List<List<LatLng>>,
    currentLocation: LatLng?,
    modifier: Modifier = Modifier,
    camera: MapCamera = MapCamera.FOLLOW,
    onUserPan: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val panCallback by rememberUpdatedState(onUserPan)
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(17.0)
            controller.setCenter(GeoPoint(37.5665, 126.9780)) // 위치를 받기 전 기본값: 서울시청
        }
    }
    val layer = remember(mapView) { RouteLayer(mapView) { panCallback?.invoke() } }
    val colors = AppTheme.colors
    val routeColor = colors.mapRoute.toArgb()
    val locationColor = colors.mapLocation.toArgb()
    val ringColor = colors.onOverlay.toArgb()
    val darkMap = colors.darkMap

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    Box(modifier) {
        AndroidView(factory = { mapView }, modifier = Modifier.matchParentSize()) { map ->
            // 다크 모드: 밝은 지도 타일을 어둡게 (밝기 반전 + 색상 180° 회전 → 바다는 파란색 유지)
            map.overlayManager.tilesOverlay.setColorFilter(if (darkMap) DarkMapFilter else null)
            layer.renderRoute(segments, routeColor)
            layer.renderLocation(currentLocation, locationColor, ringColor)
            when (camera) {
                MapCamera.FOLLOW -> layer.follow(currentLocation)
                MapCamera.FREE -> layer.resetFollow()
                MapCamera.FIT_ROUTE -> layer.fitOnce(segments)
            }
            map.invalidate()
        }
        val uriHandler = LocalUriHandler.current
        Text(
            OSM_ATTRIBUTION,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                .clickable(role = Role.Button, onClickLabel = "저작권 정보 열기") { uriHandler.openUri(OSM_COPYRIGHT_URL) }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 10.sp,
        )
    }
}

/** 지도에 이미 그린 경로 구간 하나: 좌표 수와 첫·마지막 좌표 */
internal data class DrawnSegment(val size: Int, val first: LatLng?, val last: LatLng?)

internal object RouteDiff {
    fun drawn(segment: List<LatLng>) = DrawnSegment(segment.size, segment.firstOrNull(), segment.lastOrNull())

    /**
     * 새 경로가 이미 그린 경로에 좌표·구간을 뒤에 덧붙이기만 했으면 true.
     * 러닝 중에는 마지막 구간만 길어지거나 새 구간이 생기므로 거의 항상 true 이고,
     * 러닝을 새로 시작·복원했거나 다른 기록을 열었으면 false(전부 다시 그린다).
     */
    fun isAppendOnly(drawn: List<DrawnSegment>, segments: List<List<LatLng>>): Boolean {
        if (segments.size < drawn.size) return false
        drawn.forEachIndexed { i, d ->
            val s = segments[i]
            if (s.size < d.size) return false
            if (i < drawn.lastIndex && s.size != d.size) return false
            if (d.size > 0 && (s.first() != d.first || s[d.size - 1] != d.last)) return false
        }
        return true
    }
}

/** MapView 위의 경로 선·현재 위치 점·제스처 감지를 관리한다. */
private class RouteLayer(private val map: MapView, onUserPan: () -> Unit) {
    private val lines = ArrayList<Polyline>()
    private val drawn = ArrayList<DrawnSegment>()
    private var lineColor: Int? = null
    private var marker: Polygon? = null
    private var centeredOn: LatLng? = null
    private var fitted = false

    init {
        // 사용자가 지도를 끌면 알린다 (핀치 확대·축소는 따라가기를 유지)
        map.overlays.add(object : Overlay() {
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent?, dx: Float, dy: Float, mapView: MapView?): Boolean {
                onUserPan()
                return false
            }
        })
    }

    fun renderRoute(segments: List<List<LatLng>>, color: Int) {
        if (color != lineColor || !RouteDiff.isAppendOnly(drawn, segments)) {
            lines.forEach { map.overlays.remove(it) }
            lines.clear()
            drawn.clear()
            lineColor = color
        }
        segments.forEachIndexed { i, segment ->
            val line = lines.getOrNull(i) ?: newLine(color).also {
                lines += it
                val markerIndex = marker?.let(map.overlays::indexOf) ?: -1
                if (markerIndex >= 0) map.overlays.add(markerIndex, it) else map.overlays.add(it)
            }
            val from = drawn.getOrNull(i)?.size ?: 0
            for (k in from until segment.size) line.addPoint(segment[k].toGeoPoint())
            val d = RouteDiff.drawn(segment)
            if (i < drawn.size) drawn[i] = d else drawn += d
        }
    }

    fun renderLocation(location: LatLng?, fill: Int, ring: Int) {
        if (location == null) {
            marker?.let { map.overlays.remove(it) }
            marker = null
            return
        }
        val m = marker ?: Polygon(map).apply {
            outlinePaint.strokeWidth = 4f
            setOnClickListener { _, _, _ -> true }
        }.also {
            marker = it
            map.overlays.add(it)
        }
        m.fillPaint.color = fill
        m.outlinePaint.color = ring
        m.points = Polygon.pointsAsCircle(location.toGeoPoint(), 6.0)
    }

    /** 위치가 바뀌었을 때만 지도 중심을 옮긴다. */
    fun follow(location: LatLng?) {
        if (location == null || location == centeredOn) return
        centeredOn = location
        map.controller.animateTo(location.toGeoPoint())
    }

    /** 기록 상세: 처음 한 번 전체 경로가 보이도록 맞춘다. */
    fun fitOnce(segments: List<List<LatLng>>) {
        if (fitted) return
        val all = segments.flatten()
        if (all.size >= 2) {
            fitted = true
            val box = BoundingBox.fromGeoPointsSafe(all.map { it.toGeoPoint() }).increaseByScale(1.3f)
            map.addOnFirstLayoutListener { _, _, _, _, _ -> map.zoomToBoundingBox(box, false) }
            if (map.width > 0) map.post { map.zoomToBoundingBox(box, false) }
        } else if (all.size == 1) {
            fitted = true
            map.controller.setCenter(all[0].toGeoPoint())
        }
    }

    /** 따라가기를 끈 동안: 다시 켜면 현재 위치로 바로 돌아가도록 기억을 지운다. */
    fun resetFollow() {
        centeredOn = null
    }

    private fun newLine(color: Int) = Polyline(map).apply {
        outlinePaint.color = color
        outlinePaint.strokeWidth = 12f
        outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
        setOnClickListener { _, _, _ -> true }
    }
}

private fun LatLng.toGeoPoint() = GeoPoint(latitude, longitude)

/**
 * 다크 지도 필터: 밝기를 반전한 뒤 색상(hue)을 180° 돌린다.
 * 반전만 하면 바다가 주황색이 되므로, 색상을 되돌려 바다·공원 색은 유지하고 밝기만 어둡게 만든다.
 * (hue 회전 행렬은 SVG feColorMatrix hueRotate 공식, cos = -1, sin = 0)
 */
private val DarkMapFilter: ColorMatrixColorFilter = run {
    val h = floatArrayOf(
        -0.574f, 1.430f, 0.144f,
        0.426f, 0.430f, 0.144f,
        0.426f, 1.430f, -0.856f,
    )
    // 결합 행렬 = H × (반전: -x + 255). 각 행의 합이 1 이므로 이동 값은 255.
    ColorMatrixColorFilter(
        ColorMatrix(
            floatArrayOf(
                -h[0], -h[1], -h[2], 0f, 255f,
                -h[3], -h[4], -h[5], 0f, 255f,
                -h[6], -h[7], -h[8], 0f, 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}
