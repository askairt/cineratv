package io.github.askairt.cineratv.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    LibraryItemEntity::class,
    WatchHistoryEntity::class,
    InstalledAddonEntity::class,
    RecentStreamEntity::class
  ],
  version = 3,
  exportSchema = false
)
abstract class CineraDatabase : RoomDatabase() {
  abstract fun libraryDao(): LibraryDao
  abstract fun watchHistoryDao(): WatchHistoryDao
  abstract fun addonDao(): AddonDao
  abstract fun recentStreamDao(): RecentStreamDao

  companion object {
    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE watch_history ADD COLUMN headersJson TEXT")
      }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE installed_addons ADD COLUMN catalogsJson TEXT")
      }
    }

    @Volatile
    private var INSTANCE: CineraDatabase? = null

    fun getInstance(context: Context): CineraDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          CineraDatabase::class.java,
          "cinera_tv.db"
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
