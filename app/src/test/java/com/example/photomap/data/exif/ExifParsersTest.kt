// Unit-тесты валидации GPS-координат и разбора дат EXIF с цепочкой fallback
package com.example.photomap.data.exif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class ExifParsersTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun validateCoordinates_returnsPairForValidAndBoundaryValues() {
        assertEquals(54.352 to 18.6466, ExifParsers.validateCoordinates(54.352, 18.6466))
        assertEquals(-90.0 to 180.0, ExifParsers.validateCoordinates(-90.0, 180.0))
        assertEquals(90.0 to -180.0, ExifParsers.validateCoordinates(90.0, -180.0))
        // Одна нулевая координата валидна (экватор или нулевой меридиан)
        assertEquals(0.0 to 18.6466, ExifParsers.validateCoordinates(0.0, 18.6466))
    }

    @Test
    fun validateCoordinates_rejectsZeroNullNonFiniteAndOutOfBounds() {
        assertNull(ExifParsers.validateCoordinates(0.0, 0.0))
        assertNull(ExifParsers.validateCoordinates(null, 18.6))
        assertNull(ExifParsers.validateCoordinates(54.3, null))
        assertNull(ExifParsers.validateCoordinates(Double.NaN, 18.6))
        assertNull(ExifParsers.validateCoordinates(54.3, Double.POSITIVE_INFINITY))
        assertNull(ExifParsers.validateCoordinates(90.001, 18.6))
        assertNull(ExifParsers.validateCoordinates(-90.001, 18.6))
        assertNull(ExifParsers.validateCoordinates(54.3, 180.001))
        assertNull(ExifParsers.validateCoordinates(54.3, -180.001))
    }

    @Test
    fun parseExifDateTime_appliesPositiveOffsetCorrectly() {
        // 2025-06-15 12:00:00+02:00 == 2025-06-15 10:00:00 UTC
        val expectedUtc = utcMillis(2025, Calendar.JUNE, 15, 10, 0, 0)
        val actual = ExifParsers.parseExifDateTime(
            dateTimeOriginal = "2025:06:15 12:00:00",
            offsetTimeOriginal = "+02:00",
            defaultTimeZone = utc,
        )
        assertEquals(expectedUtc, actual)
    }

    @Test
    fun parseExifDateTime_appliesNegativeAndUtcOffsets() {
        // 2025-06-15 05:30:00-05:00 == 2025-06-15 10:30:00 UTC
        val expectedNegative = utcMillis(2025, Calendar.JUNE, 15, 10, 30, 0)
        assertEquals(
            expectedNegative,
            ExifParsers.parseExifDateTime("2025:06:15 05:30:00", "-05:00", defaultTimeZone = utc),
        )

        val expectedZ = utcMillis(2025, Calendar.JUNE, 15, 10, 30, 0)
        assertEquals(
            expectedZ,
            ExifParsers.parseExifDateTime("2025:06:15 10:30:00", "Z", defaultTimeZone = TimeZone.getTimeZone("GMT+03:00")),
        )
    }

    @Test
    fun parseExifDateTime_rejectsInvalidDates() {
        assertNull(ExifParsers.parseExifDateTime("0000:00:00 00:00:00", null, utc))
        assertNull(ExifParsers.parseExifDateTime("2024:02:30 12:00:00", null, utc))
        assertNull(ExifParsers.parseExifDateTime("2025-06-15 12:00:00", null, utc))
        assertNull(ExifParsers.parseExifDateTime("", null, utc))
    }

    @Test
    fun resolveTimestamp_followsFallbackOrder() {
        val exifExpected = utcMillis(2024, Calendar.MAY, 1, 9, 0, 0)
        assertEquals(
            exifExpected,
            ExifParsers.resolveTimestamp(
                exifDateTime = "2024:05:01 09:00:00",
                exifOffsetTime = "Z",
                dateTakenMillis = 1_700_000_000_000L,
                dateAddedSeconds = 1_600_000_000L,
                defaultTimeZone = utc,
            ),
        )

        // Битый EXIF -> берём DATE_TAKEN
        assertEquals(
            1_700_000_000_000L,
            ExifParsers.resolveTimestamp(
                exifDateTime = "0000:00:00 00:00:00",
                exifOffsetTime = null,
                dateTakenMillis = 1_700_000_000_000L,
                dateAddedSeconds = 1_600_000_000L,
                defaultTimeZone = utc,
            ),
        )

        // Нет EXIF и DATE_TAKEN == 0 -> берём DATE_ADDED * 1000
        assertEquals(
            1_600_000_000_000L,
            ExifParsers.resolveTimestamp(
                exifDateTime = null,
                exifOffsetTime = null,
                dateTakenMillis = 0L,
                dateAddedSeconds = 1_600_000_000L,
                defaultTimeZone = utc,
            ),
        )
    }

    @Test
    fun extractYear_preservesLocalYearAcrossUtcMidnight() {
        // 2026-01-01 00:30:00+03:00 — в UTC это ещё 31 декабря 2025, но год съёмки 2026
        val ts = ExifParsers.parseExifDateTime("2026:01:01 00:30:00", "+03:00", utc)!!
        assertEquals(2026, ExifParsers.extractYear(ts, "+03:00", utc))
    }

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Long {
        return GregorianCalendar(utc).apply {
            clear()
            set(year, month, day, hour, minute, second)
        }.timeInMillis
    }
}
