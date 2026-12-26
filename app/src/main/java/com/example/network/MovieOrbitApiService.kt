package com.example.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface MovieOrbitApiService {
  @POST("auth/telegram/start")
  suspend fun startTelegramAuth(@Body body: AuthStartRequestDto): Response<AuthStartResponseDto>

  @POST("auth/telegram/phone-start")
  suspend fun startPhoneTelegramAuth(@Body body: AuthStartRequestDto): Response<PhoneAuthStartResponseDto>

  @GET("auth/telegram/status")
  suspend fun getTelegramAuthStatus(
    @Query("nonce") nonce: String,
    @Query("deviceId") deviceId: String,
  ): Response<AuthStatusResponseDto>

  @POST("auth/telegram/exchange")
  suspend fun exchangeTelegramAuthClaim(@Body body: AuthExchangeRequestDto): Response<AuthResponseDto>

  @POST("auth/telegram/callback")
  suspend fun completeTelegramAuth(@Body body: AuthCallbackRequestDto): Response<AuthResponseDto>

  @POST("auth/telegram/refresh")
  suspend fun refreshTokens(@Body body: RefreshRequestDto): Response<TokenPairDto>

  @POST("auth/logout")
  suspend fun logout(): Response<Map<String, Boolean>>

  @GET("auth/me")
  suspend fun getMe(): Response<MeResponseDto>

  @DELETE("auth/me")
  suspend fun deleteAccount(): Response<Map<String, Boolean>>

  @POST("telegram/channel/challenge")
  suspend fun createChannelChallenge(@Body body: ChannelChallengeRequestDto): Response<ChannelChallengeResponseDto>

  @POST("telegram/channel/verify-pairing")
  suspend fun verifyChannelPairing(@Body body: VerifyPairingRequestDto): Response<Map<String, Any>>

  @GET("telegram/channel/status")
  suspend fun getChannelStatus(): Response<ChannelStatusResponseDto>

  @POST("telegram/channel/disconnect")
  suspend fun disconnectChannel(): Response<Map<String, Any>>

  @GET("telegram/tdlib-params")
  suspend fun getTdlibParams(): Response<TdlibParamsResponseDto>

  @GET("movies")
  suspend fun listMovies(@Query("q") query: String? = null): Response<MoviesListResponseDto>

  @GET("movies/{id}")
  suspend fun getMovieDetails(@Path("id") movieId: String): Response<MovieDetailResponseDto>

  @GET("recommendations")
  suspend fun getRecommendations(): Response<MoviesListResponseDto>

  @GET("movies/{id}/download-manifest")
  suspend fun getDownloadManifest(
    @Path("id") movieId: String,
    @Query("quality") quality: String? = null,
    @Query("assetId") assetId: String? = null,
  ): Response<DownloadManifestDto>

  @PUT("favorites/{movieId}")
  suspend fun addFavorite(@Path("movieId") movieId: String): Response<Map<String, Any>>

  @DELETE("favorites/{movieId}")
  suspend fun removeFavorite(@Path("movieId") movieId: String): Response<Map<String, Any>>

  @GET("history")
  suspend fun listHistory(): Response<WatchHistoryResponseDto>

  @DELETE("history")
  suspend fun clearHistory(): Response<Map<String, Any>>

  @PUT("progress/{movieId}")
  suspend fun updateWatchProgress(
    @Path("movieId") movieId: String,
    @Body body: ProgressPutRequestDto,
  ): Response<Map<String, Any>>

  @GET("users/me/preferences")
  suspend fun getPreferences(): Response<PreferencesResponseDto>

  @PUT("users/me/preferences")
  suspend fun updatePreferences(@Body body: PreferencesDto): Response<Map<String, Any>>

  @PUT("users/me/devices")
  suspend fun registerDevice(@Body body: DeviceRegisterRequestDto): Response<Map<String, Any>>

  @GET("notifications")
  suspend fun listNotifications(): Response<NotificationsResponseDto>

  @PATCH("notifications/read-all")
  suspend fun markAllNotificationsRead(): Response<Map<String, Any>>

  @PATCH("notifications/{id}/read")
  suspend fun markNotificationRead(@Path("id") id: String): Response<Map<String, Any>>

  @GET("ads/eligible")
  suspend fun getEligibleAds(@Query("placement") placement: String? = null): Response<AdsEligibleResponseDto>

  @POST("ads/events")
  suspend fun recordAdEvent(@Body body: AdEventRequestDto): Response<Map<String, Any>>

  @POST("analytics/events")
  suspend fun recordAnalyticsEvent(@Body body: AnalyticsEventRequestDto): Response<Map<String, Any>>
}
