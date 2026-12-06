package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "movies")
data class MovieEntity(
  @PrimaryKey val id: String,
  val title: String,
  val originalTitle: String,
  val synopsis: String,
  val releaseYear: Int,
  val releaseDateDisplay: String,
  val runtimeMinutes: Int,
  val genresCsv: String,
  val language: String,
  val ageRating: String,
  val ratingOutOfFive: Double,
  val ratingSource: String,
  val posterUrl: String?,
  val backdropUrl: String?,
  val trailerUrl: String?,
  val availability: String,
  val isFeatured: Boolean,
  val castJson: String,
  val director: String,
  val telegramChannelId: String? = null,
  val deliveredMessageId: Long? = null,
  val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
  @PrimaryKey val movieId: String,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "watch_progress")
data class WatchProgressEntity(
  @PrimaryKey val movieId: String,
  val watchedPositionMs: Long,
  val totalDurationMs: Long,
  val completed: Boolean,
  val lastWatchedLabel: String,
  val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "notifications")
data class NotificationEntity(
  @PrimaryKey val id: String,
  val title: String,
  val body: String,
  val timestampLabel: String,
  val kind: String,
  val isUnread: Boolean,
  val targetMovieId: String?,
  val targetRoute: String?,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "download_records")
data class DownloadRecordEntity(
  @PrimaryKey val movieId: String,
  val title: String,
  val localFilePath: String,
  val sha256Checksum: String,
  val downloadedBytes: Long,
  val totalBytes: Long,
  val status: String,
  val workRequestId: String,
  val updatedAtMs: Long = System.currentTimeMillis(),
  val posterUrl: String? = null,
  val speedBytesPerSec: Long = 0L,
  val errorMessage: String = "",
)

@Entity(tableName = "sync_outbox")
data class SyncOutboxEntity(
  @PrimaryKey val id: String,
  val operationType: String,
  val targetId: String,
  val payloadJson: String,
  val clientUpdatedAtIso: String,
  val retryCount: Int = 0,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "ad_session_state")
data class AdSessionStateEntity(
  @PrimaryKey val movieId: String,
  val sessionId: String,
  val preRollShown: Boolean,
  val midRollCount: Int,
  val lastAdContentPositionMs: Long,
  val shownSlotsCsv: String,
  val updatedAtMs: Long = System.currentTimeMillis(),
)
