// Фоновая агрегация фотографий с GPS по годам или месяцам на Dispatchers.Default для гистограммы
package com.example.photomap.data.timeline

import com.example.photomap.data.model.PhotoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

data class HistogramBucket(
    val key: String,
    val label: String,
    val fullLabel: String,
    val year: Int,
    val count: Int,
    val colorArgb: Int,
)

data class HistogramData(
    val buckets: List<HistogramBucket> = emptyList(),
    val years: List<Int> = emptyList(),
    val maxCount: Int = 0,
    val totalGeotaggedWithDate: Int = 0,
    val isMonthly: Boolean = false,
    val singleYear: Int? = null,
) {
    companion object {
        val Empty = HistogramData()
    }
}

object HistogramAggregator {

    private val SHORT_MONTH_LABELS = listOf(
        "Янв", "Фев", "Мар", "Апр", "Май", "Июн",
        "Июл", "Авг", "Сен", "Окт", "Ноя", "Дек",
    )

    private val FULL_MONTH_LABELS = listOf(
        "Январь", "Февраль", "Март", "Апрель", "Май", "Июнь",
        "Июль", "Август", "Сентябрь", "Октябрь", "Ноябрь", "Декабрь",
    )

    internal data class TimelinePhotoPoint(
        val timestamp: Long,
        val year: Int,
        val hasLocation: Boolean,
    )

    /**
     * Асинхронно вычисляет данные гистограммы на Dispatchers.Default,
     * чтобы группировка тысяч фотографий не блокировала UI-поток.
     */
    suspend fun buildHistogram(
        photos: List<PhotoItem>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): HistogramData = withContext(Dispatchers.Default) {
        aggregate(photos, timeZone)
    }

    fun aggregate(
        photos: List<PhotoItem>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): HistogramData {
        val points = photos.map { photo ->
            TimelinePhotoPoint(
                timestamp = photo.timestamp,
                year = photo.year,
                hasLocation = photo.hasLocation,
            )
        }
        return aggregatePoints(points, timeZone)
    }

    internal fun aggregatePoints(
        points: List<TimelinePhotoPoint>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): HistogramData {
        val validPoints = points.filter { it.hasLocation && it.year > 0 }
        if (validPoints.isEmpty()) return HistogramData.Empty

        val countsByYear = validPoints.groupingBy { it.year }.eachCount()
        val sortedYears = countsByYear.keys.sorted()

        // Если в галерее снимки за 2+ года — строим столбики по годам
        if (sortedYears.size >= 2) {
            val buckets = sortedYears.map { year ->
                val count = countsByYear[year] ?: 0
                HistogramBucket(
                    key = year.toString(),
                    label = year.toString(),
                    fullLabel = year.toString(),
                    year = year,
                    count = count,
                    colorArgb = YearColorPalette.colorArgbForYear(year),
                )
            }
            return HistogramData(
                buckets = buckets,
                years = sortedYears,
                maxCount = buckets.maxOfOrNull { it.count } ?: 0,
                totalGeotaggedWithDate = validPoints.size,
                isMonthly = false,
                singleYear = null,
            )
        }

        // Если все снимки с GPS относятся к одному году — раскладываем их по 12 месяцам
        val onlyYear = sortedYears.first()
        val yearColor = YearColorPalette.colorArgbForYear(onlyYear)
        val countsByMonth = IntArray(12)
        val calendar = GregorianCalendar(timeZone)

        for (point in validPoints) {
            if (point.timestamp > 0L) {
                calendar.timeInMillis = point.timestamp
                val monthIndex = calendar.get(Calendar.MONTH)
                if (monthIndex in 0..11) {
                    countsByMonth[monthIndex]++
                }
            }
        }

        val monthlyBuckets = (0..11).map { monthIndex ->
            HistogramBucket(
                key = "$onlyYear-${monthIndex + 1}",
                label = SHORT_MONTH_LABELS[monthIndex],
                fullLabel = "${FULL_MONTH_LABELS[monthIndex]} $onlyYear",
                year = onlyYear,
                count = countsByMonth[monthIndex],
                colorArgb = yearColor,
            )
        }

        return HistogramData(
            buckets = monthlyBuckets,
            years = sortedYears,
            maxCount = monthlyBuckets.maxOfOrNull { it.count } ?: 0,
            totalGeotaggedWithDate = validPoints.size,
            isMonthly = true,
            singleYear = onlyYear,
        )
    }
}
