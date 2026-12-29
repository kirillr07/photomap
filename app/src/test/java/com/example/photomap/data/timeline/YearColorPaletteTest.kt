// Unit-тесты детерминированной палитры цветов по годам
package com.example.photomap.data.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class YearColorPaletteTest {

    @Test
    fun colorArgbForYear_returnsNeutralColorForUnknownYear() {
        assertEquals(YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB, YearColorPalette.colorArgbForYear(0))
        assertEquals(YearColorPalette.UNKNOWN_YEAR_COLOR_ARGB, YearColorPalette.colorArgbForYear(-5))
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
}
