package com.runquest.app.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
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
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.Polygon

/**
 * OpenStreetMap(osmdroid) 기반 경로 지도. API 키가 필요 없다.
 *
 * @param followLocation true 이면 현재 위치를 따라 화면을 이동한다(러닝 중).
 *   false 이면 처음 한 번 전체 경로가 보이도록 맞춘다(기록 상세).
 */
@Composable
fun RouteMap(
    segments: List<List<LatLng>>,
    currentLocation: LatLng?,
    modifier: Modifier = Modifier,
    followLocation: Boolean = true,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(17.0)
            controller.setCenter(GeoPoint(37.5665, 126.9780)) // 위치를 받기 전 기본값: 서울시청
        }
    }
    val fitted = remember { booleanArrayOf(false) }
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

    AndroidView(factory = { mapView }, modifier = modifier) { map ->
        // 다크 모드: 밝은 지도 타일을 어둡게 (밝기 반전 + 색상 180° 회전 → 바다는 파란색 유지)
        map.overlayManager.tilesOverlay.setColorFilter(if (darkMap) DarkMapFilter else null)
        map.overlays.clear()
        segments.filter { it.size >= 2 }.forEach { segment ->
            map.overlays.add(
                Polyline(map).apply {
                    setPoints(segment.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = routeColor
                    outlinePaint.strokeWidth = 12f
                    outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
                    setOnClickListener { _, _, _ -> true }
                },
            )
        }
        currentLocation?.let { loc ->
            map.overlays.add(
                Polygon(map).apply {
                    setPoints(Polygon.pointsAsCircle(GeoPoint(loc.latitude, loc.longitude), 6.0))
                    fillPaint.color = locationColor
                    outlinePaint.color = ringColor
                    outlinePaint.strokeWidth = 4f
                    setOnClickListener { _, _, _ -> true }
                },
            )
        }

        if (followLocation) {
            currentLocation?.let { map.controller.animateTo(GeoPoint(it.latitude, it.longitude)) }
        } else if (!fitted[0]) {
            val all = segments.flatten()
            if (all.size >= 2) {
                fitted[0] = true
                val box = BoundingBox.fromGeoPointsSafe(all.map { GeoPoint(it.latitude, it.longitude) })
                map.addOnFirstLayoutListener { _, _, _, _, _ -> map.zoomToBoundingBox(box.increaseByScale(1.3f), false) }
                if (map.width > 0) map.post { map.zoomToBoundingBox(box.increaseByScale(1.3f), false) }
            } else if (all.size == 1) {
                fitted[0] = true
                map.controller.setCenter(GeoPoint(all[0].latitude, all[0].longitude))
            }
        }
        map.invalidate()
    }
}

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
