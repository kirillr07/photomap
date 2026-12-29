// Unit-тесты агрегации гистограммы по годам и автоматического режима по месяцам
package com.example.photomap.data.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

class HistogramAggregatorTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun aggregatePoints_returnsEmptyWhenNoValidGeotaggedPhotos() {
        val points = listOf(
            HistogramAggregator.TimelinePhotoPoint(timestamp = 1_700_000_000_000L, year = 2024, hasLocation = false),
            HistogramAggregator.TimelinePhotoPoint(timestamp = 0L, year = 0, hasLocation = true),
        )

        val result = HistogramAggregator.aggregatePoints(points, utc)
        assertEquals(HistogramData.Empty, result)
    }

    @Test
    fun aggregatePoints_groupsByYearsWhenMultipleYearsPresent() {
        val points = listOf(
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2025, Calendar.MARCH, 10), 2025, true),
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2023, Calendar.JULY, 1), 2023, true),
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2025, Calendar.AUGUST, 20), 2025, true),
            // Без GPS и с неизвестным годом должны игнорироваться
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2024, Calendar.MAY, 5), 2024, false),
            HistogramAggregator.TimelinePhotoPoint(0L, 0, true),
        )

        val result = HistogramAggregator.aggregatePoints(points, utc)

        assertFalse(result.isMonthly)
        assertNull(result.singleYear)
        assertEquals(listOf(2023, 2025), result.years)
        assertEquals(3, result.totalGeotaggedWithDate)
        assertEquals(2, result.maxCount)
        assertEquals(2, result.buckets.size)

        assertEquals("2023", result.buckets[0].label)
        assertEquals(1, result.buckets[0].count)
        assertEquals(YearColorPalette.colorArgbForYear(2023), result.buckets[0].colorArgb)

        assertEquals("2025", result.buckets[1].label)
        assertEquals(2, result.buckets[1].count)
        assertEquals(YearColorPalette.colorArgbForYear(2025), result.buckets[1].colorArgb)
    }

    @Test
    fun aggregatePoints_switchesToMonthlyModeWhenAllPhotosFromSingleYear() {
        val points = listOf(
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2025, Calendar.JANUARY, 15), 2025, true),
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2025, Calendar.JUNE, 2), 2025, true),
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2025, Calendar.JUNE, 28), 2025, true),
            HistogramAggregator.TimelinePhotoPoint(utcMillis(2025, Calendar.DECEMBER, 31), 2025, true),
        )

        val result = HistogramAggregator.aggregatePoints(points, utc)

        assertTrue(result.isMonthly)
        assertEquals(2025, result.singleYear)
        assertEquals(listOf(2025), result.years)
        assertEquals(12, result.buckets.size)
        assertEquals(4, result.totalGeotaggedWithDate)
        assertEquals(2, result.maxCount)

        assertEquals("Янв", result.buckets[0].label)
        assertEquals(1, result.buckets[0].count)
        assertEquals("Фев", result.buckets[1].label)
        assertEquals(0, result.buckets[1].count)
        assertEquals("Июн", result.buckets[5].label)
        assertEquals("Июнь 2025", result.buckets[5].fullLabel)
        assertEquals(2, result.buckets[5].count)
        assertEquals("Дек", result.buckets[11].label)
        assertEquals(1, result.buckets[11].count)
        assertEquals(YearColorPalette.colorArgbForYear(2025), result.buckets[5].colorArgb)
    }

    private fun utcMillis(year: Int, month: Int, day: Int): Long {
        return GregorianCalendar(utc).apply {
            clear()
            set(year, month, day, 12, 0, 0)
        }.timeInMillis
    }
}
