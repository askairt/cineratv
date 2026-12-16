package io.github.askairt.cineratv.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    LibraryItemEntity::class,
    WatchHistoryEntity::class,
    InstalledAddonEntity::class,
    RecentStreamEntity::class
  ],
  version = 1,
  exportSchema = false
)
abstract class CineraDatabase : RoomDatabase() {
  abstract fun libraryDao(): LibraryDao
  abstract fun watchHistoryDao(): WatchHistoryDao
  abstract fun addonDao(): AddonDao
  abstract fun recentStreamDao(): RecentStreamDao

  companion object {
    @Volatile
    private var INSTANCE: CineraDatabase? = null

    fun getInstance(context: Context): CineraDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          CineraDatabase::class.java,
          "cinera_tv.db"
        ).fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
