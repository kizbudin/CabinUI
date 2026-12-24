package com.avante.launcher.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Serialized JSON weather cache for instant offline startup rendering.
 */
@Entity(tableName = "weather_cache")
data class WeatherCacheEntity(
    @PrimaryKey
    val id: Int = SINGLETON_ID,
    val weatherJson: String,
    val updatedAt: Long
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}

@Dao
interface WeatherCacheDao {
    @Query("SELECT * FROM weather_cache WHERE id = 1 LIMIT 1")
    suspend fun getLatest(): WeatherCacheEntity?

    @Query("SELECT * FROM weather_cache WHERE id = 1 LIMIT 1")
    fun observeLatest(): Flow<WeatherCacheEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: WeatherCacheEntity)
}
