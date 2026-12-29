// Фоновый батч-индексатор фотографий из MediaStore и EXIF на Dispatchers.IO
package com.example.photomap.data.exif

import android.content.ContentResolver
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.example.photomap.data.db.PhotoCacheDao
import com.example.photomap.data.db.PhotoCacheEntity
import com.example.photomap.data.model.PhotoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

data class IndexProgress(
    val processedCount: Int,
    val totalCount: Int,
    val items: List<PhotoItem>,
)

class PhotoIndexer(
    private val contentResolver: ContentResolver,
    private val photoCacheDao: PhotoCacheDao,
) {
    private data class MediaEntry(
        val id: Long,
        val uri: Uri,
        val dateTakenMillis: Long?,
        val dateAddedSeconds: Long?,
        val dateModifiedSeconds: Long,
    )

    private data class ExifMetadata(
        val lat: Double? = null,
        val lon: Double? = null,
        val dateTimeOriginal: String? = null,
        val offsetTimeOriginal: String? = null,
    )

    /**
     * Двухэтапно сканирует галерею:
     * 1) быстро читает список записей из MediaStore и сразу эмитит totalCount;
     * 2) батчами парсит EXIF (GPS + дата съёмки) и эмитит промежуточный прогресс.
     */
    fun indexPhotos(hasMediaLocation: Boolean): Flow<IndexProgress> = flow {
        val entries = queryMediaStoreEntries()
        val cachedRecords = photoCacheDao.getAll().map { entity ->
            CachedPhotoRecord(
                id = entity.id,
                dateModified = entity.dateModified,
                timestamp = entity.timestamp,
                lat = entity.lat,
                lon = entity.lon,
                year = entity.year,
                indexedWithLocationAccess = entity.indexedWithLocationAccess,
            )
        }

        val reconcile = PhotoCacheReconciler.reconcile(
            entries = entries,
            cachedRecords = cachedRecords,
            hasMediaLocation = hasMediaLocation,
            idOf = { it.id },
            dateModifiedOf = { it.dateModifiedSeconds },
        )

        // Удаляем из БД фото, исчезнувшие из галереи или отозванные при частичном доступе
        if (reconcile.staleIdsToDelete.isNotEmpty()) {
            reconcile.staleIdsToDelete.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
                photoCacheDao.deleteByIds(chunk)
            }
        }

        if (entries.isEmpty()) {
            emit(IndexProgress(processedCount = 0, totalCount = 0, items = emptyList()))
            return@flow
        }

        val indexed = ArrayList<PhotoItem>(entries.size)
        for (hit in reconcile.cacheHits) {
            indexed.add(
                PhotoItem(
                    id = hit.id,
                    uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, hit.id),
                    timestamp = hit.timestamp,
                    dateModified = hit.dateModified,
                    lat = hit.lat,
                    lon = hit.lon,
                    year = hit.year,
                ),
            )
        }

        // Мгновенно отдаём все попадания в кэш — карта и гистограмма появятся сразу
        emit(
            IndexProgress(
                processedCount = indexed.size,
                totalCount = entries.size,
                items = indexed.toList(),
            ),
        )

        if (reconcile.toParse.isEmpty()) return@flow

        val pendingCacheBatch = ArrayList<PhotoCacheEntity>(BATCH_SIZE)

        reconcile.toParse.forEachIndexed { index, entry ->
            currentCoroutineContext().ensureActive()

            val exif = readExifMetadata(entry.uri, hasMediaLocation)
            val validCoords = ExifParsers.validateCoordinates(exif.lat, exif.lon)
            val timestamp = ExifParsers.resolveTimestamp(
                exifDateTime = exif.dateTimeOriginal,
                exifOffsetTime = exif.offsetTimeOriginal,
                dateTakenMillis = entry.dateTakenMillis,
                dateAddedSeconds = entry.dateAddedSeconds,
            )
            val year = ExifParsers.extractYear(
                timestampMillis = timestamp,
                exifOffsetTime = exif.offsetTimeOriginal,
            )

            indexed.add(
                PhotoItem(
                    id = entry.id,
                    uri = entry.uri,
                    timestamp = timestamp,
                    dateModified = entry.dateModifiedSeconds,
                    lat = validCoords?.first,
                    lon = validCoords?.second,
                    year = year,
                ),
            )
            pendingCacheBatch.add(
                PhotoCacheEntity(
                    id = entry.id,
                    dateModified = entry.dateModifiedSeconds,
                    timestamp = timestamp,
                    lat = validCoords?.first,
                    lon = validCoords?.second,
                    year = year,
                    indexedWithLocationAccess = hasMediaLocation,
                ),
            )

            val isBatchFull = pendingCacheBatch.size >= BATCH_SIZE
            val isLast = index == reconcile.toParse.lastIndex
            if (isBatchFull || isLast) {
                photoCacheDao.upsertAll(pendingCacheBatch.toList())
                pendingCacheBatch.clear()
                emit(
                    IndexProgress(
                        processedCount = indexed.size,
                        totalCount = entries.size,
                        items = indexed.toList(),
                    ),
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun queryMediaStoreEntries(): List<MediaEntry> {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val entries = mutableListOf<MediaEntry>()

        contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dateTakenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
            val dateAddedCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            val dateModifiedCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                val dateTaken = if (dateTakenCol >= 0 && !cursor.isNull(dateTakenCol)) {
                    cursor.getLong(dateTakenCol)
                } else {
                    null
                }
                val dateAdded = if (dateAddedCol >= 0 && !cursor.isNull(dateAddedCol)) {
                    cursor.getLong(dateAddedCol)
                } else {
                    null
                }
                val dateModified = if (dateModifiedCol >= 0 && !cursor.isNull(dateModifiedCol)) {
                    cursor.getLong(dateModifiedCol)
                } else {
                    0L
                }

                entries.add(
                    MediaEntry(
                        id = id,
                        uri = uri,
                        dateTakenMillis = dateTaken,
                        dateAddedSeconds = dateAdded,
                        dateModifiedSeconds = dateModified,
                    ),
                )
            }
        }

        return entries
    }

    private fun readExifMetadata(uri: Uri, hasMediaLocation: Boolean): ExifMetadata {
        // На Android 10+ (API 29+) для чтения GPS-тегов нужно обернуть Uri через setRequireOriginal
        val targetUri = if (hasMediaLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                MediaStore.setRequireOriginal(uri)
            } catch (_: SecurityException) {
                uri
            } catch (_: UnsupportedOperationException) {
                uri
            }
        } else {
            uri
        }

        return try {
            openAndParseExif(targetUri)
        } catch (_: SecurityException) {
            // Fallback: если setRequireOriginal всё же отклонён системой, читаем хотя бы дату съёмки
            if (targetUri != uri) {
                runCatching { openAndParseExif(uri) }.getOrDefault(ExifMetadata())
            } else {
                ExifMetadata()
            }
        } catch (_: Exception) {
            // Битый или неподдерживаемый формат файла не должен ронять всю индексацию
            ExifMetadata()
        }
    }

    private fun openAndParseExif(uri: Uri): ExifMetadata {
        contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            val latLong = exif.latLong
            return ExifMetadata(
                lat = latLong?.getOrNull(0),
                lon = latLong?.getOrNull(1),
                dateTimeOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),
                offsetTimeOriginal = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL),
            )
        }
        return ExifMetadata()
    }

    private companion object {
        const val BATCH_SIZE = 50
        const val DELETE_CHUNK_SIZE = 500
    }
}
