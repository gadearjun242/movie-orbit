package com.example.data.local

import com.example.model.CastMember
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.Movie
import com.example.model.MovieAvailability
import com.example.model.NotificationItem
import com.example.model.NotificationKind
import com.example.model.WatchHistoryEntry
import com.example.network.MovieDto
import com.example.network.NotificationDto
import org.json.JSONArray
import org.json.JSONObject

object EntityMappers {
  fun MovieDto.toEntity(): MovieEntity {
    val castArray = JSONArray()
    cast.forEach { member ->
      castArray.put(
        JSONObject().apply {
          put("id", member.id)
          put("name", member.name)
          put("characterName", member.characterName)
          put("role", member.role)
          put("profileUrl", member.profileUrl ?: "")
        }
      )
    }
    return MovieEntity(
      id = id,
      title = title,
      originalTitle = originalTitle.ifBlank { title },
      synopsis = synopsis,
      releaseYear = releaseYear,
      releaseDateDisplay = releaseDateDisplay.ifBlank { releaseYear.toString() },
      runtimeMinutes = runtimeMinutes,
      genresCsv = genres.joinToString("|"),
      language = language,
      ageRating = ageRating,
      ratingOutOfFive = ratingOutOfFive,
      ratingSource = ratingSource,
      posterUrl = posterUrl,
      backdropUrl = backdropUrl,
      trailerUrl = trailerUrl,
      availability = availability,
      isFeatured = isFeatured,
      castJson = castArray.toString(),
      director = director,
      telegramChannelId = telegramChannelId,
      deliveredMessageId = deliveredMessageId,
    )
  }

  fun MovieEntity.toDomain(isFavorite: Boolean): Movie {
    val parsedCast = mutableListOf<CastMember>()
    if (castJson.isNotBlank()) {
      try {
        val arr = JSONArray(castJson)
        for (i in 0 until arr.length()) {
          val obj = arr.getJSONObject(i)
          parsedCast.add(
            CastMember(
              id = obj.optString("id"),
              name = obj.optString("name"),
              characterName = obj.optString("characterName"),
              role = obj.optString("role"),
              profileUrl = obj.optString("profileUrl").ifBlank { null },
            )
          )
        }
      } catch (_: Exception) {
      }
    }

    val parsedAvailability = runCatching { MovieAvailability.valueOf(availability) }
      .getOrDefault(MovieAvailability.CATALOGUE_ONLY)

    return Movie(
      id = id,
      title = title,
      originalTitle = originalTitle,
      synopsis = synopsis,
      releaseYear = releaseYear,
      releaseDateDisplay = releaseDateDisplay,
      runtimeMinutes = runtimeMinutes,
      genres = genresCsv.split("|").filter { it.isNotBlank() },
      language = language,
      ageRating = ageRating,
      ratingOutOfFive = ratingOutOfFive,
      ratingSource = ratingSource,
      posterUrl = posterUrl,
      backdropUrl = backdropUrl,
      trailerUrl = trailerUrl,
      availability = parsedAvailability,
      isFavorite = isFavorite,
      isFeatured = isFeatured,
      cast = parsedCast,
      director = director,
      telegramChannelId = telegramChannelId,
      deliveredMessageId = deliveredMessageId,
    )
  }

  fun WatchProgressEntity.toDomain(movie: Movie): WatchHistoryEntry =
    WatchHistoryEntry(
      movie = movie,
      watchedPositionMs = watchedPositionMs,
      totalDurationMs = totalDurationMs,
      lastWatchedLabel = lastWatchedLabel,
      isFinished = completed,
    )

  fun NotificationDto.toEntity(): NotificationEntity =
    NotificationEntity(
      id = publicId,
      title = title,
      body = body,
      timestampLabel = createdAt ?: "Just now",
      kind = kind,
      isUnread = !isRead,
      targetMovieId = targetMovieId,
      targetRoute = targetRoute,
    )

  fun NotificationEntity.toDomain(): NotificationItem {
    val parsedKind = parseNotificationKind(kind, hasMovieTarget = !targetMovieId.isNullOrBlank())
    return NotificationItem(
      id = id,
      title = title,
      body = body,
      timestampLabel = timestampLabel,
      kind = parsedKind,
      isUnread = isUnread,
      targetMovieId = targetMovieId,
      targetRoute = targetRoute,
    )
  }

  fun parseNotificationKind(rawKind: String?, hasMovieTarget: Boolean = false): NotificationKind {
    val normalized = rawKind.orEmpty().trim().uppercase()
    return when (normalized) {
      "NEW_MOVIE", "NEW_RELEASE", "MOVIE_ADDED", "MOVIE_PUBLISHED" -> NotificationKind.NEW_MOVIE
      "FAVORITE_UPDATE", "FAVORITE", "FAVOURITE" -> NotificationKind.FAVORITE_UPDATE
      "TELEGRAM_ACCOUNT", "ACCOUNT", "CHANNEL", "CHANNEL_UPDATE" -> NotificationKind.TELEGRAM_ACCOUNT
      "DOWNLOAD_COMPLETE", "DOWNLOAD", "OFFLINE_READY" -> NotificationKind.DOWNLOAD_COMPLETE
      "RECOMMENDATION", "FOR_YOU", "SUGGESTION" -> NotificationKind.RECOMMENDATION
      "ANNOUNCEMENT", "SYSTEM", "PROMO", "ADMIN", "ADMIN_MESSAGE", "GENERAL" -> NotificationKind.ANNOUNCEMENT
      else -> if (hasMovieTarget) NotificationKind.NEW_MOVIE else NotificationKind.ANNOUNCEMENT
    }
  }

  fun DownloadRecordEntity.toDomain(): DownloadRecord {
    val parsedStatus = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED)
    val percent = if (totalBytes > 0) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
    return DownloadRecord(
      movieId = movieId,
      title = title,
      progressPercent = if (parsedStatus == DownloadStatus.COMPLETED) 100 else percent,
      downloadedBytes = downloadedBytes,
      totalBytes = totalBytes,
      status = parsedStatus,
      posterUrl = posterUrl,
      speedBytesPerSec = speedBytesPerSec,
      errorMessage = errorMessage,
    )
  }
}
