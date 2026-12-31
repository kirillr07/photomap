// Compose-обёртка над MapLibre MapView: жизненный цикл, GeoJSON, круговые диаграммы кластеров и клики
package com.example.photomap.ui.map

import android.graphics.RectF
import android.view.Gravity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import kotlin.math.roundToInt

private const val MAX_CLUSTER_LEAVES = 200L
private const val UNCLUSTERED_TARGET_ZOOM = 15.0
private const val CLUSTER_SPRITE_BASE_SIZE_DP = 56
private const val COMPASS_MARGIN_START_DP = 16
private const val COMPASS_MARGIN_TOP_EXTRA_DP = 16

@Composable
fun PhotoMapView(
    styleUrl: String,
    featureCollection: FeatureCollection,
    availableYears: List<Int>,
    photos: List<PhotoItem>,
    isIndexing: Boolean,
    cameraState: MapCameraState?,
    hasInitializedCamera: Boolean,
    cameraFocusVersion: Int,
    onCameraIdle: (lat: Double, lon: Double, zoom: Double) -> Unit,
    onCameraInitialized: (lat: Double, lon: Double, zoom: Double) -> Unit,
    onUserMovedCamera: () -> Unit,
    onPhotosSelected: (photoIds: List<Long>) -> Unit,
    onEmptyMapTapped: () -> Unit,
    onStyleLoadFailed: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val hitRadiusPx = with(density) { 18.dp.toPx() }
    val boundsPaddingPx = with(density) { 64.dp.toPx().toInt() }
    val clusterSpriteSizePx = with(density) { CLUSTER_SPRITE_BASE_SIZE_DP.dp.toPx().roundToInt() }
    val statusBarTopPx = WindowInsets.statusBars.getTop(density)
    val compassStartMarginPx = with(density) { COMPASS_MARGIN_START_DP.dp.toPx().roundToInt() }
    val compassTopMarginPx = statusBarTopPx + with(density) { COMPASS_MARGIN_TOP_EXTRA_DP.dp.toPx().roundToInt() }

    val latestFeatureCollection by rememberUpdatedState(featureCollection)
    val latestAvailableYears by rememberUpdatedState(availableYears)
    val latestPhotos by rememberUpdatedState(photos)
    val latestCameraState by rememberUpdatedState(cameraState)
    val latestOnCameraIdle by rememberUpdatedState(onCameraIdle)
    val latestOnUserMovedCamera by rememberUpdatedState(onUserMovedCamera)
    val latestOnPhotosSelected by rememberUpdatedState(onPhotosSelected)
    val latestOnEmptyMapTapped by rememberUpdatedState(onEmptyMapTapped)
    val latestOnStyleLoadFailed by rememberUpdatedState(onStyleLoadFailed)

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply {
            onCreate(null)
        }
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }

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

    DisposableEffect(mapView, styleUrl, clusterSpriteSizePx) {
        val donutImageCache = ClusterDonutImageCache(
            spriteSizePx = clusterSpriteSizePx,
            density = density.density,
        )

        val failListener = MapView.OnDidFailLoadingMapListener { errorMessage ->
            latestOnStyleLoadFailed(errorMessage)
        }

        // Ленивая синхронная генерация спрайтов круговых диаграмм по требованию движка MapLibre
        val imageMissingListener = MapView.OnStyleImageMissingListener { imageId ->
            if (!ClusterDonutSpec.isDonutIconId(imageId)) return@OnStyleImageMissingListener
            val style = mapLibreMap?.style ?: return@OnStyleImageMissingListener
            if (style.isFullyLoaded) {
                donutImageCache.ensureImage(style, imageId)
            }
        }

        mapView.addOnDidFailLoadingMapListener(failListener)
        mapView.addOnStyleImageMissingListener(imageMissingListener)

        mapView.getMapAsync { map ->
            mapLibreMap = map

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

                // 1) Проверяем попадание в кластер (спрайт бублика или его подпись)
                val clusterFeature = map.queryRenderedFeatures(
                    hitRect,
                    PhotoMapLayers.CLUSTER_DONUT_LAYER_ID,
                    PhotoMapLayers.CLUSTER_COUNT_LAYER_ID,
                ).firstOrNull()

                if (clusterFeature != null) {
                    val source = map.style?.getSourceAs<GeoJsonSource>(PhotoMapLayers.SOURCE_ID)
                    val currentZoom = map.cameraPosition.zoom
                    val expansionZoom = runCatching {
                        source?.getClusterExpansionZoom(clusterFeature)?.toDouble()
                    }.getOrNull()

                    val shouldOpenLeaves = currentZoom >= PhotoMapLayers.CLUSTER_MAX_ZOOM.toDouble() ||
                            (expansionZoom != null && expansionZoom > UNCLUSTERED_TARGET_ZOOM)

                    if (shouldOpenLeaves && source != null) {
                        val leafIds = runCatching {
                            source.getClusterLeaves(clusterFeature, MAX_CLUSTER_LEAVES, 0L)
                                .features()
                                .orEmpty()
                                .mapNotNull { leaf ->
                                    leaf.getNumberProperty(PhotoGeoJsonMapper.PROP_PHOTO_ID)?.toLong()
                                }
                                .distinct()
                        }.getOrDefault(emptyList())

                        if (leafIds.isNotEmpty()) {
                            latestOnPhotosSelected(leafIds)
                            return@addOnMapClickListener true
                        }
                    }

                    val point = clusterFeature.geometry() as? Point
                    if (point != null) {
                        val targetZoom = (expansionZoom ?: (currentZoom + 2.0))
                            .coerceIn(currentZoom + 1.0, UNCLUSTERED_TARGET_ZOOM)
                        map.animateCamera(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(point.latitude(), point.longitude()),
                                targetZoom,
                            ),
                            350,
                        )
                    }
                    return@addOnMapClickListener true
                }

                // 2) Проверяем попадание в одиночные (в том числе перекрывающиеся) точки
                val photoIds = map.queryRenderedFeatures(
                    hitRect,
                    PhotoMapLayers.UNCLUSTERED_POINTS_LAYER_ID,
                ).mapNotNull { feature ->
                    feature.getNumberProperty(PhotoGeoJsonMapper.PROP_PHOTO_ID)?.toLong()
                }.distinct()

                if (photoIds.isNotEmpty()) {
                    latestOnPhotosSelected(photoIds)
                    true
                } else {
                    latestOnEmptyMapTapped()
                    false
                }
            }

            if (styleUrl.isNotBlank()) {
                map.setStyle(styleUrl) { style ->
                    donutImageCache.clear()
                    PhotoMapLayers.installOrUpdate(
                        style = style,
                        featureCollection = latestFeatureCollection,
                        availableYears = latestAvailableYears,
                    )
                }
            }
        }

        onDispose {
            mapView.removeOnDidFailLoadingMapListener(failListener)
            mapView.removeOnStyleImageMissingListener(imageMissingListener)
            donutImageCache.clear()
        }
    }

    LaunchedEffect(mapLibreMap, compassStartMarginPx, compassTopMarginPx) {
        val uiSettings = mapLibreMap?.uiSettings ?: return@LaunchedEffect
        uiSettings.compassGravity = Gravity.TOP or Gravity.START
        uiSettings.setCompassMargins(
            compassStartMarginPx,
            compassTopMarginPx,
            0,
            0,
        )
    }

    LaunchedEffect(mapLibreMap, featureCollection, availableYears) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (style.isFullyLoaded) {
            PhotoMapLayers.installOrUpdate(style, featureCollection, availableYears)
        }
    }

    var lastHandledFocusVersion by rememberSaveable { mutableIntStateOf(cameraFocusVersion) }

    LaunchedEffect(mapLibreMap, photos, isIndexing, hasInitializedCamera) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (hasInitializedCamera || isIndexing) return@LaunchedEffect

        focusCameraOnPhotos(
            map = map,
            photos = photos,
            boundsPaddingPx = boundsPaddingPx,
            animate = false,
            onInitialized = onCameraInitialized,
        )
    }

    LaunchedEffect(mapLibreMap, cameraFocusVersion) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (cameraFocusVersion == lastHandledFocusVersion) return@LaunchedEffect
        lastHandledFocusVersion = cameraFocusVersion

        focusCameraOnPhotos(
            map = map,
            photos = latestPhotos,
            boundsPaddingPx = boundsPaddingPx,
            animate = true,
            onInitialized = null,
        )
    }

    AndroidView(
        factory = { mapView },
        modifier = modifier,
    )
}

private fun focusCameraOnPhotos(
    map: MapLibreMap,
    photos: List<PhotoItem>,
    boundsPaddingPx: Int,
    animate: Boolean,
    onInitialized: ((lat: Double, lon: Double, zoom: Double) -> Unit)?,
) {
    val geotagged = photos.filter { it.hasLocation }
    if (geotagged.isEmpty()) return

    val minLat = geotagged.minOf { it.lat!! }
    val maxLat = geotagged.maxOf { it.lat!! }
    val minLon = geotagged.minOf { it.lon!! }
    val maxLon = geotagged.maxOf { it.lon!! }

    if (geotagged.size == 1 || (minLat == maxLat && minLon == maxLon)) {
        val lat = geotagged.first().lat!!
        val lon = geotagged.first().lon!!
        val update = CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), 12.0)
        if (animate) {
            map.animateCamera(update, 450)
        } else {
            map.moveCamera(update)
            onInitialized?.invoke(lat, lon, 12.0)
        }
    } else {
        val bounds = LatLngBounds.Builder()
            .include(LatLng(minLat, minLon))
            .include(LatLng(maxLat, maxLon))
            .build()
        val update = CameraUpdateFactory.newLatLngBounds(bounds, boundsPaddingPx)
        if (animate) {
            map.animateCamera(update, 450)
        } else {
            map.moveCamera(update)
            val target = map.cameraPosition.target
            onInitialized?.invoke(
                target?.latitude ?: ((minLat + maxLat) / 2.0),
                target?.longitude ?: ((minLon + maxLon) / 2.0),
                map.cameraPosition.zoom,
            )
        }
    }
}