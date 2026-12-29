// Утилиты форматирования даты/координат снимка и открытия фото в системной галерее
package com.example.photomap.ui.sheet

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object PhotoSheetUtils {

    private const val DATE_TIME_PATTERN = "d MMM yyyy, HH:mm"

    /**
     * Форматирует timestamp (epoch millis) в читаемую дату и время.
     * Экземпляр SimpleDateFormat создаётся локально (потокобезопасно и совместимо с minSdk = 24).
     */
    fun formatPhotoDateTime(
        timestampMillis: Long,
        locale: Locale = Locale.getDefault(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String {
        if (timestampMillis <= 0L) return "Дата неизвестна"
        val formatter = SimpleDateFormat(DATE_TIME_PATTERN, locale).apply {
            this.timeZone = timeZone
        }
        return formatter.format(Date(timestampMillis))
    }

    /**
     * Форматирует пару GPS-координат для отображения в Bottom Sheet.
     */
    fun formatCoordinates(lat: Double?, lon: Double?): String {
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) return "—"
        return String.format(Locale.US, "%.5f, %.5f", lat, lon)
    }

    /**
     * Открывает фотографию по content:// Uri в системном просмотрщике/галерее.
     * Возвращает true, если системная Activity успешно запущена.
     */
    fun openInGallery(context: Context, uri: Uri): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
