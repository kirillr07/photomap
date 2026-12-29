// Конфигурация GeoJsonSource с кластеризацией и слоёв MapLibre с раскраской одиночных точек по годам
package com.example.photomap.ui.map

import android.graphics.Color
import com.example.photomap.data.map.PhotoGeoJsonMapper
import com.example.photomap.data.timeline.YearColorPalette
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection

object PhotoMapLayers {

    const val SOURCE_ID = "photomap-photos-source"
    const val UNCLUSTERED_POINTS_LAYER_ID = "photomap-unclustered-points"
    const val CLUSTER_CIRCLES_LAYER_ID = "photomap-cluster-circles"
    const val CLUSTER_COUNT_LAYER_ID = "photomap-cluster-count"

    private const val CLUSTER_RADIUS_PX = 50
    const val CLUSTER_MAX_ZOOM = 14

    private val CLUSTER_COLOR_SMALL = 0xFF3B82F6.toInt()   // < 10 фото
    private val CLUSTER_COLOR_MEDIUM = 0xFF1D4ED8.toInt()  // 10..49 фото
    private val CLUSTER_COLOR_LARGE = 0xFF1E3A8A.toInt()   // 50+ фото

    /**
     * Идемпотентно добавляет источник и слои в загруженный стиль карты.
     * Если источник уже существует — обновляет данные GeoJSON и выражение раскраски по годам.
     */
    fun installOrUpdate(
        style: Style,
        featureCollection: FeatureCollection,
        availableYears: List<Int>,
    ) {
        val existingSource = style.getSourceAs<GeoJsonSource>(SOURCE_ID)
        if (existingSource != null) {
            existingSource.setGeoJson(featureCollection)
            style.getLayerAs<CircleLayer>(UNCLUSTERED_POINTS_LAYER_ID)?.setProperties(
                buildUnclusteredColorProperty(availableYears),
            )
            return
        }

        val clusterOptions = GeoJsonOptions()
            .withCluster(true)
            .withClusterRadius(CLUSTER_RADIUS_PX)
            .withClusterMaxZoom(CLUSTER_MAX_ZOOM)

        style.addSource(GeoJsonSource(SOURCE_ID, featureCollection, clusterOptions))

        if (style.getLayer(UNCLUSTERED_POINTS_LAYER_ID) == null) {
            style.addLayer(buildUnclusteredPointsLayer(availableYears))
        }
        if (style.getLayer(CLUSTER_CIRCLES_LAYER_ID) == null) {
            style.addLayer(buildClusterCirclesLayer())
        }
        if (style.getLayer(CLUSTER_COUNT_LAYER_ID) == null) {
            style.addLayer(buildClusterCountLayer(style))
        }
    }

    private fun buildUnclusteredPointsLayer(availableYears: List<Int>): CircleLayer {
        return CircleLayer(UNCLUSTERED_POINTS_LAYER_ID, SOURCE_ID)
            .withFilter(Expression.not(Expression.has("point_count")))
            .withProperties(
                buildUnclusteredColorProperty(availableYears),
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleStrokeColor(Color.WHITE),
                PropertyFactory.circleStrokeWidth(2f),
            )
    }

    /**
     * Строит выражение MapLibre `match` для раскраски одиночной точки по полю `year`.
     * Если валидных годов нет (например, до окончания индексации), возвращает нейтральный цвет,
     * так как `Expression.match` в MapLibre требует минимум одну пару (stop).
     */
    private fun buildUnclusteredColorProperty(availableYears: List<Int>): PropertyValue<*> {
        val validYears = availableYears.asSequence().filter { it > 0 }.distinct().sorted().toList()
        if (validYears.isEmpty()) {
            return PropertyFactory.circleColor(YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB)
        }

        val stops = validYears.map { year ->
            Expression.stop(year, Expression.color(YearColorPalette.colorArgbForYear(year)))
        }.toTypedArray()

        val colorExpression = Expression.match(
            Expression.toNumber(Expression.get(PhotoGeoJsonMapper.PROP_YEAR)),
            Expression.color(YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB),
            *stops,
        )
        return PropertyFactory.circleColor(colorExpression)
    }

    private fun buildClusterCirclesLayer(): CircleLayer {
        val pointCount = Expression.toNumber(Expression.get("point_count"))
        return CircleLayer(CLUSTER_CIRCLES_LAYER_ID, SOURCE_ID)
            .withFilter(Expression.has("point_count"))
            .withProperties(
                PropertyFactory.circleColor(
                    Expression.step(
                        pointCount,
                        Expression.color(CLUSTER_COLOR_SMALL),
                        Expression.stop(10, Expression.color(CLUSTER_COLOR_MEDIUM)),
                        Expression.stop(50, Expression.color(CLUSTER_COLOR_LARGE)),
                    ),
                ),
                PropertyFactory.circleRadius(
                    Expression.step(
                        pointCount,
                        Expression.literal(18f),
                        Expression.stop(10, 22f),
                        Expression.stop(50, 28f),
                    ),
                ),
                PropertyFactory.circleStrokeColor(Color.WHITE),
                PropertyFactory.circleStrokeWidth(2f),
            )
    }

    private fun buildClusterCountLayer(style: Style): SymbolLayer {
        val layer = SymbolLayer(CLUSTER_COUNT_LAYER_ID, SOURCE_ID)
            .withFilter(Expression.has("point_count"))
            .withProperties(
                PropertyFactory.textField(Expression.get("point_count_abbreviated")),
                PropertyFactory.textSize(13f),
                PropertyFactory.textColor(Color.WHITE),
                PropertyFactory.textAllowOverlap(true),
                PropertyFactory.textIgnorePlacement(true),
            )

        detectStyleFont(style)?.let { fontStack ->
            layer.setProperties(PropertyFactory.textFont(fontStack))
        }

        return layer
    }

    private fun detectStyleFont(style: Style): Array<String>? {
        return style.layers
            .asSequence()
            .filterIsInstance<SymbolLayer>()
            .mapNotNull { layer ->
                val prop = layer.textFont
                if (prop.isValue) prop.value?.takeIf { it.isNotEmpty() } else null
            }
            .firstOrNull()
    }
}