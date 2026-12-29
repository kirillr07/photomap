// Генератор спрайтов круговых диаграмм кластеров на Android Canvas и LRU-кэш изображений для Style MapLibre
package com.example.photomap.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.maplibre.android.maps.Style
import kotlin.math.cos
import kotlin.math.sin

object ClusterDonutRenderer {

    private const val START_ANGLE_DEG = -90f
    private const val INNER_CIRCLE_RATIO = 0.64f

    /**
     * Рисует круглую диаграмму-бублик с белой внешней обводкой и белым центром под цифру кластера.
     * Вызывается синхронно внутри MapView.OnStyleImageMissingListener.
     */
    fun renderBitmap(
        slices: List<ClusterDonutSpec.DonutSlice>,
        sizePx: Int,
        density: Float,
    ): Bitmap {
        val safeSize = sizePx.coerceAtLeast(16)
        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val center = safeSize / 2f
        val outerPadding = 1.5f * density
        val borderWidth = 2f * density
        val outerRadius = (center - outerPadding).coerceAtLeast(4f)
        val ringOuterRadius = (outerRadius - borderWidth).coerceAtLeast(2f)
        val innerRadius = ringOuterRadius * INNER_CIRCLE_RATIO

        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }

        // 1) Белая внешняя обводка, чтобы кластер не сливался с цветными объектами карты
        canvas.drawCircle(center, center, outerRadius, whitePaint)

        // 2) Цветные секторы кольца
        val arcRect = RectF(
            center - ringOuterRadius,
            center - ringOuterRadius,
            center + ringOuterRadius,
            center + ringOuterRadius,
        )
        val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        if (slices.size == 1) {
            slicePaint.color = slices.first().colorArgb
            canvas.drawCircle(center, center, ringOuterRadius, slicePaint)
        } else {
            var currentAngle = START_ANGLE_DEG
            for (slice in slices) {
                slicePaint.color = slice.colorArgb
                canvas.drawArc(arcRect, currentAngle, slice.sweepAngle, true, slicePaint)
                currentAngle += slice.sweepAngle
            }

            // Тонкие белые разделители между секторами для чёткой границы цветов
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.WHITE
                strokeWidth = 1.25f * density
            }
            var boundaryAngle = START_ANGLE_DEG
            for (slice in slices) {
                val rad = Math.toRadians(boundaryAngle.toDouble())
                val endX = center + (ringOuterRadius * cos(rad)).toFloat()
                val endY = center + (ringOuterRadius * sin(rad)).toFloat()
                canvas.drawLine(center, center, endX, endY, dividerPaint)
                boundaryAngle += slice.sweepAngle
            }
        }

        // 3) Белый центр под тёмную подпись количества фотографий
        canvas.drawCircle(center, center, innerRadius, whitePaint)

        return bitmap
    }
}

/**
 * Ограничивает число загруженных в GPU-стиль спрайтов кластеров по принципу LRU,
 * предотвращая рост текстурной памяти при долгом просмотре карты.
 */
class ClusterDonutImageCache(
    private val spriteSizePx: Int,
    private val density: Float,
    private val maxEntries: Int = 120,
) {
    // accessOrder = true: при каждом обращении запись переносится в конец очереди (свежая)
    private val lruKeys = LinkedHashMap<String, Unit>(maxEntries + 1, 0.75f, true)

    fun ensureImage(style: Style, iconId: String): Boolean {
        if (!ClusterDonutSpec.isDonutIconId(iconId)) return false

        if (lruKeys.containsKey(iconId)) {
            lruKeys[iconId] // обновляем позицию в LRU
            if (style.getImage(iconId) != null) return true
        }

        val slices = ClusterDonutSpec.parseSlices(iconId) ?: return false
        val bitmap = ClusterDonutRenderer.renderBitmap(
            slices = slices,
            sizePx = spriteSizePx,
            density = density,
        )
        style.addImage(iconId, bitmap)
        lruKeys[iconId] = Unit

        while (lruKeys.size > maxEntries) {
            val oldestKey = lruKeys.keys.first()
            lruKeys.remove(oldestKey)
            style.removeImage(oldestKey)
        }

        return true
    }

    fun clear() {
        lruKeys.clear()
    }
}
