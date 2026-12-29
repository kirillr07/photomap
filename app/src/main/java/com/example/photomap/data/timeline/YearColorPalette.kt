// Детерминированная палитра цветов и фиксированные слоты по годам (для карты, кластеров и гистограммы)
package com.example.photomap.data.timeline

object YearColorPalette {

    /** Нейтральный цвет для фотографий с неизвестным годом съёмки (year <= 0). */
    const val UNKNOWN_YEAR_COLOR_ARGB: Int = 0xFF64748B.toInt()

    /** Контрастная палитра из 10 оттенков, хорошо читаемых поверх светлых тайлов и с белой обводкой. */
    private val COLORS_ARGB: IntArray = intArrayOf(
        0xFF2563EB.toInt(), // 0: синий
        0xFFEA580C.toInt(), // 1: оранжевый
        0xFF059669.toInt(), // 2: изумрудный
        0xFF9333EA.toInt(), // 3: фиолетовый
        0xFFE11D48.toInt(), // 4: малиновый
        0xFF0891B2.toInt(), // 5: бирюзовый
        0xFFCA8A04.toInt(), // 6: янтарный
        0xFF4F46E5.toInt(), // 7: индиго
        0xFF65A30D.toInt(), // 8: лаймовый
        0xFFDB2777.toInt(), // 9: розовый
    )

    /** Количество цветных слотов палитры (индексы 0..9). */
    const val COLOR_SLOT_COUNT: Int = 10

    /** Отдельный слот для фотографий с неизвестным годом (индекс 10). */
    const val UNKNOWN_SLOT: Int = COLOR_SLOT_COUNT

    /** Общее количество слотов для агрегации в кластерах MapLibre (0..10). */
    const val TOTAL_SLOTS: Int = COLOR_SLOT_COUNT + 1

    /**
     * Возвращает фиксированный индекс слота (0..9 для известного года, 10 для неизвестного).
     */
    fun colorSlotForYear(year: Int): Int {
        if (year <= 0) return UNKNOWN_SLOT
        return ((year % COLOR_SLOT_COUNT) + COLOR_SLOT_COUNT) % COLOR_SLOT_COUNT
    }

    /**
     * Возвращает ARGB-цвет по индексу слота палитры.
     */
    fun colorArgbForSlot(slot: Int): Int {
        return if (slot in COLORS_ARGB.indices) {
            COLORS_ARGB[slot]
        } else {
            UNKNOWN_YEAR_COLOR_ARGB
        }
    }

    /**
     * Возвращает стабильный ARGB-цвет для указанного года.
     * Соседние годы гарантированно получают разные оттенки.
     */
    fun colorArgbForYear(year: Int): Int = colorArgbForSlot(colorSlotForYear(year))
}
