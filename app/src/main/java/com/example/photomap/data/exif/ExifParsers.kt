// Чистые функции валидации GPS-координат и разбора даты съёмки из EXIF с fallback на поля MediaStore
package com.example.photomap.data.exif

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

object ExifParsers {

    private val EXIF_DATE_REGEX = Regex("""^(\d{4}):(\d{2}):(\d{2})\s+(\d{2}):(\d{2}):(\d{2})$""")
    private val OFFSET_REGEX = Regex("""^([+-])(\d{2}):(\d{2})$""")

    /**
     * Проверяет GPS-координаты: отсеивает null, NaN/Infinity, выход за пределы карты
     * и нулевую заглушку (0.0, 0.0).
     */
    fun validateCoordinates(lat: Double?, lon: Double?): Pair<Double, Double>? {
        if (lat == null || lon == null) return null
        if (!lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        if (lat == 0.0 && lon == 0.0) return null
        return lat to lon
    }

    /**
     * Разбирает EXIF TAG_DATETIME_ORIGINAL ("yyyy:MM:dd HH:mm:ss") с учётом TAG_OFFSET_TIME_ORIGINAL.
     * Работает через GregorianCalendar с isLenient = false (совместимо с minSdk = 24 без desugaring).
     */
    fun parseExifDateTime(
        dateTimeOriginal: String?,
        offsetTimeOriginal: String? = null,
        defaultTimeZone: TimeZone = TimeZone.getDefault(),
    ): Long? {
        val raw = dateTimeOriginal?.trim() ?: return null
        val match = EXIF_DATE_REGEX.matchEntire(raw) ?: return null

        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        val hour = match.groupValues[4].toIntOrNull() ?: return null
        val minute = match.groupValues[5].toIntOrNull() ?: return null
        val second = match.groupValues[6].toIntOrNull() ?: return null

        if (year !in 1970..2100) return null

        val timeZone = parseOffsetTimeZone(offsetTimeOriginal) ?: defaultTimeZone
        val calendar = GregorianCalendar(timeZone).apply {
            isLenient = false
            clear()
            set(year, month - 1, day, hour, minute, second)
        }

        return try {
            calendar.timeInMillis.takeIf { it > 0L }
        } catch (_: IllegalArgumentException) {
            // Несуществующая календарная дата вроде 2024:02:30
            null
        }
    }

    /**
     * Вычисляет итоговый timestamp (epoch millis) по приоритету:
     * 1) EXIF TAG_DATETIME_ORIGINAL (+ offset)
     * 2) MediaStore DATE_TAKEN (миллисекунды)
     * 3) MediaStore DATE_ADDED * 1000 (секунды -> миллисекунды)
     */
    fun resolveTimestamp(
        exifDateTime: String?,
        exifOffsetTime: String?,
        dateTakenMillis: Long?,
        dateAddedSeconds: Long?,
        defaultTimeZone: TimeZone = TimeZone.getDefault(),
    ): Long {
        parseExifDateTime(exifDateTime, exifOffsetTime, defaultTimeZone)?.let { return it }
        if (dateTakenMillis != null && dateTakenMillis > 0L) return dateTakenMillis
        if (dateAddedSeconds != null && dateAddedSeconds > 0L) return dateAddedSeconds * 1000L
        return 0L
    }

    /**
     * Извлекает год съёмки с учётом исходного часового пояса из EXIF (если он задан),
     * чтобы новогодние снимки около полуночи не съезжали на соседний год.
     */
    fun extractYear(
        timestampMillis: Long,
        exifOffsetTime: String? = null,
        defaultTimeZone: TimeZone = TimeZone.getDefault(),
    ): Int {
        if (timestampMillis <= 0L) return 0
        val timeZone = parseOffsetTimeZone(exifOffsetTime) ?: defaultTimeZone
        val calendar = GregorianCalendar(timeZone).apply {
            timeInMillis = timestampMillis
        }
        return calendar.get(Calendar.YEAR)
    }

    internal fun parseOffsetTimeZone(offsetTime: String?): TimeZone? {
        val raw = offsetTime?.trim() ?: return null
        if (raw.isEmpty()) return null
        if (raw.equals("Z", ignoreCase = true)) return TimeZone.getTimeZone("UTC")

        val match = OFFSET_REGEX.matchEntire(raw) ?: return null
        val sign = match.groupValues[1]
        val hours = match.groupValues[2].toIntOrNull() ?: return null
        val minutes = match.groupValues[3].toIntOrNull() ?: return null
        if (hours !in 0..14 || minutes !in 0..59) return null

        return TimeZone.getTimeZone("GMT$sign${match.groupValues[2]}:${match.groupValues[3]}")
    }
}
