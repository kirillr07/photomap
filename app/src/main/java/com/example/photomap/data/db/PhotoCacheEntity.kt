// Сущность Room для локального кэша метаданных фотографии (EXIF GPS + дата + флаг прав доступа)
package com.example.photomap.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "photo_cache")
data class PhotoCacheEntity(
    @PrimaryKey
    val id: Long,
    val dateModified: Long,
    val timestamp: Long,
    val lat: Double?,
    val lon: Double?,
    val year: Int,
    val indexedWithLocationAccess: Boolean,
)
