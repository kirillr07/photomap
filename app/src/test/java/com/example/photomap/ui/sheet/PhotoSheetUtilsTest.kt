// Unit-тесты форматирования даты съёмки и GPS-координат для Bottom Sheet
package com.example.photomap.ui.sheet

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

class PhotoSheetUtilsTest {

    @Test
    fun formatPhotoDateTime_returnsFallbackForZeroOrNegativeTimestamp() {
        assertEquals("Дата неизвестна", PhotoSheetUtils.formatPhotoDateTime(0L))
        assertEquals("Дата неизвестна", PhotoSheetUtils.formatPhotoDateTime(-100L))
    }

    @Test
    fun formatPhotoDateTime_formatsValidTimestampInTargetTimeZone() {
        val utc = TimeZone.getTimeZone("UTC")
        val millis = GregorianCalendar(utc).apply {
            clear()
            set(2025, Calendar.JUNE, 15, 14, 5, 0)
        }.timeInMillis

        val formatted = PhotoSheetUtils.formatPhotoDateTime(
            timestampMillis = millis,
            locale = Locale.US,
            timeZone = TimeZone.getTimeZone("GMT+02:00"),
        )
        assertEquals("15 Jun 2025, 16:05", formatted)
    }

    @Test
    fun formatCoordinates_formatsValidPairAndHandlesInvalidValues() {
        assertEquals("54.35200, 18.64660", PhotoSheetUtils.formatCoordinates(54.352, 18.6466))
        assertEquals("—", PhotoSheetUtils.formatCoordinates(null, 18.6466))
        assertEquals("—", PhotoSheetUtils.formatCoordinates(54.352, null))
        assertEquals("—", PhotoSheetUtils.formatCoordinates(Double.NaN, 18.6466))
    }
}
