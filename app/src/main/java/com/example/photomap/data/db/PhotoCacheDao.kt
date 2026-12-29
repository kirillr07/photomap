// DAO для пакетного чтения, обновления и очистки кэша метаданных фотографий в Room
package com.example.photomap.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface PhotoCacheDao {

    @Query("SELECT * FROM photo_cache")
    suspend fun getAll(): List<PhotoCacheEntity>

    @Upsert
    suspend fun upsertAll(items: List<PhotoCacheEntity>)

    @Query("DELETE FROM photo_cache WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}
