package com.runquest.app.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.runquest.app.domain.model.LatLng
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
        map.overlays.clear()
        segments.filter { it.size >= 2 }.forEach { segment ->
            map.overlays.add(
                Polyline(map).apply {
                    setPoints(segment.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = AndroidColor.parseColor("#7C4DFF")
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
                    fillPaint.color = AndroidColor.parseColor("#F2B33D")
                    outlinePaint.color = AndroidColor.WHITE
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
