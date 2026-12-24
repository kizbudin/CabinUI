package com.avante.launcher.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Pinned home screen app shortcut entry ordered by [sortOrder].
 */
@Entity(tableName = "pinned_apps")
data class PinnedAppEntity(
    @PrimaryKey
    val packageName: String,
    val label: String,
    val sortOrder: Int
)

@Dao
interface PinnedAppDao {
    @Query("SELECT * FROM pinned_apps ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<PinnedAppEntity>>

    @Query("SELECT * FROM pinned_apps ORDER BY sortOrder ASC")
    suspend fun getAll(): List<PinnedAppEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PinnedAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PinnedAppEntity>)

    @Query("DELETE FROM pinned_apps WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)

    @Query("SELECT MAX(sortOrder) FROM pinned_apps")
    suspend fun maxSortOrder(): Int?

    @Query("SELECT COUNT(*) FROM pinned_apps")
    suspend fun count(): Int
}
