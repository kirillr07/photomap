// Формат идентификатора спрайта круговой диаграммы кластера и чистый парсер углов дуг
package com.example.photomap.ui.map

import com.example.photomap.data.timeline.YearColorPalette
import kotlin.math.roundToInt

object ClusterDonutSpec {

    const val ICON_PREFIX = "cluster-donut:"
    const val QUANTIZATION_STEPS = 20

    data class DonutSlice(
        val slot: Int,
        val colorArgb: Int,
        val sweepAngle: Float,
    )

    /** Имя агрегированного свойства кластера в GeoJsonSource для указанного слота палитры. */
    fun clusterCountProperty(slot: Int): String = "c$slot"

    fun isDonutIconId(iconId: String): Boolean = iconId.startsWith(ICON_PREFIX)

    /**
     * Собирает канонический ID иконки вида "cluster-donut:w0-w1-...-w20" (21 вес по числу слотов).
     */
    fun buildIconId(weights: IntArray): String {
        require(weights.size == YearColorPalette.TOTAL_SLOTS) {
            "Expected ${YearColorPalette.TOTAL_SLOTS} weights, got ${weights.size}"
        }
        return ICON_PREFIX + weights.joinToString(separator = "-") { it.coerceAtLeast(0).toString() }
    }

    /**
     * Разбирает ID спрайта кластера в список секторов круговой диаграммы с суммой углов ровно 360°.
     * Возвращает null для посторонних или некорректных идентификаторов.
     */
    fun parseSlices(iconId: String): List<DonutSlice>? {
        if (!isDonutIconId(iconId)) return null

        val rawParts = iconId.removePrefix(ICON_PREFIX).split('-')
        if (rawParts.size != YearColorPalette.TOTAL_SLOTS) return null

        val weights = DoubleArray(YearColorPalette.TOTAL_SLOTS)
        var totalWeight = 0.0

        for (slot in rawParts.indices) {
            // toDoubleOrNull безопасно принимает как "5", так и "5.0" из выражений MapLibre
            val parsed = rawParts[slot].toDoubleOrNull() ?: return null
            if (!parsed.isFinite() || parsed < 0.0) return null
            val quantized = parsed.roundToInt().toDouble()
            weights[slot] = quantized
            totalWeight += quantized
        }

        if (totalWeight <= 0.0) {
            return listOf(
                DonutSlice(
                    slot = YearColorPalette.UNKNOWN_SLOT,
                    colorArgb = YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB,
                    sweepAngle = 360f,
                ),
            )
        }

        val nonZeroSlots = weights.indices.filter { weights[it] > 0.0 }
        val slices = ArrayList<DonutSlice>(nonZeroSlots.size)
        var accumulatedAngle = 0f

        nonZeroSlots.forEachIndexed { index, slot ->
            val sweep = if (index == nonZeroSlots.lastIndex) {
                (360f - accumulatedAngle).coerceAtLeast(0f)
            } else {
                ((weights[slot] / totalWeight) * 360.0).toFloat()
            }
            accumulatedAngle += sweep
            slices.add(
                DonutSlice(
                    slot = slot,
                    colorArgb = YearColorPalette.colorArgbForSlot(slot),
                    sweepAngle = sweep,
                ),
            )
        }

        return slices
    }
}
