// Конфигурация GeoJsonSource с подсчётом цветовых слотов и слоёв MapLibre (круговые диаграммы кластеров + раскраска точек по годам)
package com.example.photomap.ui.map

import android.graphics.Color
import com.example.photomap.data.map.PhotoGeoJsonMapper
import com.example.photomap.data.timeline.YearColorPalette
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.PropertyValue
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.FeatureCollection

object PhotoMapLayers {

    const val SOURCE_ID = "photomap-photos-source"
    const val UNCLUSTERED_POINTS_LAYER_ID = "photomap-unclustered-points"
    const val CLUSTER_DONUT_LAYER_ID = "photomap-cluster-donuts"
    const val CLUSTER_COUNT_LAYER_ID = "photomap-cluster-count"

    private const val CLUSTER_RADIUS_PX = 50
    const val CLUSTER_MAX_ZOOM = 14

    private val CLUSTER_COUNT_TEXT_COLOR = 0xFF0F172A.toInt()

    /**
     * Идемпотентно добавляет источник с агрегацией цветов и слои в загруженный стиль карты.
     * Если источник уже существует — обновляет данные GeoJSON и выражение раскраски точек по годам.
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

        style.addSource(GeoJsonSource(SOURCE_ID, featureCollection, buildClusterOptions()))

        if (style.getLayer(UNCLUSTERED_POINTS_LAYER_ID) == null) {
            style.addLayer(buildUnclusteredPointsLayer(availableYears))
        }
        if (style.getLayer(CLUSTER_DONUT_LAYER_ID) == null) {
            style.addLayer(buildClusterDonutLayer())
        }
        if (style.getLayer(CLUSTER_COUNT_LAYER_ID) == null) {
            style.addLayer(buildClusterCountLayer(style))
        }
    }

    /**
     * Включает кластеризацию и регистрирует в C++-движке Supercluster 21 счётчик (c0..c20),
     * которые суммируют количество снимков каждого цветового слота внутри каждого кластера.
     */
    private fun buildClusterOptions(): GeoJsonOptions {
        val options = GeoJsonOptions()
            .withCluster(true)
            .withClusterRadius(CLUSTER_RADIUS_PX)
            .withClusterMaxZoom(CLUSTER_MAX_ZOOM)

        for (slot in 0 until YearColorPalette.TOTAL_SLOTS) {
            val slotMatchExpr = Expression.switchCase(
                Expression.eq(
                    Expression.toNumber(
                        Expression.coalesce(
                            Expression.get(PhotoGeoJsonMapper.PROP_COLOR_SLOT),
                            Expression.literal(YearColorPalette.UNKNOWN_SLOT),
                        ),
                    ),
                    Expression.literal(slot),
                ),
                Expression.literal(1),
                Expression.literal(0),
            )
            options.withClusterProperty(
                ClusterDonutSpec.clusterCountProperty(slot),
                Expression.literal("+"),
                slotMatchExpr,
            )
        }

        return options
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

    private fun buildClusterDonutLayer(): SymbolLayer {
        val pointCount = Expression.toNumber(Expression.get("point_count"))
        return SymbolLayer(CLUSTER_DONUT_LAYER_ID, SOURCE_ID)
            .withFilter(Expression.has("point_count"))
            .withProperties(
                PropertyFactory.iconImage(buildClusterDonutIconExpression()),
                PropertyFactory.iconSize(
                    Expression.step(
                        pointCount,
                        Expression.literal(0.72f),
                        Expression.stop(10, 0.86f),
                        Expression.stop(50, 1.0f),
                    ),
                ),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            )
    }

    /**
     * Динамически собирает ID спрайта "cluster-donut:w0-w1-...-w20" прямо в MapLibre.
     * Доли каждого цвета квантуются до 0..20, чтобы похожие кластеры переиспользовали один спрайт.
     */
    private fun buildClusterDonutIconExpression(): Expression {
        val totalPoints = Expression.toNumber(
            Expression.coalesce(
                Expression.get("point_count"),
                Expression.literal(1),
            ),
        )
        val parts = ArrayList<Expression>(1 + YearColorPalette.TOTAL_SLOTS * 2)
        parts.add(Expression.literal(ClusterDonutSpec.ICON_PREFIX))

        for (slot in 0 until YearColorPalette.TOTAL_SLOTS) {
            if (slot > 0) {
                parts.add(Expression.literal("-"))
            }
            val slotCount = Expression.toNumber(
                Expression.coalesce(
                    Expression.get(ClusterDonutSpec.clusterCountProperty(slot)),
                    Expression.literal(0),
                ),
            )
            val roundedWeight = Expression.round(
                Expression.product(
                    Expression.division(slotCount, totalPoints),
                    Expression.literal(ClusterDonutSpec.QUANTIZATION_STEPS),
                ),
            )
            // Если в кластере есть хотя бы 1 фото этого цвета, задаём минимальный вес 1,
            // чтобы редкий год оставался виден тонким сектором
            val quantizedWeight = Expression.switchCase(
                Expression.lte(slotCount, Expression.literal(0)),
                Expression.literal(0),
                Expression.lt(roundedWeight, Expression.literal(1)),
                Expression.literal(1),
                roundedWeight,
            )
            parts.add(Expression.toString(quantizedWeight))
        }

        return Expression.concat(*parts.toTypedArray())
    }

    private fun buildClusterCountLayer(style: Style): SymbolLayer {
        val layer = SymbolLayer(CLUSTER_COUNT_LAYER_ID, SOURCE_ID)
            .withFilter(Expression.has("point_count"))
            .withProperties(
                PropertyFactory.textField(Expression.get("point_count_abbreviated")),
                PropertyFactory.textSize(12.5f),
                PropertyFactory.textColor(CLUSTER_COUNT_TEXT_COLOR),
                PropertyFactory.textAnchor(Property.TEXT_ANCHOR_CENTER),
                PropertyFactory.textOffset(arrayOf(0f, 0.17f)),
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