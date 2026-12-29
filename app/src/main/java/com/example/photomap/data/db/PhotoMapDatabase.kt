// База данных Room (синглтон) для кэширования результатов парсинга EXIF между запусками
package com.example.photomap.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PhotoCacheEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PhotoMapDatabase : RoomDatabase() {

    abstract fun photoCacheDao(): PhotoCacheDao

    companion object {
        private const val DATABASE_NAME = "photomap-cache.db"

        @Volatile
        private var instance: PhotoMapDatabase? = null

        fun getInstance(context: Context): PhotoMapDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhotoMapDatabase::class.java,
                    DATABASE_NAME,
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
