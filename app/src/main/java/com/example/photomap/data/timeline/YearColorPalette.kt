// Детерминированная палитра цветов и фиксированные слоты по годам (для карты, кластеров и гистограммы)
package com.example.photomap.data.timeline

object YearColorPalette {

    /** Нейтральный цвет для фотографий с неизвестным годом съёмки (year <= 0). */
    const val UNKNOWN_YEAR_COLOR_ARGB: Int = 0xFF64748B.toInt()

    /** Контрастная палитра из 20 оттенков. */
    private val COLORS_ARGB: IntArray = intArrayOf(
        0xFF006400.toInt(), // 0: темно-зеленый
        0xFF800020.toInt(), // 1: винный
        0xFF004D40.toInt(), // 2: глубокий изумрудный
        0xFF4B0082.toInt(), // 3: индиго
        0xFFB8860B.toInt(), // 4: темное золото
        0xFF8B4513.toInt(), // 5: седельно-коричневый
        0xFF2F4F4F.toInt(), // 6: темный серо-зеленый
        0xFF800080.toInt(), // 7: пурпурный
        0xFF006400.toInt(), // 8: темно-зеленый
        0xFF8B0000.toInt(), // 9: темно-красный
        0xFF483D8B.toInt(), // 10: темный аспидно-синий
        0xFF556B2F.toInt(), // 11: темно-оливковый
        0xFF8B008B.toInt(), // 12: темно-пурпурный
        0xFF008B8B.toInt(), // 13: темный циан
        0xFF663399.toInt(), // 14: рейбекка-пурпурный
        0xFF3D2B1F.toInt(), // 15: темный шоколадный
        0xFF708090.toInt(), // 16: аспидно-серый
        0xFF191970.toInt(), // 17: полночный синий
        0xFF654321.toInt(), // 18: темно-коричневый
        0xFF36454F.toInt(), // 19: угольно-серый
    )

    /** Количество цветных слотов палитры (индексы 0..19). */
    val COLOR_SLOT_COUNT: Int
        get() = COLORS_ARGB.size

    /** Отдельный слот для фотографий с неизвестным годом (индекс 20). */
    val UNKNOWN_SLOT: Int = COLOR_SLOT_COUNT

    /** Общее количество слотов для агрегации в кластерах MapLibre (0..20). */
    val TOTAL_SLOTS: Int = COLOR_SLOT_COUNT + 1

    /**
     * Возвращает фиксированный индекс слота (0..19 для известного года, 20 для неизвестного).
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
