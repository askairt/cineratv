package io.github.askairt.cineratv.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {
  @Query("SELECT * FROM library_items ORDER BY addedAt DESC")
  fun observeLibrary(): Flow<List<LibraryItemEntity>>

  @Query("SELECT EXISTS(SELECT 1 FROM library_items WHERE id = :id)")
  fun observeIsInLibrary(id: String): Flow<Boolean>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(item: LibraryItemEntity)

  @Query("SELECT * FROM library_items")
  suspend fun getAll(): List<LibraryItemEntity>

  @Query("DELETE FROM library_items WHERE id = :id")
  suspend fun deleteById(id: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(items: List<LibraryItemEntity>)

  @Query("DELETE FROM library_items")
  suspend fun clearAll()
}

@Dao
interface WatchHistoryDao {
  @Query("SELECT * FROM watch_history ORDER BY updatedAt DESC LIMIT 20")
  fun observeContinueWatching(): Flow<List<WatchHistoryEntity>>

  @Query("SELECT * FROM watch_history WHERE `key` = :key LIMIT 1")
  suspend fun getByKey(key: String): WatchHistoryEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: WatchHistoryEntity)

  @Query("DELETE FROM watch_history WHERE `key` = :key")
  suspend fun deleteByKey(key: String)

  @Query("SELECT * FROM watch_history")
  suspend fun getAll(): List<WatchHistoryEntity>

  @Query("DELETE FROM watch_history")
  suspend fun clearAll()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(entries: List<WatchHistoryEntity>)
}

@Dao
interface AddonDao {
  @Query("SELECT * FROM installed_addons ORDER BY installedAt ASC")
  fun observeAddons(): Flow<List<InstalledAddonEntity>>

  @Query("SELECT * FROM installed_addons WHERE enabled = 1 ORDER BY installedAt ASC")
  suspend fun getEnabledAddons(): List<InstalledAddonEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(addon: InstalledAddonEntity)

  @Query("UPDATE installed_addons SET enabled = :enabled WHERE id = :id")
  suspend fun setEnabled(id: String, enabled: Boolean)

  @Query("DELETE FROM installed_addons WHERE id = :id")
  suspend fun deleteById(id: String)

  @Query("SELECT * FROM installed_addons ORDER BY installedAt ASC")
  suspend fun getAll(): List<InstalledAddonEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(addons: List<InstalledAddonEntity>)

  @Query("DELETE FROM installed_addons")
  suspend fun clearAll()
}

@Dao
interface RecentStreamDao {
  @Query("SELECT * FROM recent_streams ORDER BY playedAt DESC LIMIT 15")
  fun observeRecentStreams(): Flow<List<RecentStreamEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entry: RecentStreamEntity)

  @Query("DELETE FROM recent_streams WHERE uri = :uri")
  suspend fun deleteByUri(uri: String)

  @Query("DELETE FROM recent_streams WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("SELECT * FROM recent_streams ORDER BY playedAt DESC")
  suspend fun getAll(): List<RecentStreamEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(entries: List<RecentStreamEntity>)

  @Query("DELETE FROM recent_streams")
  suspend fun clearAll()
}
