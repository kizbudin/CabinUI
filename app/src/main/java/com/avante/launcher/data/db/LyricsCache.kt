package com.avante.launcher.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Offline LRC cache keyed by SHA-1 of normalized "artist|title".
 */
@Entity(tableName = "lyrics_cache")
data class LyricsEntity(
    @PrimaryKey
    val trackKey: String,
    val artist: String,
    val title: String,
    val rawLrc: String,
    val updatedAt: Long
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics_cache WHERE trackKey = :trackKey LIMIT 1")
    suspend fun getByKey(trackKey: String): LyricsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LyricsEntity)

    @Query("DELETE FROM lyrics_cache WHERE trackKey = :trackKey")
    suspend fun deleteByKey(trackKey: String)

    @Query("DELETE FROM lyrics_cache")
    suspend fun clearAll()
}
