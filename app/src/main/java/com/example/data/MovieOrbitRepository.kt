package com.example.data

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import com.example.ads.AdPlaybackScheduler
import com.example.ads.AdSessionState
import com.example.data.local.AdSessionStateEntity
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.EntityMappers.toDomain
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.FavoriteEntity
import com.example.data.local.MovieOrbitDatabase
import com.example.data.local.SyncOutboxEntity
import com.example.data.local.WatchProgressEntity
import com.example.downloads.MovieDownloadWorker
import com.example.notifications.FcmTopicManager
import java.io.File
import com.example.model.BackendConnectionConfig
import com.example.model.DownloadRecord
import com.example.model.Movie
import com.example.model.NotificationItem
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.SearchFilterState
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.VideoQualityOption
import com.example.model.WatchHistoryEntry
import com.example.network.VideoQualityVariantDto
import com.example.network.AdCampaignDto
import com.example.network.AuthCallbackRequestDto
import com.example.network.AuthExchangeRequestDto
import com.example.network.AuthStartRequestDto
import com.example.network.AuthStartResponseDto
import com.example.network.ChannelChallengeRequestDto
import com.example.network.ChannelChallengeResponseDto
import com.example.network.ChannelSummaryDto
import com.example.network.DeviceRegisterRequestDto
import com.example.network.MovieOrbitNetworkClient
import com.example.network.PhoneAuthStartResponseDto
import com.example.network.UserSummaryDto
import com.example.network.VerifyPairingRequestDto
import com.example.player.TdlibStreamingDataSource
import com.example.security.DeviceCryptoVault
import com.example.sync.SyncOutboxWorker
import com.example.telegram.TdlibAuthStage
import com.example.telegram.TdlibClientHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Local-first MovieOrbit repository backed by Room, DataStore, Android Keystore, and Retrofit.
 * Starts strictly empty (0 fake movies, 0 fake history, 0 fake notifications) until the
 * MovieOrbit backend and user's personal Telegram channel are configured and synced.
 */
class MovieOrbitRepository(
  private val appContext: Context,
  private val sessionStore: MovieOrbitSessionStore,
  private val cryptoVault: DeviceCryptoVault,
) {
  private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val db = MovieOrbitDatabase.getInstance(appContext)
  val networkClient = MovieOrbitNetworkClient(cryptoVault)

  private val healthClient = OkHttpClient.Builder()
    .connectTimeout(12, TimeUnit.SECONDS)
    .readTimeout(16, TimeUnit.SECONDS)
    .build()

  private val _qualitiesByMovieId = MutableStateFlow<Map<String, List<VideoQualityOption>>>(emptyMap())

  val movies: StateFlow<List<Movie>> = combine(
    db.movieDao().observeMovies(),
    db.favoriteDao().observeFavorites(),
    _qualitiesByMovieId,
  ) { movieEntities, favEntities, qualitiesMap ->
    val favSet = favEntities.map { it.movieId }.toSet()
    movieEntities.map { entity ->
      entity.toDomain(isFavorite = favSet.contains(entity.id))
        .copy(videoQualities = qualitiesMap[entity.id].orEmpty())
    }
  }.stateIn(repoScope, SharingStarted.Eagerly, emptyList())

  val watchHistory: StateFlow<List<WatchHistoryEntry>> = combine(
    db.watchProgressDao().observeAll(),
    movies,
  ) { progressList, currentMovies ->
    val movieMap = currentMovies.associateBy { it.id }
    progressList.mapNotNull { entry ->
      val m = movieMap[entry.movieId] ?: return@mapNotNull null
      entry.toDomain(m)
    }
  }.stateIn(repoScope, SharingStarted.Eagerly, emptyList())

  val notifications: StateFlow<List<NotificationItem>> = db.notificationDao()
    .observeAll()
    .map { list -> list.map { it.toDomain() } }
    .stateIn(repoScope, SharingStarted.Eagerly, emptyList())

  val downloads: StateFlow<List<DownloadRecord>> = db.downloadRecordDao()
    .observeAll()
    .map { list -> list.map { it.toDomain() } }
    .stateIn(repoScope, SharingStarted.Eagerly, emptyList())

  val pendingSyncCount: Flow<Int> = db.syncOutboxDao().observePendingCount()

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

  private val _activeAds = MutableStateFlow<List<AdCampaignDto>>(emptyList())
  val activeAds: StateFlow<List<AdCampaignDto>> = _activeAds.asStateFlow()

  private val _recommendedMovies = MutableStateFlow<List<Movie>>(emptyList())
  val recommendedMovies: StateFlow<List<Movie>> = _recommendedMovies.asStateFlow()

  val tdlibHost: TdlibClientHost = TdlibClientHost.getInstance(appContext)
  val tdlibAuthStage: StateFlow<TdlibAuthStage> = tdlibHost.authStage

  enum class PlaybackBlockReason {
    NONE,
    DIRECT_TELEGRAM_AUTH_REQUIRED,
    CHANNEL_SETUP_REQUIRED,
    STREAM_UNAVAILABLE,
  }

  data class PlaybackSourceInfo(
    val uri: Uri?,
    val isOfflineFile: Boolean,
    val authHeaderValue: String? = null,
    val isTdlibDirect: Boolean = false,
    val fileSizeBytes: Long = 0L,
    val requiresTdlibAuth: Boolean = false,
    val blockReason: PlaybackBlockReason = PlaybackBlockReason.NONE,
    val errorMessage: String? = null,
    val selectedQualityLabel: String = "",
    val selectedAssetId: String = "",
    val availableQualities: List<VideoQualityOption> = emptyList(),
  )

  sealed interface AuthStatusPollResult {
    data object Pending : AuthStatusPollResult
    data object Connected : AuthStatusPollResult
    data object Expired : AuthStatusPollResult
    data object Consumed : AuthStatusPollResult
    data object Error : AuthStatusPollResult
  }

  private val sessionRestoreMutex = kotlinx.coroutines.sync.Mutex()

  @Volatile
  private var sessionRestoredFromDisk = false

  init {
    repoScope.launch {
      restoreProfileFromVault()
      cryptoVault.getTdlibParams()?.let { (id, hash) ->
        tdlibHost.initialize(id, hash)
      }
    }
  }

  suspend fun restoreProfileFromVault() {
    sessionRestoreMutex.lock()
    try {
      val token = cryptoVault.getAccessToken()
      val profileJson = cryptoVault.getUserProfileJson()
      if (!token.isNullOrBlank() && !profileJson.isNullOrBlank()) {
        try {
          val obj = JSONObject(profileJson)
          _userProfile.value = UserProfile(
            displayName = obj.optString("displayName", "MovieOrbit Viewer"),
            username = obj.optString("username", ""),
            avatarUrl = obj.optString("avatarUrl").ifBlank { null },
            isSignedIn = true,
          )
        } catch (_: Exception) {
        }
        val cachedChannel = sessionStore.cachedPersonalChannel.first()
        if (cachedChannel != null) {
          _personalChannel.value = cachedChannel
        } else if (sessionStore.setupCompleted.first()) {
          val migrated = PersonalChannelInfo(
            channelTitle = "MovieOrbit — My Movies",
            state = PersonalChannelState.CONNECTED,
          )
          _personalChannel.value = migrated
          sessionStore.savePersonalChannel(migrated)
        }
      }
      sessionRestoredFromDisk = true
    } finally {
      sessionRestoreMutex.unlock()
    }
  }

  suspend fun checkBackendCapabilities(baseUrl: String): BackendConnectionConfig {
    val cleanBase = baseUrl.trim().trimEnd('/')
    val rootBase = cleanBase.removeSuffix("/api/v1")
    return withContext(Dispatchers.IO) {
      repeat(2) { attempt ->
        try {
          val request = Request.Builder()
            .url("$rootBase/api/v1/system/capabilities")
            .get()
            .build()
          healthClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) {
              val body = response.body?.string().orEmpty()
              val json = JSONObject(body)
              val integrations = json.optJSONObject("integrations")
              val mtprotoOk = integrations?.optBoolean("telegramMtprotoConfigured", false) ?: false
              val botOk = integrations?.optBoolean("telegramBotConfigured", false) ?: false
              val updated = BackendConnectionConfig(
                apiBaseUrl = cleanBase,
                isBackendReachable = true,
                isMongoConfigured = integrations?.optBoolean("mongoConfigured", false) ?: false,
                isTelegramConfigured = mtprotoOk || botOk,
              )
              _backendStatus.value = updated
              return@withContext updated
            }
            if (response.code != 503 || attempt == 1) {
              val failed = BackendConnectionConfig(apiBaseUrl = cleanBase, isBackendReachable = false)
              _backendStatus.value = failed
              return@withContext failed
            }
          }
        } catch (_: Exception) {
          if (attempt == 1) {
            val offline = BackendConnectionConfig(apiBaseUrl = cleanBase, isBackendReachable = false)
            _backendStatus.value = offline
            return@withContext offline
          }
        }
        delay(500L)
      }
      val offline = BackendConnectionConfig(apiBaseUrl = cleanBase, isBackendReachable = false)
      _backendStatus.value = offline
      offline
    }
  }

  suspend fun searchCatalogueRemote(query: String): Boolean = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (clean.isBlank()) return@withContext false
    val baseUrl = sessionStore.apiBaseUrl.first()
    val api = networkClient.serviceFor(baseUrl)
    val res = runCatching { api.listMovies(query = clean) }.getOrNull() ?: return@withContext false
    if (!res.isSuccessful) return@withContext false
    val dtos = res.body()?.movies.orEmpty()
    if (dtos.isNotEmpty()) {
      db.movieDao().upsertAll(dtos.map { it.toEntity() })
    }
    true
  }

  suspend fun refreshMovieDetails(movieId: String): Boolean = withContext(Dispatchers.IO) {
    if (movieId.isBlank()) return@withContext false
    val baseUrl = sessionStore.apiBaseUrl.first()
    val api = networkClient.serviceFor(baseUrl)
    val res = runCatching { api.getMovieDetails(movieId) }.getOrNull() ?: return@withContext false
    if (!res.isSuccessful) return@withContext false
    val body = res.body() ?: return@withContext false
    val entities = buildList {
      add(body.movie.toEntity())
      body.related.forEach { add(it.toEntity()) }
    }
    db.movieDao().upsertAll(entities)
    val nextQualities = LinkedHashMap<String, List<VideoQualityOption>>(_qualitiesByMovieId.value)
    if (body.movie.videoQualities.isNotEmpty()) {
      nextQualities[body.movie.id] = body.movie.videoQualities.map { it.toDomainQuality() }
    }
    body.related.forEach { rel ->
      if (rel.videoQualities.isNotEmpty()) {
        nextQualities[rel.id] = rel.videoQualities.map { it.toDomainQuality() }
      }
    }
    _qualitiesByMovieId.value = nextQualities

    if (!cryptoVault.getAccessToken().isNullOrBlank()) {
      val pendingFav = db.syncOutboxDao().listPending().any {
        it.targetId == movieId &&
          (it.operationType == SyncOutboxWorker.OP_FAVORITE_ADD || it.operationType == SyncOutboxWorker.OP_FAVORITE_REMOVE)
      }
      if (!pendingFav) {
        val currentlyFav = db.favoriteDao().isFavorite(movieId)
        if (body.movie.isFavorite && !currentlyFav) {
          db.favoriteDao().insert(FavoriteEntity(movieId = movieId))
        } else if (!body.movie.isFavorite && currentlyFav) {
          db.favoriteDao().deleteByMovieId(movieId)
        }
      }
    }
    true
  }

  suspend fun syncCatalogueAndAccount(): Boolean = withContext(Dispatchers.IO) {
    val baseUrl = sessionStore.apiBaseUrl.first()
    val api = networkClient.serviceFor(baseUrl)
    try {
      val pendingOutbox = db.syncOutboxDao().listPending()
      val pendingFavTargets = pendingOutbox
        .filter { it.operationType == SyncOutboxWorker.OP_FAVORITE_ADD || it.operationType == SyncOutboxWorker.OP_FAVORITE_REMOVE }
        .map { it.targetId }
        .toSet()
      val hasPendingHistoryClear = pendingOutbox.any { it.operationType == SyncOutboxWorker.OP_HISTORY_CLEAR }
      val pendingProgressTargets = pendingOutbox
        .filter { it.operationType == SyncOutboxWorker.OP_PROGRESS_UPDATE }
        .map { it.targetId }
        .toSet()
      val hasPendingPrefsUpdate = pendingOutbox.any { it.operationType == SyncOutboxWorker.OP_PREFS_UPDATE }

      val moviesRes = api.listMovies()
      if (moviesRes.isSuccessful) {
        val dtos = moviesRes.body()?.movies.orEmpty()
        if (dtos.isEmpty()) {
          db.movieDao().clearAll()
          _qualitiesByMovieId.value = emptyMap()
        } else {
          db.movieDao().upsertAll(dtos.map { it.toEntity() })
          db.movieDao().deleteNotIn(dtos.map { it.id })
          val nextQualities = LinkedHashMap<String, List<VideoQualityOption>>(_qualitiesByMovieId.value)
          dtos.forEach { dto ->
            if (dto.videoQualities.isNotEmpty()) {
              nextQualities[dto.id] = dto.videoQualities.map { it.toDomainQuality() }
            }
          }
          _qualitiesByMovieId.value = nextQualities
        }

        if (!cryptoVault.getAccessToken().isNullOrBlank()) {
          val remoteFavIds = dtos.filter { it.isFavorite }.map { it.id }.toSet()
          val localFavIds = db.favoriteDao().listAllOnce().map { it.movieId }.toSet()
          remoteFavIds.filterNot { pendingFavTargets.contains(it) }.forEach { movieId ->
            if (!localFavIds.contains(movieId)) {
              db.favoriteDao().insert(FavoriteEntity(movieId = movieId))
            }
          }
          localFavIds
            .filterNot { pendingFavTargets.contains(it) || remoteFavIds.contains(it) }
            .forEach { staleId ->
              db.favoriteDao().deleteByMovieId(staleId)
            }
        }
      }
      val adsRes = api.getEligibleAds()
      if (adsRes.isSuccessful) {
        _activeAds.value = adsRes.body()?.ads.orEmpty()
      }
      val recRes = api.getRecommendations()
      if (recRes.isSuccessful) {
        val favIds = db.favoriteDao().observeFavorites().first().map { it.movieId }.toSet()
        _recommendedMovies.value = recRes.body()?.movies.orEmpty().map { dto ->
          dto.toEntity().toDomain(isFavorite = favIds.contains(dto.id))
        }
      }
      if (!cryptoVault.getAccessToken().isNullOrBlank()) {
        val meRes = api.getMe()
        if (meRes.isSuccessful) {
          val me = meRes.body()
          if (me != null) {
            saveSignedInProfile(me.user.displayName, me.user.username, me.user.avatarUrl)
            val chStatus = runCatching { PersonalChannelState.valueOf(me.personalChannel?.status ?: "NOT_CREATED") }
              .getOrDefault(PersonalChannelState.NOT_CREATED)
            val updatedChannel = PersonalChannelInfo(
              channelTitle = me.personalChannel?.channelTitle ?: "MovieOrbit — My Movies",
              state = chStatus,
              botUsername = me.personalChannel?.botUsername ?: "",
            )
            _personalChannel.value = updatedChannel
            sessionStore.savePersonalChannel(updatedChannel)
            sessionStore.markSetupCompleted(chStatus == PersonalChannelState.CONNECTED)
          }
        }
        if (tdlibHost.authStage.value is TdlibAuthStage.Uninitialized) {
          repoScope.launch { ensureTdlibInitialized() }
        }
        if (!hasPendingHistoryClear) {
          val historyRes = api.listHistory()
          if (historyRes.isSuccessful) {
            val remoteHistory = historyRes.body()?.history.orEmpty()
            for (item in remoteHistory) {
              if (pendingProgressTargets.contains(item.movieId)) continue
              val remoteUpdatedMs = item.clientUpdatedAt?.let { iso ->
                runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
              } ?: 0L
              val localEntry = db.watchProgressDao().findByMovieId(item.movieId)
              if (localEntry == null || (remoteUpdatedMs > localEntry.updatedAtMs)) {
                val minutes = (item.positionMs / 60_000L).toInt()
                db.watchProgressDao().upsert(
                  WatchProgressEntity(
                    movieId = item.movieId,
                    watchedPositionMs = item.positionMs,
                    totalDurationMs = item.durationMs,
                    completed = item.completed,
                    lastWatchedLabel = if (item.completed) "Finished" else "${minutes}m watched",
                    updatedAtMs = if (remoteUpdatedMs > 0L) remoteUpdatedMs else System.currentTimeMillis(),
                  )
                )
              }
            }
          }
        }
        if (!hasPendingPrefsUpdate) {
          val prefsRes = api.getPreferences()
          val remotePrefs = prefsRes.body()?.preferences
          if (prefsRes.isSuccessful && remotePrefs != null) {
            val currentPrefs = sessionStore.userPreferences.first()
            val hasExplicitRemotePrefs = !remotePrefs.clientUpdatedAt.isNullOrBlank()
            sessionStore.savePreferences(
              currentPrefs.copy(
                favoriteGenres = remotePrefs.favoriteGenres.toSet(),
                preferredLanguages = remotePrefs.preferredLanguages.toSet(),
                playbackQuality = remotePrefs.playbackQuality,
                wifiOnlyDownloads = if (hasExplicitRemotePrefs) remotePrefs.wifiOnlyDownloads else currentPrefs.wifiOnlyDownloads,
                notificationsEnabled = remotePrefs.notificationsEnabled,
                recommendationsConsent = remotePrefs.recommendationsConsent,
                analyticsConsent = remotePrefs.analyticsConsent,
                appLanguage = remotePrefs.appLanguage,
              )
            )
          }
        }
        val notifRes = api.listNotifications()
        if (notifRes.isSuccessful) {
          val items = notifRes.body()?.notifications.orEmpty().map { it.toEntity() }
          db.notificationDao().upsertAll(items)
        }
        syncFcmRegistrationAndTopics()
      }
      SyncOutboxWorker.enqueue(appContext)
      true
    } catch (_: Exception) {
      false
    }
  }

  suspend fun startTelegramAuthChallenge(): AuthStartResponseDto? = withContext(Dispatchers.IO) {
    val baseUrl = sessionStore.apiBaseUrl.first()
    val deviceId = cryptoVault.getOrCreateDeviceId()
    val res = networkClient.serviceFor(baseUrl).startTelegramAuth(AuthStartRequestDto(deviceId = deviceId))
    if (res.isSuccessful) res.body() else null
  }

  suspend fun startTelegramAuthDeepLink(): String? = startTelegramAuthChallenge()?.telegramDeepLink

  suspend fun pollTelegramAuthStatus(nonce: String): AuthStatusPollResult = withContext(Dispatchers.IO) {
    val cleanNonce = nonce.trim()
    if (cleanNonce.isBlank()) return@withContext AuthStatusPollResult.Expired
    val baseUrl = sessionStore.apiBaseUrl.first()
    val deviceId = cryptoVault.getOrCreateDeviceId()
    val res = runCatching {
      networkClient.serviceFor(baseUrl).getTelegramAuthStatus(nonce = cleanNonce, deviceId = deviceId)
    }.getOrNull() ?: return@withContext AuthStatusPollResult.Error

    if (res.code() == 404 || res.code() == 410) {
      return@withContext AuthStatusPollResult.Expired
    }
    if (!res.isSuccessful) {
      return@withContext AuthStatusPollResult.Error
    }
    val body = res.body() ?: return@withContext AuthStatusPollResult.Pending
    when (body.status.uppercase()) {
      "CONNECTED" -> {
        val access = body.accessToken
        val refresh = body.refreshToken
        val user = body.user
        if (!access.isNullOrBlank() && !refresh.isNullOrBlank() && user != null) {
          persistAuthSession(access, refresh, user, body.personalChannel)
          AuthStatusPollResult.Connected
        } else {
          AuthStatusPollResult.Pending
        }
      }
      "EXPIRED" -> AuthStatusPollResult.Expired
      "CONSUMED" -> AuthStatusPollResult.Consumed
      else -> AuthStatusPollResult.Pending
    }
  }

  suspend fun exchangeTelegramAuthClaim(nonce: String, claimCode: String): Boolean = withContext(Dispatchers.IO) {
    val cleanNonce = nonce.trim()
    val cleanClaim = claimCode.trim()
    if (cleanNonce.isBlank() || cleanClaim.isBlank()) return@withContext false
    val baseUrl = sessionStore.apiBaseUrl.first()
    val deviceId = cryptoVault.getOrCreateDeviceId()
    val res = runCatching {
      networkClient.serviceFor(baseUrl).exchangeTelegramAuthClaim(
        AuthExchangeRequestDto(
          nonce = cleanNonce,
          claimCode = cleanClaim,
          deviceId = deviceId,
        )
      )
    }.getOrNull() ?: return@withContext false
    if (!res.isSuccessful) return@withContext false
    val body = res.body() ?: return@withContext false
    persistAuthSession(body.accessToken, body.refreshToken, body.user, body.personalChannel)
    true
  }

  suspend fun startPhoneTelegramAuthChallenge(): PhoneAuthStartResponseDto? = withContext(Dispatchers.IO) {
    val baseUrl = sessionStore.apiBaseUrl.first()
    val deviceId = cryptoVault.getOrCreateDeviceId()
    val res = runCatching {
      networkClient.serviceFor(baseUrl).startPhoneTelegramAuth(AuthStartRequestDto(deviceId = deviceId))
    }.getOrNull() ?: return@withContext null
    val body = res.body() ?: return@withContext null
    if (!res.isSuccessful || !body.configured || body.apiId <= 0 || body.apiHash.isBlank() || body.stateNonce.isBlank()) {
      return@withContext null
    }
    cryptoVault.saveTdlibParams(body.apiId, body.apiHash)
    val initialized = tdlibHost.initialize(body.apiId, body.apiHash)
    if (!initialized) return@withContext null
    body
  }

  suspend fun completePhoneTdlibChallenge(nonce: String, botUsername: String): Boolean = withContext(Dispatchers.IO) {
    val sendRes = tdlibHost.sendBotStartMessage(botUsername = botUsername, startArgument = "login_${nonce.trim()}")
    if (sendRes.isFailure) return@withContext false

    repeat(8) { attempt ->
      when (pollTelegramAuthStatus(nonce)) {
        AuthStatusPollResult.Connected -> return@withContext true
        AuthStatusPollResult.Expired -> return@withContext false
        else -> {
          if (attempt < 7) delay(1_000L)
        }
      }
    }
    false
  }

  suspend fun completeTelegramAuthFromCallback(params: Map<String, String>): Boolean = withContext(Dispatchers.IO) {
    val baseUrl = sessionStore.apiBaseUrl.first()
    val deviceId = cryptoVault.getOrCreateDeviceId()
    val dto = AuthCallbackRequestDto(
      id = params["id"] ?: return@withContext false,
      first_name = params["first_name"] ?: return@withContext false,
      last_name = params["last_name"],
      username = params["username"],
      photo_url = params["photo_url"],
      auth_date = params["auth_date"] ?: return@withContext false,
      hash = params["hash"] ?: return@withContext false,
      deviceId = deviceId,
    )
    val res = networkClient.serviceFor(baseUrl).completeTelegramAuth(dto)
    if (!res.isSuccessful) return@withContext false
    val body = res.body() ?: return@withContext false
    persistAuthSession(body.accessToken, body.refreshToken, body.user, body.personalChannel)
    true
  }

  private suspend fun persistAuthSession(
    accessToken: String,
    refreshToken: String,
    user: UserSummaryDto,
    channel: ChannelSummaryDto?,
  ) {
    cryptoVault.saveAuthTokens(accessToken, refreshToken)
    saveSignedInProfile(user.displayName, user.username, user.avatarUrl)
    val chStatus = runCatching { PersonalChannelState.valueOf(channel?.status ?: "NOT_CREATED") }
      .getOrDefault(PersonalChannelState.NOT_CREATED)
    val channelInfo = PersonalChannelInfo(
      channelTitle = channel?.channelTitle ?: "MovieOrbit — My Movies",
      state = chStatus,
      botUsername = channel?.botUsername ?: "",
    )
    _personalChannel.value = channelInfo
    sessionStore.savePersonalChannel(channelInfo)
    sessionStore.markSetupCompleted(chStatus == PersonalChannelState.CONNECTED)
    if (chStatus == PersonalChannelState.CONNECTED) {
      sessionStore.markOnboardingCompleted(true)
    }
    repoScope.launch {
      syncFcmRegistrationAndTopics()
      if (tdlibHost.authStage.value is TdlibAuthStage.Uninitialized) {
        ensureTdlibInitialized()
      }
    }
  }

  suspend fun requestPersonalChannelChallenge(): ChannelChallengeResponseDto? = withContext(Dispatchers.IO) {
    val baseUrl = sessionStore.apiBaseUrl.first()
    val res = networkClient.serviceFor(baseUrl).createChannelChallenge(ChannelChallengeRequestDto(true))
    if (!res.isSuccessful) {
      _personalChannel.value = _personalChannel.value.copy(
        state = PersonalChannelState.FAILED,
        errorMessage = "Could not start channel setup right now. Please try again.",
      )
      return@withContext null
    }
    val body = res.body() ?: return@withContext null
    _personalChannel.value = PersonalChannelInfo(
      channelTitle = body.channelTitle,
      state = PersonalChannelState.AWAITING_QR_APPROVAL,
      botUsername = body.botUsername,
      qrDeepLinkUrl = body.qrDeepLinkUrl,
    )
    body
  }

  suspend fun pollPersonalChannelStatus(): PersonalChannelState? = withContext(Dispatchers.IO) {
    val baseUrl = sessionStore.apiBaseUrl.first()
    val res = runCatching { networkClient.serviceFor(baseUrl).getChannelStatus() }.getOrNull() ?: return@withContext null
    if (!res.isSuccessful) return@withContext null
    val body = res.body() ?: return@withContext null
    val chStatus = runCatching { PersonalChannelState.valueOf(body.personalChannel.status) }
      .getOrDefault(PersonalChannelState.NOT_CREATED)
    val updatedChannel = _personalChannel.value.copy(
      channelTitle = body.personalChannel.channelTitle,
      state = chStatus,
      botUsername = body.personalChannel.botUsername.ifBlank { _personalChannel.value.botUsername },
      errorMessage = null,
    )
    _personalChannel.value = updatedChannel
    sessionStore.savePersonalChannel(updatedChannel)
    if (chStatus == PersonalChannelState.CONNECTED) {
      sessionStore.markOnboardingCompleted(true)
      sessionStore.markSetupCompleted(true)
      syncCatalogueAndAccount()
    }
    chStatus
  }

  suspend fun verifyChannelPairing(nonce: String, channelId: String): Boolean = withContext(Dispatchers.IO) {
    val baseUrl = sessionStore.apiBaseUrl.first()
    val res = networkClient.serviceFor(baseUrl)
      .verifyChannelPairing(VerifyPairingRequestDto(nonce = nonce, telegramChannelId = channelId))
    if (res.isSuccessful) {
      val connectedChannel = _personalChannel.value.copy(
        state = PersonalChannelState.CONNECTED,
        errorMessage = null,
      )
      _personalChannel.value = connectedChannel
      sessionStore.savePersonalChannel(connectedChannel)
      sessionStore.markOnboardingCompleted(true)
      sessionStore.markSetupCompleted(true)
      syncCatalogueAndAccount()
      true
    } else false
  }

  suspend fun ensureTdlibInitialized(
    customApiId: Int? = null,
    customApiHash: String? = null,
  ): Boolean = withContext(Dispatchers.IO) {
    if (customApiId != null && customApiId > 0 && !customApiHash.isNullOrBlank()) {
      cryptoVault.saveTdlibParams(customApiId, customApiHash)
      return@withContext tdlibHost.initialize(customApiId, customApiHash)
    }

    val stored = cryptoVault.getTdlibParams()
    if (stored != null) {
      return@withContext tdlibHost.initialize(stored.first, stored.second)
    }

    val baseUrl = sessionStore.apiBaseUrl.first()
    val res = runCatching { networkClient.serviceFor(baseUrl).getTdlibParams() }.getOrNull()
    val body = res?.body()
    if (res != null && res.isSuccessful && body != null && body.apiId > 0 && body.apiHash.isNotBlank()) {
      cryptoVault.saveTdlibParams(body.apiId, body.apiHash)
      return@withContext tdlibHost.initialize(body.apiId, body.apiHash)
    }
    false
  }

  /**
   * Creates the user's private MovieOrbit Telegram channel natively via TDLib, grants post-only
   * rights to the MovieOrbit bot, and completes single-use cryptographic pairing with backend.
   */
  suspend fun autoCreateAndPairPersonalChannelViaTdlib(): Result<Long> = withContext(Dispatchers.IO) {
    val challenge = requestPersonalChannelChallenge()
      ?: return@withContext Result.failure(IllegalStateException("Unable to start channel pairing right now. Please try again."))
    val created = tdlibHost.createPersonalMovieChannel(
      channelTitle = challenge.channelTitle,
      botUsername = challenge.botUsername,
    )
    val channelId = created.getOrElse { return@withContext Result.failure(it) }
    val paired = verifyChannelPairing(challenge.pairingNonce, channelId.toString())
    if (paired) {
      Result.success(channelId)
    } else {
      Result.failure(IllegalStateException("Your channel was created, but pairing could not be confirmed yet. Please retry."))
    }
  }

  private suspend fun saveSignedInProfile(displayName: String, username: String, avatarUrl: String?) {
    val json = JSONObject().apply {
      put("displayName", displayName)
      put("username", username)
      put("avatarUrl", avatarUrl ?: "")
    }.toString()
    cryptoVault.saveUserProfileJson(json)
    _userProfile.value = UserProfile(displayName, username, avatarUrl, isSignedIn = true)
  }

  suspend fun toggleFavorite(movieId: String): Boolean = withContext(Dispatchers.IO) {
    val currentlyFav = db.favoriteDao().isFavorite(movieId)
    val nextFav = !currentlyFav
    if (nextFav) {
      db.favoriteDao().insert(FavoriteEntity(movieId = movieId))
    } else {
      db.favoriteDao().deleteByMovieId(movieId)
    }

    var syncedDirectly = false
    if (!cryptoVault.getAccessToken().isNullOrBlank()) {
      val baseUrl = sessionStore.apiBaseUrl.first()
      val api = networkClient.serviceFor(baseUrl)
      val res = runCatching {
        if (nextFav) api.addFavorite(movieId) else api.removeFavorite(movieId)
      }.getOrNull()
      syncedDirectly = res?.isSuccessful == true
    }

    if (!syncedDirectly) {
      enqueueOutbox(
        operationType = if (nextFav) SyncOutboxWorker.OP_FAVORITE_ADD else SyncOutboxWorker.OP_FAVORITE_REMOVE,
        targetId = movieId,
      )
    }
    nextFav
  }

  fun saveWatchProgress(movieId: String, positionMs: Long, durationMs: Long, completed: Boolean) {
    repoScope.launch {
      val minutes = (positionMs / 60_000L).toInt()
      db.watchProgressDao().upsert(
        WatchProgressEntity(
          movieId = movieId,
          watchedPositionMs = positionMs,
          totalDurationMs = durationMs,
          completed = completed,
          lastWatchedLabel = if (completed) "Finished" else "${minutes}m watched",
        )
      )
      val payload = JSONObject().apply {
        put("positionMs", positionMs)
        put("durationMs", durationMs)
        put("completed", completed)
      }.toString()
      enqueueOutbox(SyncOutboxWorker.OP_PROGRESS_UPDATE, movieId, payload)
    }
  }

  fun enqueuePreferencesSync(prefs: UserPreferences) {
    repoScope.launch {
      val previous = sessionStore.userPreferences.first()
      sessionStore.savePreferences(prefs)
      enqueueOutbox(SyncOutboxWorker.OP_PREFS_UPDATE, "prefs")
      syncFcmRegistrationAndTopics()
      if (previous.wifiOnlyDownloads != prefs.wifiOnlyDownloads) {
        reapplyDownloadNetworkConstraint(wifiOnly = prefs.wifiOnlyDownloads)
      }
    }
  }

  private suspend fun reapplyDownloadNetworkConstraint(wifiOnly: Boolean) {
    val records = db.downloadRecordDao().observeAll().first()
    records.forEach { rec ->
      val shouldResumeForMobileData = !wifiOnly &&
        rec.status == "PAUSED" &&
        rec.errorMessage.contains("Wi-Fi", ignoreCase = true)
      val isQueuedOrActive = rec.status == "QUEUED" || rec.status == "DOWNLOADING"
      if (shouldResumeForMobileData || isQueuedOrActive) {
        if (shouldResumeForMobileData) {
          db.downloadRecordDao().upsert(
            rec.copy(
              status = "QUEUED",
              errorMessage = "",
              updatedAtMs = System.currentTimeMillis(),
            )
          )
        }
        MovieDownloadWorker.enqueue(
          context = appContext,
          movieId = rec.movieId,
          title = rec.title,
          wifiOnly = wifiOnly,
          posterUrl = rec.posterUrl,
        )
      }
    }
  }

  fun enqueueAnalyticsEvent(eventType: String, movieId: String = "", sessionId: String = "", watchedMs: Long = 0, completionPercent: Int = 0) {
    repoScope.launch {
      val payload = JSONObject().apply {
        put("eventType", eventType)
        put("sessionId", sessionId)
        put("watchedMs", watchedMs)
        put("completionPercent", completionPercent)
      }.toString()
      enqueueOutbox(SyncOutboxWorker.OP_ANALYTICS_EVENT, movieId, payload)
    }
  }

  fun enqueueAdEvent(campaignId: String, eventType: String, movieId: String = "", sessionId: String = "", slotIndex: Int = 0) {
    repoScope.launch {
      val payload = JSONObject().apply {
        put("campaignId", campaignId)
        put("eventType", eventType)
        put("sessionId", sessionId)
        put("slotIndex", slotIndex)
      }.toString()
      enqueueOutbox(SyncOutboxWorker.OP_AD_EVENT, movieId, payload)
    }
  }

  suspend fun syncFcmRegistrationAndTopics() = withContext(Dispatchers.IO) {
    val notifEnabled = sessionStore.userPreferences.first().notificationsEnabled
    val fcmToken = FcmTopicManager.syncTopicsAndFetchToken(appContext, notifEnabled)
    if (!fcmToken.isNullOrBlank()) {
      registerFcmToken(fcmToken)
    }
  }

  suspend fun registerFcmToken(fcmToken: String) = withContext(Dispatchers.IO) {
    if (cryptoVault.getAccessToken().isNullOrBlank()) return@withContext
    val baseUrl = sessionStore.apiBaseUrl.first()
    val deviceId = cryptoVault.getOrCreateDeviceId()
    runCatching {
      networkClient.serviceFor(baseUrl).registerDevice(
        DeviceRegisterRequestDto(deviceId = deviceId, fcmToken = fcmToken)
      )
    }
  }

  fun markAllNotificationsRead() {
    repoScope.launch {
      db.notificationDao().markAllRead()
      enqueueOutbox(SyncOutboxWorker.OP_NOTIF_READ_ALL, "all")
    }
  }

  fun markNotificationRead(id: String) {
    repoScope.launch {
      db.notificationDao().markRead(id)
      enqueueOutbox(SyncOutboxWorker.OP_NOTIF_READ, id)
    }
  }

  fun clearWatchHistory() {
    repoScope.launch {
      db.watchProgressDao().clearAll()
      enqueueOutbox(SyncOutboxWorker.OP_HISTORY_CLEAR, "history")
    }
  }

  private suspend fun enqueueOutbox(operationType: String, targetId: String, payloadJson: String = "{}") {
    db.syncOutboxDao().enqueue(
      SyncOutboxEntity(
        id = "evt_${UUID.randomUUID()}",
        operationType = operationType,
        targetId = targetId,
        payloadJson = payloadJson,
        clientUpdatedAtIso = Instant.now().toString(),
      )
    )
    SyncOutboxWorker.enqueue(appContext)
  }

  fun filterMovies(filter: SearchFilterState): List<Movie> = MovieFilterEngine.filterMovies(movies.value, filter)

  fun findMovieById(movieId: String): Movie? = movies.value.firstOrNull { it.id == movieId }

  suspend fun findWatchProgress(movieId: String): WatchProgressEntity? = db.watchProgressDao().findByMovieId(movieId)

  suspend fun findLocalDownloadedFile(movieId: String): String? {
    val rec = db.downloadRecordDao().findByMovieId(movieId) ?: return null
    if (rec.status == "COMPLETED" && rec.localFilePath.isNotBlank() && File(rec.localFilePath).exists()) {
      return rec.localFilePath
    }
    return null
  }

  private fun VideoQualityVariantDto.toDomainQuality(): VideoQualityOption = VideoQualityOption(
    assetId = assetId,
    qualityLabel = qualityLabel.ifBlank { "HD" },
    fileName = fileName,
    fileSizeBytes = fileSizeBytes,
    durationSeconds = durationSeconds,
    codec = codec,
    isDefault = isDefault,
    telegramChannelId = telegramChannelId,
    deliveredMessageId = deliveredMessageId,
  )

  suspend fun resolvePlaybackSource(
    movieId: String,
    preferredQuality: String? = null,
    preferredAssetId: String? = null,
  ): PlaybackSourceInfo = withContext(Dispatchers.IO) {
    // 1. Offline downloaded copy on device storage (when no explicit online quality switch requested)
    if (preferredAssetId.isNullOrBlank() && preferredQuality.isNullOrBlank()) {
      val localPath = findLocalDownloadedFile(movieId)
      if (localPath != null) {
        val localFile = File(localPath)
        return@withContext PlaybackSourceInfo(
          uri = Uri.fromFile(localFile),
          isOfflineFile = true,
          fileSizeBytes = localFile.length(),
          selectedQualityLabel = "Offline",
          availableQualities = _qualitiesByMovieId.value[movieId].orEmpty(),
        )
      }
    }

    // 2. Ensure on-device TDLib session is initialized and settled (device-only streaming)
    if (tdlibHost.authStage.value is TdlibAuthStage.Uninitialized) {
      ensureTdlibInitialized()
    }
    if (tdlibHost.authStage.value is TdlibAuthStage.Initializing) {
      kotlinx.coroutines.withTimeoutOrNull(10_000L) {
        tdlibHost.authStage.first {
          it !is TdlibAuthStage.Initializing && it !is TdlibAuthStage.Uninitialized
        }
      }
    }

    if (!tdlibHost.isReady()) {
      return@withContext PlaybackSourceInfo(
        uri = null,
        isOfflineFile = false,
        isTdlibDirect = false,
        requiresTdlibAuth = true,
        blockReason = PlaybackBlockReason.DIRECT_TELEGRAM_AUTH_REQUIRED,
        errorMessage = "Connect your Telegram account directly on this device to stream videos straight from Telegram.",
      )
    }

    // 3. Fetch personal channel & message ID for requested quality (backend triggers copyMessage if needed)
    val cachedMovie = findMovieById(movieId)
    var channelId = cachedMovie?.telegramChannelId.orEmpty()
    var messageId = cachedMovie?.deliveredMessageId ?: 0L
    var fileSizeBytes = 0L
    var selectedQuality = preferredQuality.orEmpty()
    var selectedAssetId = preferredAssetId.orEmpty()
    var availableQualities = _qualitiesByMovieId.value[movieId].orEmpty()

    val baseUrl = sessionStore.apiBaseUrl.first()
    val manifest = runCatching {
      networkClient.serviceFor(baseUrl)
        .getDownloadManifest(movieId, quality = preferredQuality, assetId = preferredAssetId)
        .body()
    }.getOrNull()
    if (manifest != null) {
      if (manifest.telegramChannelId.isNotBlank()) channelId = manifest.telegramChannelId
      if (manifest.deliveredMessageId > 0L) messageId = manifest.deliveredMessageId
      if (manifest.selectedQuality.isNotBlank()) selectedQuality = manifest.selectedQuality
      if (manifest.assetId.isNotBlank()) selectedAssetId = manifest.assetId
      fileSizeBytes = manifest.fileSizeBytes
      if (manifest.qualities.isNotEmpty()) {
        availableQualities = manifest.qualities.map { it.toDomainQuality() }
        _qualitiesByMovieId.value = _qualitiesByMovieId.value + (movieId to availableQualities)
      }
    }

    var channelIdLong = channelId.trim().toLongOrNull()
    if (channelIdLong == null || messageId <= 0L) {
      // Retry manifest once in case copyMessage delivery was still finishing
      val retryManifest = runCatching {
        delay(800L)
        networkClient.serviceFor(baseUrl)
          .getDownloadManifest(movieId, quality = preferredQuality, assetId = preferredAssetId)
          .body()
      }.getOrNull()
      if (retryManifest != null) {
        if (retryManifest.telegramChannelId.isNotBlank()) channelId = retryManifest.telegramChannelId
        if (retryManifest.deliveredMessageId > 0L) messageId = retryManifest.deliveredMessageId
        if (retryManifest.selectedQuality.isNotBlank()) selectedQuality = retryManifest.selectedQuality
        if (retryManifest.assetId.isNotBlank()) selectedAssetId = retryManifest.assetId
        fileSizeBytes = maxOf(fileSizeBytes, retryManifest.fileSizeBytes)
        if (retryManifest.qualities.isNotEmpty()) {
          availableQualities = retryManifest.qualities.map { it.toDomainQuality() }
          _qualitiesByMovieId.value = _qualitiesByMovieId.value + (movieId to availableQualities)
        }
        channelIdLong = channelId.trim().toLongOrNull()
      }
    }

    if (channelIdLong == null || messageId <= 0L) {
      val channelConnected = _personalChannel.value.state == PersonalChannelState.CONNECTED
      return@withContext PlaybackSourceInfo(
        uri = null,
        isOfflineFile = false,
        isTdlibDirect = false,
        fileSizeBytes = fileSizeBytes,
        selectedQualityLabel = selectedQuality,
        selectedAssetId = selectedAssetId,
        availableQualities = availableQualities,
        blockReason = if (channelConnected) {
          PlaybackBlockReason.STREAM_UNAVAILABLE
        } else {
          PlaybackBlockReason.CHANNEL_SETUP_REQUIRED
        },
        errorMessage = if (channelConnected) {
          "This movie isn't delivered to your personal Telegram channel yet. Tap Retry to prepare it."
        } else {
          "Connect your personal MovieOrbit Telegram channel so videos can be delivered directly to your device."
        },
      )
    }

    // 4. Resolve video directly through TDLib on this device (never via backend video proxy)
    val resolveResult = runCatching {
      tdlibHost.resolveChannelVideoFile(channelIdLong, messageId)
    }
    val tdlibResolved = resolveResult.getOrNull()
    if (tdlibResolved != null) {
      return@withContext PlaybackSourceInfo(
        uri = TdlibStreamingDataSource.buildStreamUri(channelIdLong.toString(), messageId),
        isOfflineFile = false,
        isTdlibDirect = true,
        fileSizeBytes = maxOf(fileSizeBytes, tdlibResolved.totalSize),
        requiresTdlibAuth = false,
        blockReason = PlaybackBlockReason.NONE,
        selectedQualityLabel = selectedQuality.ifBlank {
          availableQualities.firstOrNull { it.isDefault }?.qualityLabel
            ?: availableQualities.firstOrNull()?.qualityLabel
            ?: "HD"
        },
        selectedAssetId = selectedAssetId,
        availableQualities = availableQualities,
      )
    }

    val reason = resolveResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
      ?: "Unable to load this video directly from your Telegram channel right now."
    PlaybackSourceInfo(
      uri = null,
      isOfflineFile = false,
      isTdlibDirect = false,
      fileSizeBytes = fileSizeBytes,
      selectedQualityLabel = selectedQuality,
      selectedAssetId = selectedAssetId,
      availableQualities = availableQualities,
      blockReason = PlaybackBlockReason.STREAM_UNAVAILABLE,
      errorMessage = reason,
    )
  }

  suspend fun startDownload(
    movieId: String,
    title: String,
    posterUrl: String? = null,
  ) = withContext(Dispatchers.IO + NonCancellable) {
    val existing = db.downloadRecordDao().findByMovieId(movieId)
    if (existing != null && existing.status == "COMPLETED" && File(existing.localFilePath).exists()) {
      return@withContext
    }
    if (existing != null && (existing.status == "QUEUED" || existing.status == "DOWNLOADING")) {
      return@withContext
    }
    val resolvedPoster = posterUrl ?: existing?.posterUrl ?: db.movieDao().findById(movieId)?.posterUrl
    val partFile = File(File(appContext.filesDir, "offline_movies"), "$movieId.mp4.part")
    val resumedBytes = if (partFile.exists()) partFile.length() else (existing?.downloadedBytes ?: 0L)
    val wifiOnly = sessionStore.userPreferences.first().wifiOnlyDownloads
    db.downloadRecordDao().upsert(
      DownloadRecordEntity(
        movieId = movieId,
        title = title,
        localFilePath = if (partFile.exists()) partFile.absolutePath else "",
        sha256Checksum = existing?.sha256Checksum.orEmpty(),
        downloadedBytes = resumedBytes,
        totalBytes = existing?.totalBytes ?: 0L,
        status = "QUEUED",
        workRequestId = MovieDownloadWorker.uniqueWorkName(movieId),
        posterUrl = resolvedPoster,
        speedBytesPerSec = 0L,
        errorMessage = "",
      )
    )
    MovieDownloadWorker.enqueue(appContext, movieId, title, wifiOnly, resolvedPoster)
  }

  suspend fun pauseDownload(movieId: String) = withContext(Dispatchers.IO + NonCancellable) {
    MovieDownloadWorker.cancel(appContext, movieId)
    val existing = db.downloadRecordDao().findByMovieId(movieId) ?: return@withContext
    if (existing.status == "COMPLETED") return@withContext
    val partFile = File(File(appContext.filesDir, "offline_movies"), "$movieId.mp4.part")
    val bytes = if (partFile.exists()) partFile.length() else existing.downloadedBytes
    db.downloadRecordDao().upsert(
      existing.copy(
        localFilePath = if (partFile.exists()) partFile.absolutePath else existing.localFilePath,
        downloadedBytes = bytes,
        status = "PAUSED",
        speedBytesPerSec = 0L,
        errorMessage = "Paused by user",
        updatedAtMs = System.currentTimeMillis(),
      )
    )
  }

  suspend fun cancelDownload(movieId: String) = withContext(Dispatchers.IO + NonCancellable) {
    MovieDownloadWorker.cancel(appContext, movieId)
    val offlineFile = File(File(appContext.filesDir, "offline_movies"), "$movieId.mp4")
    val partFile = File(File(appContext.filesDir, "offline_movies"), "$movieId.mp4.part")
    if (offlineFile.exists()) offlineFile.delete()
    if (partFile.exists()) partFile.delete()
    db.downloadRecordDao().deleteByMovieId(movieId)
  }

  suspend fun loadOrCreateAdSessionState(movieId: String, sessionId: String): AdSessionState =
    withContext(Dispatchers.IO) {
      val existing = db.adSessionStateDao().findByMovieId(movieId)
      if (existing != null) {
        AdSessionState(
          movieId = existing.movieId,
          sessionId = existing.sessionId,
          preRollShown = existing.preRollShown,
          midRollCount = existing.midRollCount,
          lastAdContentPositionMs = existing.lastAdContentPositionMs,
          shownSlotIndices = AdPlaybackScheduler.parseShownSlots(existing.shownSlotsCsv),
        )
      } else {
        AdSessionState(movieId = movieId, sessionId = sessionId).also { saveAdSessionState(it) }
      }
    }

  suspend fun saveAdSessionState(state: AdSessionState) = withContext(Dispatchers.IO) {
    db.adSessionStateDao().upsert(
      AdSessionStateEntity(
        movieId = state.movieId,
        sessionId = state.sessionId,
        preRollShown = state.preRollShown,
        midRollCount = state.midRollCount,
        lastAdContentPositionMs = state.lastAdContentPositionMs,
        shownSlotsCsv = AdPlaybackScheduler.serializeShownSlots(state.shownSlotIndices),
      )
    )
  }

  fun disconnectPersonalChannel() {
    repoScope.launch {
      runCatching {
        val baseUrl = sessionStore.apiBaseUrl.first()
        networkClient.serviceFor(baseUrl).disconnectChannel()
      }
      sessionStore.clearPersonalChannel()
      _personalChannel.value = PersonalChannelInfo(state = PersonalChannelState.NOT_CREATED)
    }
  }

  suspend fun signOut() {
    runCatching {
      val baseUrl = sessionStore.apiBaseUrl.first()
      networkClient.serviceFor(baseUrl).logout()
    }
    runCatching { tdlibHost.logOutAndReset() }
    cryptoVault.clearAllSessionSecrets()
    sessionStore.clearPersonalChannel()
    _userProfile.value = UserProfile(displayName = "Guest Viewer", username = "Not connected", isSignedIn = false)
    _personalChannel.value = PersonalChannelInfo(state = PersonalChannelState.NOT_CREATED)
  }

  suspend fun deleteAccount() {
    runCatching {
      val baseUrl = sessionStore.apiBaseUrl.first()
      networkClient.serviceFor(baseUrl).deleteAccount()
    }
    runCatching { tdlibHost.logOutAndReset() }
    db.favoriteDao().clearAll()
    db.watchProgressDao().clearAll()
    db.notificationDao().clearAll()
    db.downloadRecordDao().clearAll()
    db.syncOutboxDao().clearAll()
    db.adSessionStateDao().clearAll()
    cryptoVault.clearAllSessionSecrets()
    sessionStore.clearPersonalChannel()
    _userProfile.value = UserProfile(displayName = "Guest Viewer", username = "Not connected", isSignedIn = false)
    _personalChannel.value = PersonalChannelInfo(state = PersonalChannelState.NOT_CREATED)
  }
}
