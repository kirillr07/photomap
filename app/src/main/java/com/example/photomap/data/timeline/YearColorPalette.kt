// Детерминированная палитра цветов по годам (единый источник для точек на карте и столбцов гистограммы)
package com.example.photomap.data.timeline

object YearColorPalette {

    /** Нейтральный цвет для фотографий с неизвестным годом съёмки (year <= 0). */
    const val UNKNOWN_YEAR_COLOR_ARGB: Int = 0xFF64748B.toInt()

    /** Контрастная палитра из 10 оттенков, хорошо читаемых поверх светлых тайлов и с белой обводкой. */
    private val COLORS_ARGB: IntArray = intArrayOf(
        0xFF2563EB.toInt(), // синий
        0xFFEA580C.toInt(), // оранжевый
        0xFF059669.toInt(), // изумрудный
        0xFF9333EA.toInt(), // фиолетовый
        0xFFE11D48.toInt(), // малиновый
        0xFF0891B2.toInt(), // бирюзовый
        0xFFCA8A04.toInt(), // янтарный
        0xFF4F46E5.toInt(), // индиго
        0xFF65A30D.toInt(), // лаймовый
        0xFFDB2777.toInt(), // розовый
    )

    /**
     * Возвращает стабильный ARGB-цвет для указанного года.
     * Соседние годы гарантированно получают разные оттенки.
     */
    fun colorArgbForYear(year: Int): Int {
        if (year <= 1826) return UNKNOWN_YEAR_COLOR_ARGB
        val index = ((year % COLORS_ARGB.size) + COLORS_ARGB.size) % COLORS_ARGB.size
        return COLORS_ARGB[index]
    }
}
