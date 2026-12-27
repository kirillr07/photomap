// Лёгкая модель метаданных фотографии для индекса, карты и гистограммы (без Bitmap)
package com.example.photomap.data.model

import android.net.Uri

data class PhotoItem(
    val id: Long,
    val uri: Uri,
    val timestamp: Long,      // время съёмки в миллисекундах (epoch millis)
    val dateModified: Long,   // время изменения файла в секундах из MediaStore (для кэша Room на этапе 7)
    val lat: Double?,         // null, если координат нет или они невалидны
    val lon: Double?,
    val year: Int,            // год съёмки для раскраски точек и гистограммы (0, если дата неизвестна)
) {
    val hasLocation: Boolean
        get() = lat != null && lon != null
}
