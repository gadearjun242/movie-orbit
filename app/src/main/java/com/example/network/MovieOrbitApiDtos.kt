package com.example.network

data class AuthStartRequestDto(
  val deviceId: String,
  val platform: String = "android",
  val appVersion: String = "1.0.0",
)

data class AuthStartResponseDto(
  val stateNonce: String,
  val botUsername: String,
  val telegramDeepLink: String,
  val callbackRedirectUri: String,
  val expiresInSeconds: Int,
)

data class PhoneAuthStartResponseDto(
  val configured: Boolean = false,
  val stateNonce: String = "",
  val botUsername: String = "",
  val apiId: Int = 0,
  val apiHash: String = "",
  val expiresInSeconds: Int = 600,
)

data class AuthStatusResponseDto(
  val status: String = "PENDING",
  val accessToken: String? = null,
  val refreshToken: String? = null,
  val user: UserSummaryDto? = null,
  val personalChannel: ChannelSummaryDto? = null,
)

data class AuthExchangeRequestDto(
  val nonce: String,
  val claimCode: String,
  val deviceId: String,
  val platform: String = "android",
  val appVersion: String = "1.0.0",
)

data class AuthCallbackRequestDto(
  val id: String,
  val first_name: String,
  val last_name: String? = null,
  val username: String? = null,
  val photo_url: String? = null,
  val auth_date: String,
  val hash: String,
  val deviceId: String,
  val platform: String = "android",
  val appVersion: String = "1.0.0",
)

data class UserSummaryDto(
  val id: String,
  val displayName: String,
  val username: String = "",
  val avatarUrl: String? = null,
)

data class ChannelSummaryDto(
  val status: String = "NOT_CREATED",
  val channelTitle: String = "MovieOrbit — My Movies",
  val botUsername: String = "",
)

data class AuthResponseDto(
  val accessToken: String,
  val refreshToken: String,
  val user: UserSummaryDto,
  val personalChannel: ChannelSummaryDto?,
)

data class RefreshRequestDto(
  val refreshToken: String,
  val deviceId: String,
)

data class TokenPairDto(
  val accessToken: String,
  val refreshToken: String,
)

data class MeResponseDto(
  val user: UserSummaryDto,
  val personalChannel: ChannelSummaryDto?,
)

data class ChannelChallengeRequestDto(val consentAccepted: Boolean = true)

data class ChannelChallengeResponseDto(
  val qrDeepLinkUrl: String,
  val botStartUrl: String,
  val botUsername: String,
  val channelTitle: String,
  val pairingNonce: String,
  val expiresAt: String,
)

data class VerifyPairingRequestDto(
  val nonce: String,
  val telegramChannelId: String,
  val channelTitle: String? = null,
)

data class ChannelStatusResponseDto(
  val connectionStatus: String,
  val personalChannel: ChannelSummaryDto,
)

data class CastMemberDto(
  val id: String = "",
  val name: String = "",
  val characterName: String = "",
  val role: String = "",
  val profileUrl: String? = null,
)

data class VideoQualityVariantDto(
  val assetId: String = "",
  val qualityLabel: String = "HD",
  val fileName: String = "",
  val fileSizeBytes: Long = 0L,
  val durationSeconds: Int = 0,
  val codec: String = "",
  val isDefault: Boolean = false,
  val telegramChannelId: String? = null,
  val deliveredMessageId: Long? = null,
)

data class MovieDto(
  val id: String,
  val title: String,
  val originalTitle: String = "",
  val synopsis: String = "",
  val releaseYear: Int = 2025,
  val releaseDateDisplay: String = "",
  val runtimeMinutes: Int = 0,
  val genres: List<String> = emptyList(),
  val language: String = "English",
  val ageRating: String = "NR",
  val ratingOutOfFive: Double = 0.0,
  val ratingSource: String = "TMDB",
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val trailerUrl: String? = null,
  val availability: String = "CATALOGUE_ONLY",
  val isFavorite: Boolean = false,
  val isFeatured: Boolean = false,
  val cast: List<CastMemberDto> = emptyList(),
  val director: String = "",
  val telegramChannelId: String? = null,
  val deliveredMessageId: Long? = null,
  val videoQualities: List<VideoQualityVariantDto> = emptyList(),
)

data class MoviesListResponseDto(
  val movies: List<MovieDto> = emptyList(),
  val total: Int = 0,
)

data class MovieDetailResponseDto(
  val movie: MovieDto,
  val related: List<MovieDto> = emptyList(),
)

data class DownloadManifestDto(
  val movieId: String,
  val assetId: String = "",
  val selectedQuality: String = "",
  val fileName: String,
  val mimeType: String,
  val fileSizeBytes: Long,
  val sha256Checksum: String,
  val streamUrl: String,
  val telegramChannelId: String = "",
  val deliveredMessageId: Long = 0L,
  val deliveryState: String = "CATALOGUE_ONLY",
  val qualities: List<VideoQualityVariantDto> = emptyList(),
)

data class TdlibParamsResponseDto(
  val configured: Boolean = false,
  val apiId: Int = 0,
  val apiHash: String = "",
  val botUsername: String = "",
)

data class ProgressPutRequestDto(
  val positionMs: Long,
  val durationMs: Long,
  val completed: Boolean,
  val clientUpdatedAt: String,
)

data class WatchProgressRecordDto(
  val movieId: String,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val completed: Boolean = false,
  val clientUpdatedAt: String? = null,
)

data class WatchHistoryResponseDto(
  val history: List<WatchProgressRecordDto> = emptyList(),
)

data class PreferencesDto(
  val favoriteGenres: List<String> = emptyList(),
  val preferredLanguages: List<String> = emptyList(),
  val dismissedMovieIds: List<String> = emptyList(),
  val playbackQuality: String = "Auto quality",
  val wifiOnlyDownloads: Boolean = false,
  val notificationsEnabled: Boolean = true,
  val recommendationsConsent: Boolean = true,
  val analyticsConsent: Boolean = false,
  val appLanguage: String = "English",
  val clientUpdatedAt: String? = null,
)

data class PreferencesResponseDto(
  val preferences: PreferencesDto? = null,
)

data class DeviceRegisterRequestDto(
  val deviceId: String,
  val platform: String = "android",
  val appVersion: String = "1.0.0",
  val fcmToken: String? = null,
)

data class NotificationDto(
  val publicId: String,
  val title: String,
  val body: String,
  val kind: String,
  val targetMovieId: String? = null,
  val targetRoute: String? = null,
  val isRead: Boolean = false,
  val createdAt: String? = null,
)

data class NotificationsResponseDto(
  val notifications: List<NotificationDto> = emptyList(),
)

data class AdCampaignDto(
  val id: String,
  val title: String,
  val advertiserName: String,
  val placement: String,
  val mediaType: String,
  val mediaUrl: String,
  val clickThroughUrl: String = "",
  val durationSeconds: Int = 15,
  val skipAfterSeconds: Int = 5,
)

data class AdsEligibleResponseDto(
  val ads: List<AdCampaignDto> = emptyList(),
)

data class AdEventRequestDto(
  val idempotencyKey: String,
  val campaignId: String,
  val movieId: String = "",
  val sessionId: String = "",
  val slotIndex: Int = 0,
  val eventType: String,
)

data class AnalyticsEventRequestDto(
  val eventId: String,
  val movieId: String = "",
  val sessionId: String = "",
  val eventType: String,
  val watchedMs: Long = 0,
  val completionPercent: Int = 0,
)
