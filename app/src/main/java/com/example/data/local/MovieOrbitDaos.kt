package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MovieDao {
  @Query("SELECT * FROM movies ORDER BY releaseYear DESC, title ASC")
  fun observeMovies(): Flow<List<MovieEntity>>

  @Query("SELECT * FROM movies WHERE id = :movieId LIMIT 1")
  suspend fun findById(movieId: String): MovieEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(movies: List<MovieEntity>)

  @Query("DELETE FROM movies WHERE id NOT IN (:activeIds)")
  suspend fun deleteNotIn(activeIds: List<String>)

  @Query("DELETE FROM movies")
  suspend fun clearAll()
}

@Dao
interface FavoriteDao {
  @Query("SELECT * FROM favorites ORDER BY createdAtMs DESC")
  fun observeFavorites(): Flow<List<FavoriteEntity>>

  @Query("SELECT * FROM favorites")
  suspend fun listAllOnce(): List<FavoriteEntity>

  @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE movieId = :movieId)")
  suspend fun isFavorite(movieId: String): Boolean

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(favorite: FavoriteEntity)

  @Query("DELETE FROM favorites WHERE movieId = :movieId")
  suspend fun deleteByMovieId(movieId: String)

  @Query("DELETE FROM favorites")
  suspend fun clearAll()
}

@Dao
interface WatchProgressDao {
  @Query("SELECT * FROM watch_progress ORDER BY updatedAtMs DESC")
  fun observeAll(): Flow<List<WatchProgressEntity>>

  @Query("SELECT * FROM watch_progress WHERE movieId = :movieId LIMIT 1")
  suspend fun findByMovieId(movieId: String): WatchProgressEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: WatchProgressEntity)

  @Query("DELETE FROM watch_progress")
  suspend fun clearAll()
}

@Dao
interface NotificationDao {
  @Query("SELECT * FROM notifications ORDER BY createdAtMs DESC")
  fun observeAll(): Flow<List<NotificationEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(items: List<NotificationEntity>)

  @Query("UPDATE notifications SET isUnread = 0 WHERE id = :id")
  suspend fun markRead(id: String)

  @Query("UPDATE notifications SET isUnread = 0")
  suspend fun markAllRead()

  @Query("DELETE FROM notifications")
  suspend fun clearAll()
}

@Dao
interface DownloadRecordDao {
  @Query("SELECT * FROM download_records ORDER BY updatedAtMs DESC")
  fun observeAll(): Flow<List<DownloadRecordEntity>>

  @Query("SELECT * FROM download_records WHERE movieId = :movieId LIMIT 1")
  suspend fun findByMovieId(movieId: String): DownloadRecordEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(record: DownloadRecordEntity)

  @Query("DELETE FROM download_records WHERE movieId = :movieId")
  suspend fun deleteByMovieId(movieId: String)

  @Query("DELETE FROM download_records")
  suspend fun clearAll()
}

@Dao
interface SyncOutboxDao {
  @Query("SELECT * FROM sync_outbox ORDER BY createdAtMs ASC")
  suspend fun listPending(): List<SyncOutboxEntity>

  @Query("SELECT COUNT(*) FROM sync_outbox")
  fun observePendingCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun enqueue(item: SyncOutboxEntity)

  @Query("DELETE FROM sync_outbox WHERE id = :id")
  suspend fun remove(id: String)

  @Query("UPDATE sync_outbox SET retryCount = retryCount + 1 WHERE id = :id")
  suspend fun incrementRetry(id: String)

  @Query("DELETE FROM sync_outbox")
  suspend fun clearAll()
}

@Dao
interface AdSessionStateDao {
  @Query("SELECT * FROM ad_session_state WHERE movieId = :movieId LIMIT 1")
  suspend fun findByMovieId(movieId: String): AdSessionStateEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(state: AdSessionStateEntity)

  @Query("DELETE FROM ad_session_state")
  suspend fun clearAll()
}
