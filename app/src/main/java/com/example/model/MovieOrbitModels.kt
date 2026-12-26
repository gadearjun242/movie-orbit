package com.example.model

enum class MovieAvailability {
  AVAILABLE_IN_CHANNEL,
  DELIVERY_PENDING,
  CATALOGUE_ONLY,
  UNAVAILABLE,
}

data class CastMember(
  val id: String,
  val name: String,
  val characterName: String,
  val role: String,
  val profileUrl: String? = null,
)

data class VideoQualityOption(
  val assetId: String,
  val qualityLabel: String,
  val fileName: String = "",
  val fileSizeBytes: Long = 0L,
  val durationSeconds: Int = 0,
  val codec: String = "",
  val isDefault: Boolean = false,
  val telegramChannelId: String? = null,
  val deliveredMessageId: Long? = null,
)

data class Movie(
  val id: String,
  val title: String,
  val originalTitle: String = title,
  val synopsis: String,
  val releaseYear: Int,
  val releaseDateDisplay: String,
  val runtimeMinutes: Int,
  val genres: List<String>,
  val language: String,
  val ageRating: String,
  val ratingOutOfFive: Double,
  val ratingSource: String = "TMDB",
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val trailerUrl: String? = null,
  val availability: MovieAvailability = MovieAvailability.CATALOGUE_ONLY,
  val isFavorite: Boolean = false,
  val isFeatured: Boolean = false,
  val cast: List<CastMember> = emptyList(),
  val director: String = "",
  val telegramChannelId: String? = null,
  val deliveredMessageId: Long? = null,
  val videoQualities: List<VideoQualityOption> = emptyList(),
)

data class WatchHistoryEntry(
  val movie: Movie,
  val watchedPositionMs: Long,
  val totalDurationMs: Long,
  val lastWatchedLabel: String,
  val isFinished: Boolean,
)

enum class NotificationKind {
  NEW_MOVIE,
  FAVORITE_UPDATE,
  TELEGRAM_ACCOUNT,
  DOWNLOAD_COMPLETE,
  RECOMMENDATION,
  ANNOUNCEMENT,
}

data class NotificationItem(
  val id: String,
  val title: String,
  val body: String,
  val timestampLabel: String,
  val kind: NotificationKind,
  val isUnread: Boolean,
  val targetMovieId: String? = null,
  val targetRoute: String? = null,
)

enum class TelegramAuthUiState {
  DEFAULT,
  LOADING,
  CANCELLED,
  FAILED,
  CONNECTED,
}

enum class PersonalChannelState {
  NOT_CREATED,
  CONSENT_REQUIRED,
  AWAITING_QR_APPROVAL,
  CREATING_CHANNEL,
  VERIFYING_NONCE,
  CONNECTED,
  ACTION_NEEDED,
  FAILED,
}

data class UserProfile(
  val displayName: String,
  val username: String,
  val avatarUrl: String? = null,
  val isSignedIn: Boolean = false,
)

data class PersonalChannelInfo(
  val channelTitle: String = "MovieOrbit — My Movies",
  val state: PersonalChannelState = PersonalChannelState.NOT_CREATED,
  val botUsername: String = "",
  val qrDeepLinkUrl: String? = null,
  val errorMessage: String? = null,
)

data class UserPreferences(
  val favoriteGenres: Set<String> = emptySet(),
  val preferredLanguages: Set<String> = emptySet(),
  val appearanceMode: String = "Dark",
  val playbackQuality: String = "Auto quality",
  val wifiOnlyDownloads: Boolean = false,
  val notificationsEnabled: Boolean = true,
  val recommendationsConsent: Boolean = true,
  val analyticsConsent: Boolean = false,
  val appLanguage: String = "English",
)

enum class MovieSortOption(val label: String) {
  RELEVANCE("Relevance"),
  POPULAR("Popular"),
  TOP_RATED("Top rated"),
  LATEST("Latest"),
}

data class SearchFilterState(
  val query: String = "",
  val sortBy: MovieSortOption = MovieSortOption.RELEVANCE,
  val selectedGenres: Set<String> = emptySet(),
  val releaseYearFilter: String = "Any year",
  val minRating: Double? = null,
  val availableOnly: Boolean = false,
)

enum class PlayerPreviewMode {
  PLAYING,
  PAUSED,
  BUFFERING,
  FINISHED,
  ERROR,
  UNAVAILABLE,
}

enum class DownloadStatus {
  QUEUED,
  DOWNLOADING,
  PAUSED,
  COMPLETED,
  FAILED,
}

data class DownloadRecord(
  val movieId: String,
  val title: String,
  val progressPercent: Int,
  val downloadedBytes: Long,
  val totalBytes: Long,
  val status: DownloadStatus,
  val posterUrl: String? = null,
  val speedBytesPerSec: Long = 0L,
  val errorMessage: String = "",
)

data class BackendConnectionConfig(
  val apiBaseUrl: String,
  val isBackendReachable: Boolean = false,
  val isMongoConfigured: Boolean = false,
  val isTelegramConfigured: Boolean = false,
)
