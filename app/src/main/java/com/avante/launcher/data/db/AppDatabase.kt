package com.avante.launcher.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Room 2.6.1 database storing offline LRC lyrics, pinned home shortcuts, and weather cache.
 */
@Database(
    entities = [
        LyricsEntity::class,
        PinnedAppEntity::class,
        WeatherCacheEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun lyricsDao(): LyricsDao
    abstract fun pinnedAppDao(): PinnedAppDao
    abstract fun weatherCacheDao(): WeatherCacheDao

    companion object {
        private const val DATABASE_NAME = "avante_launcher.db"

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { instance = it }
            }
        }
    }
}
