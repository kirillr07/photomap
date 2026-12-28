// Compose-обёртка над MapLibre MapView: жизненный цикл, обновление GeoJSON, камера и клики
package com.example.photomap.ui.map

import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.photomap.data.map.PhotoGeoJsonMapper
import com.example.photomap.data.model.PhotoItem
import com.example.photomap.ui.state.MapCameraState
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

@Composable
fun PhotoMapView(
    styleUrl: String,
    featureCollection: FeatureCollection,
    photos: List<PhotoItem>,
    isIndexing: Boolean,
    cameraState: MapCameraState?,
    hasInitializedCamera: Boolean,
    onCameraIdle: (lat: Double, lon: Double, zoom: Double) -> Unit,
    onCameraInitialized: (lat: Double, lon: Double, zoom: Double) -> Unit,
    onUserMovedCamera: () -> Unit,
    onPhotoTapped: (photoId: Long) -> Unit,
    onEmptyMapTapped: () -> Unit,
    onStyleLoadFailed: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hitRadiusPx = with(LocalDensity.current) { 18.dp.toPx() }
    val boundsPaddingPx = with(LocalDensity.current) { 64.dp.toPx().toInt() }

    // Актуальные ссылки на данные и колбэки для асинхронных слушателей MapLibre
    val latestFeatureCollection by rememberUpdatedState(featureCollection)
    val latestCameraState by rememberUpdatedState(cameraState)
    val latestOnCameraIdle by rememberUpdatedState(onCameraIdle)
    val latestOnUserMovedCamera by rememberUpdatedState(onUserMovedCamera)
    val latestOnPhotoTapped by rememberUpdatedState(onPhotoTapped)
    val latestOnEmptyMapTapped by rememberUpdatedState(onEmptyMapTapped)
    val latestOnStyleLoadFailed by rememberUpdatedState(onStyleLoadFailed)

    val mapView = remember(context) {
        // Инициализация движка MapLibre должна быть вызвана строго до создания MapView
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply {
            onCreate(null)
        }
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }

    // Проброска жизненного цикла Activity в MapView с защитой от утечек OpenGL/Vulkan-контекста
    DisposableEffect(lifecycleOwner, mapView) {
        var isStarted = false
        var isResumed = false

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (!isStarted) {
                    mapView.onStart()
                    isStarted = true
                }
                Lifecycle.Event.ON_RESUME -> if (!isResumed) {
                    mapView.onResume()
                    isResumed = true
                }
                Lifecycle.Event.ON_PAUSE -> if (isResumed) {
                    mapView.onPause()
                    isResumed = false
                }
                Lifecycle.Event.ON_STOP -> if (isStarted) {
                    mapView.onStop()
                    isStarted = false
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (isResumed) mapView.onPause()
            if (isStarted) mapView.onStop()
            mapView.onDestroy()
        }
    }

    // Первичная настройка карты, загрузка стиля, слоёв и обработчиков кликов
    DisposableEffect(mapView, styleUrl) {
        val failListener = MapView.OnDidFailLoadingMapListener { errorMessage ->
            latestOnStyleLoadFailed(errorMessage)
        }
        mapView.addOnDidFailLoadingMapListener(failListener)

        mapView.getMapAsync { map ->
            mapLibreMap = map

            // Восстанавливаем позицию камеры после поворота экрана, если она уже была сохранена
            latestCameraState?.let { saved ->
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(saved.lat, saved.lon))
                    .zoom(saved.zoom)
                    .build()
            }

            map.addOnCameraMoveStartedListener { reason ->
                if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                    latestOnUserMovedCamera()
                }
            }

            map.addOnCameraIdleListener {
                val target = map.cameraPosition.target ?: return@addOnCameraIdleListener
                latestOnCameraIdle(target.latitude, target.longitude, map.cameraPosition.zoom)
            }

            map.addOnMapClickListener { latLng ->
                val screenPoint = map.projection.toScreenLocation(latLng)
                val hitRect = RectF(
                    screenPoint.x - hitRadiusPx,
                    screenPoint.y - hitRadiusPx,
                    screenPoint.x + hitRadiusPx,
                    screenPoint.y + hitRadiusPx,
                )

                // 1) Сначала проверяем попадание в кластер
                val clusterFeature = map.queryRenderedFeatures(
                    hitRect,
                    PhotoMapLayers.CLUSTER_CIRCLES_LAYER_ID,
                    PhotoMapLayers.CLUSTER_COUNT_LAYER_ID,
                ).firstOrNull()

                if (clusterFeature != null) {
                    val point = clusterFeature.geometry() as? Point
                    if (point != null) {
                        val source = map.style?.getSourceAs<GeoJsonSource>(PhotoMapLayers.SOURCE_ID)
                        val targetZoom = runCatching {
                            source?.getClusterExpansionZoom(clusterFeature)?.toDouble()
                        }.getOrNull() ?: (map.cameraPosition.zoom + 2.0)

                        val clampedZoom = targetZoom.coerceIn(map.cameraPosition.zoom + 1.0, 17.0)
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(point.latitude(), point.longitude()),
                                clampedZoom,
                            ),
                            350,
                        )
                    }
                    return@addOnMapClickListener true
                }

                // 2) Если не кластер — проверяем попадание в одиночную фотографию
                val photoFeature = map.queryRenderedFeatures(
                    hitRect,
                    PhotoMapLayers.UNCLUSTERED_POINTS_LAYER_ID,
                ).firstOrNull()

                val photoId = photoFeature
                    ?.getNumberProperty(PhotoGeoJsonMapper.PROP_PHOTO_ID)
                    ?.toLong()

                if (photoId != null) {
                    latestOnPhotoTapped(photoId)
                    true
                } else {
                    latestOnEmptyMapTapped()
                    false
                }
            }

            if (styleUrl.isNotBlank()) {
                map.setStyle(styleUrl) { style ->
                    PhotoMapLayers.installOrUpdate(style, latestFeatureCollection)
                }
            }
        }

        onDispose {
            mapView.removeOnDidFailLoadingMapListener(failListener)
        }
    }

    // Инкрементально обновляем GeoJsonSource при каждом новом батче без пересоздания стиля
    LaunchedEffect(mapLibreMap, featureCollection) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (style.isFullyLoaded) {
            PhotoMapLayers.installOrUpdate(style, featureCollection)
        }
    }

    // Автофокус камеры на все фото с GPS после завершения первой индексации
    LaunchedEffect(mapLibreMap, photos, isIndexing, hasInitializedCamera) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (hasInitializedCamera || isIndexing) return@LaunchedEffect

        val geotagged = photos.filter { it.hasLocation }
        if (geotagged.isEmpty()) return@LaunchedEffect

        val minLat = geotagged.minOf { it.lat!! }
        val maxLat = geotagged.maxOf { it.lat!! }
        val minLon = geotagged.minOf { it.lon!! }
        val maxLon = geotagged.maxOf { it.lon!! }

        if (geotagged.size == 1 || (minLat == maxLat && minLon == maxLon)) {
            val lat = geotagged.first().lat!!
            val lon = geotagged.first().lon!!
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 12.0))
            onCameraInitialized(lat, lon, 12.0)
        } else {
            val bounds = LatLngBounds.Builder()
                .include(LatLng(minLat, minLon))
                .include(LatLng(maxLat, maxLon))
                .build()
            map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, boundsPaddingPx))
            val target = map.cameraPosition.target
            onCameraInitialized(
                target?.latitude ?: ((minLat + maxLat) / 2.0),
                target?.longitude ?: ((minLon + maxLon) / 2.0),
                map.cameraPosition.zoom,
            )
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}
