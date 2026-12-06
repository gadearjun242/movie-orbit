package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    MovieEntity::class,
    FavoriteEntity::class,
    WatchProgressEntity::class,
    NotificationEntity::class,
    DownloadRecordEntity::class,
    SyncOutboxEntity::class,
    AdSessionStateEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class MovieOrbitDatabase : RoomDatabase() {
  abstract fun movieDao(): MovieDao
  abstract fun favoriteDao(): FavoriteDao
  abstract fun watchProgressDao(): WatchProgressDao
  abstract fun notificationDao(): NotificationDao
  abstract fun downloadRecordDao(): DownloadRecordDao
  abstract fun syncOutboxDao(): SyncOutboxDao
  abstract fun adSessionStateDao(): AdSessionStateDao

  companion object {
    @Volatile
    private var INSTANCE: MovieOrbitDatabase? = null

    fun getInstance(context: Context): MovieOrbitDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          MovieOrbitDatabase::class.java,
          "movieorbit_local.db",
        )
          .fallbackToDestructiveMigration(dropAllTables = true)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
