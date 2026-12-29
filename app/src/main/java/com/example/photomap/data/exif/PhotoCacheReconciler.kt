// Чистая логика сверки записей MediaStore с кэшем Room: что взять из кэша, что перепарсить и что удалить
package com.example.photomap.data.exif

data class CachedPhotoRecord(
    val id: Long,
    val dateModified: Long,
    val timestamp: Long,
    val lat: Double?,
    val lon: Double?,
    val year: Int,
    val indexedWithLocationAccess: Boolean,
)

data class CacheReconcileResult<T>(
    val cacheHits: List<CachedPhotoRecord>,
    val toParse: List<T>,
    val staleIdsToDelete: List<Long>,
)

object PhotoCacheReconciler {

    /**
     * Сравнивает актуальный список записей из MediaStore с сохранённым кэшем:
     * - cacheHits: совпали dateModified и статус ACCESS_MEDIA_LOCATION (можно сразу отдать в UI);
     * - toParse: новые, изменённые или проиндексированные с другим статусом ACCESS_MEDIA_LOCATION;
     * - staleIdsToDelete: ID, исчезнувшие из MediaStore (удалённые или отозванные при частичном доступе).
     */
    fun <T> reconcile(
        entries: List<T>,
        cachedRecords: List<CachedPhotoRecord>,
        hasMediaLocation: Boolean,
        idOf: (T) -> Long,
        dateModifiedOf: (T) -> Long,
    ): CacheReconcileResult<T> {
        val cachedById = HashMap<Long, CachedPhotoRecord>(cachedRecords.size)
        for (record in cachedRecords) {
            cachedById[record.id] = record
        }

        val currentIds = HashSet<Long>(entries.size)
        val cacheHits = ArrayList<CachedPhotoRecord>()
        val toParse = ArrayList<T>()

        for (entry in entries) {
            val id = idOf(entry)
            val dateModified = dateModifiedOf(entry)
            currentIds.add(id)

            val cached = cachedById[id]
            val isUpToDate = cached != null &&
                cached.dateModified == dateModified &&
                cached.indexedWithLocationAccess == hasMediaLocation

            if (isUpToDate) {
                cacheHits.add(cached)
            } else {
                toParse.add(entry)
            }
        }

        val staleIdsToDelete = cachedRecords.mapNotNull { record ->
            record.id.takeIf { it !in currentIds }
        }

        return CacheReconcileResult(
            cacheHits = cacheHits,
            toParse = toParse,
            staleIdsToDelete = staleIdsToDelete,
        )
    }
}
