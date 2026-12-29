// Unit-тесты детерминированной палитры цветов и слотов по годам
package com.example.photomap.data.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YearColorPaletteTest {

    @Test
    fun colorSlotAndColorForYear_returnsNeutralForUnknownYear() {
        assertEquals(YearColorPalette.UNKNOWN_SLOT, YearColorPalette.colorSlotForYear(0))
        assertEquals(YearColorPalette.UNKNOWN_SLOT, YearColorPalette.colorSlotForYear(-5))
        assertEquals(YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB, YearColorPalette.colorArgbForYear(0))
        assertEquals(
            YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB,
            YearColorPalette.colorArgbForSlot(YearColorPalette.UNKNOWN_SLOT),
        )
    }

    @Test
    fun colorArgbForYear_isDeterministicAndDistinctForAdjacentYears() {
        val color2024First = YearColorPalette.colorArgbForYear(2024)
        val color2024Second = YearColorPalette.colorArgbForYear(2024)
        val color2025 = YearColorPalette.colorArgbForYear(2025)
        val color2026 = YearColorPalette.colorArgbForYear(2026)

        assertEquals(color2024First, color2024Second)
        assertNotEquals(color2024First, color2025)
        assertNotEquals(color2025, color2026)
        assertNotEquals(YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB, color2025)
    }

    @Test
    fun colorSlotForYear_mapsValidYearToSlotWithinPaletteBounds() {
        val slot = YearColorPalette.colorSlotForYear(2025)
        assertTrue(slot in 0 until YearColorPalette.COLOR_SLOT_COUNT)
        assertEquals(YearColorPalette.colorArgbForYear(2025), YearColorPalette.colorArgbForSlot(slot))
    }
}
