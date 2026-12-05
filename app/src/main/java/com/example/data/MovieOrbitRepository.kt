package com.example.data

import com.example.BuildConfig
import com.example.model.BackendConnectionConfig
import com.example.model.DownloadRecord
import com.example.model.Movie
import com.example.model.NotificationItem
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.SearchFilterState
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.security.DeviceCryptoVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Local-first MovieOrbit repository.
 * Starts strictly empty (0 fake movies, 0 fake history, 0 fake notifications) until the
 * MovieOrbit backend and user's personal Telegram channel are configured and synced.
 */
class MovieOrbitRepository(
  private val sessionStore: MovieOrbitSessionStore,
  private val cryptoVault: DeviceCryptoVault,
) {
  private val httpClient = OkHttpClient.Builder()
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(6, TimeUnit.SECONDS)
    .build()

  private val _movies = MutableStateFlow<List<Movie>>(emptyList())
  val movies: StateFlow<List<Movie>> = _movies.asStateFlow()

  private val _watchHistory = MutableStateFlow<List<WatchHistoryEntry>>(emptyList())
  val watchHistory: StateFlow<List<WatchHistoryEntry>> = _watchHistory.asStateFlow()

  private val _notifications = MutableStateFlow<List<NotificationItem>>(emptyList())
  val notifications: StateFlow<List<NotificationItem>> = _notifications.asStateFlow()

  private val _downloads = MutableStateFlow<List<DownloadRecord>>(emptyList())
  val downloads: StateFlow<List<DownloadRecord>> = _downloads.asStateFlow()

  private val _userProfile = MutableStateFlow(
    UserProfile(displayName = "Guest Viewer", username = "Not connected", isSignedIn = false)
  )
  val userProfile: StateFlow<UserProfile> = _userProfile.asStateFlow()

  private val _personalChannel = MutableStateFlow(
    PersonalChannelInfo(state = PersonalChannelState.NOT_CREATED)
  )
  val personalChannel: StateFlow<PersonalChannelInfo> = _personalChannel.asStateFlow()

  private val _backendStatus = MutableStateFlow(
    BackendConnectionConfig(apiBaseUrl = BuildConfig.API_BASE_URL)
  )
  val backendStatus: StateFlow<BackendConnectionConfig> = _backendStatus.asStateFlow()

  suspend fun checkBackendCapabilities(baseUrl: String): BackendConnectionConfig {
    val cleanBase = baseUrl.trimEnd('/')
    val rootBase = cleanBase.removeSuffix("/api/v1")
    return withContext(Dispatchers.IO) {
      try {
        val request = Request.Builder()
          .url("$rootBase/api/v1/system/capabilities")
          .get()
          .build()
        httpClient.newCall(request).execute().use { response ->
          if (!response.isSuccessful) {
            val failed = BackendConnectionConfig(apiBaseUrl = cleanBase, isBackendReachable = false)
            _backendStatus.value = failed
            return@withContext failed
          }
          val body = response.body?.string().orEmpty()
          val json = JSONObject(body)
          val integrations = json.optJSONObject("integrations")
          val updated = BackendConnectionConfig(
            apiBaseUrl = cleanBase,
            isBackendReachable = true,
            isMongoConfigured = integrations?.optBoolean("mongoConfigured", false) ?: false,
            isTelegramConfigured =
              (integrations?.optBoolean("telegramMtprotoBackendOnly", false) ?: false) &&
                (integrations?.optBoolean("telegramBotWebhook", false) ?: false),
          )
          _backendStatus.value = updated
          updated
        }
      } catch (_: Exception) {
        val offline = BackendConnectionConfig(apiBaseUrl = cleanBase, isBackendReachable = false)
        _backendStatus.value = offline
        offline
      }
    }
  }

  fun toggleFavorite(movieId: String) {
    _movies.value = _movies.value.map { movie ->
      if (movie.id == movieId) movie.copy(isFavorite = !movie.isFavorite) else movie
    }
  }

  fun markAllNotificationsRead() {
    _notifications.value = _notifications.value.map { it.copy(isUnread = false) }
  }

  fun markNotificationRead(id: String) {
    _notifications.value = _notifications.value.map {
      if (it.id == id) it.copy(isUnread = false) else it
    }
  }

  fun clearWatchHistory() {
    _watchHistory.value = emptyList()
  }

  fun filterMovies(filter: SearchFilterState): List<Movie> {
    return MovieFilterEngine.filterMovies(_movies.value, filter)
  }

  fun findMovieById(movieId: String): Movie? = _movies.value.firstOrNull { it.id == movieId }

  fun disconnectPersonalChannel() {
    _personalChannel.value = PersonalChannelInfo(state = PersonalChannelState.NOT_CREATED)
  }

  suspend fun signOut() {
    cryptoVault.clearAllSessionSecrets()
    sessionStore.markSetupCompleted(false)
    _userProfile.value = UserProfile(
      displayName = "Guest Viewer",
      username = "Not connected",
      isSignedIn = false,
    )
    _personalChannel.value = PersonalChannelInfo(state = PersonalChannelState.NOT_CREATED)
  }
}
