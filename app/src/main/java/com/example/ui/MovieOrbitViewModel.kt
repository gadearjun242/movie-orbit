package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ads.AdSessionState
import com.example.data.MovieOrbitRepository
import com.example.data.MovieOrbitSessionStore
import com.example.model.BackendConnectionConfig
import com.example.model.DownloadRecord
import com.example.model.Movie
import com.example.model.MovieSortOption
import com.example.model.NotificationItem
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.SearchFilterState
import com.example.model.TelegramAuthUiState
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.network.AdCampaignDto
import com.example.network.MovieOrbitNetworkClient
import com.example.telegram.TdlibAuthStage
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MovieOrbitViewModel(
  private val repository: MovieOrbitRepository,
  private val sessionStore: MovieOrbitSessionStore,
) : ViewModel() {

  val movies: StateFlow<List<Movie>> = repository.movies
  val recommendedMovies: StateFlow<List<Movie>> = repository.recommendedMovies
  val favorites: StateFlow<List<Movie>> = repository.movies
    .map { list -> list.filter { it.isFavorite } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val watchHistory: StateFlow<List<WatchHistoryEntry>> = repository.watchHistory
  val notifications: StateFlow<List<NotificationItem>> = repository.notifications
  val hasUnreadNotifications: StateFlow<Boolean> = repository.notifications
    .map { list -> list.any { it.isUnread } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  val downloads: StateFlow<List<DownloadRecord>> = repository.downloads
  val activeAds: StateFlow<List<AdCampaignDto>> = repository.activeAds
  val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCount
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

  val userProfile: StateFlow<UserProfile> = repository.userProfile
  val personalChannel: StateFlow<PersonalChannelInfo> = repository.personalChannel
  val backendStatus: StateFlow<BackendConnectionConfig> = repository.backendStatus
  val tdlibAuthStage: StateFlow<TdlibAuthStage> = repository.tdlibAuthStage

  val userPreferences: StateFlow<UserPreferences> = sessionStore.userPreferences
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

  val recentSearches: StateFlow<List<String>> = sessionStore.recentSearches
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val onboardingCompleted: StateFlow<Boolean> = sessionStore.onboardingCompleted
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  val setupCompleted: StateFlow<Boolean> = sessionStore.setupCompleted
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  private val _telegramAuthState = MutableStateFlow(TelegramAuthUiState.DEFAULT)
  val telegramAuthState: StateFlow<TelegramAuthUiState> = _telegramAuthState.asStateFlow()

  private val _pendingExternalUri = MutableSharedFlow<String>(extraBufferCapacity = 2)
  val pendingExternalUri: SharedFlow<String> = _pendingExternalUri.asSharedFlow()

  private val _activePairingNonce = MutableStateFlow<String?>(null)
  val activePairingNonce: StateFlow<String?> = _activePairingNonce.asStateFlow()

  private val _searchFilterState = MutableStateFlow(SearchFilterState())
  val searchFilterState: StateFlow<SearchFilterState> = _searchFilterState.asStateFlow()

  val searchResults: StateFlow<List<Movie>> = combine(movies, _searchFilterState) { _, filter ->
    repository.filterMovies(filter)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _isHomeLoading = MutableStateFlow(false)
  val isHomeLoading: StateFlow<Boolean> = _isHomeLoading.asStateFlow()

  private val _isOffline = MutableStateFlow(false)
  val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
  val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

  private val startupHydrationJob: Job = viewModelScope.launch {
    hydrateInitialData()
  }

  private suspend fun hydrateInitialData() {
    val savedUrl = sessionStore.apiBaseUrl.first()
    val status = repository.checkBackendCapabilities(savedUrl)
    _isOffline.value = !status.isBackendReachable
    if (status.isBackendReachable) {
      repository.syncCatalogueAndAccount()
    }
  }

  /**
   * Holds the splash screen for at least 3 seconds and until initial user/catalogue
   * hydration finishes (bounded at 8s so offline startups never hang).
   */
  suspend fun awaitStartupHydration() = coroutineScope {
    val minSplash = async { delay(3_000L) }
    val dataSync = async {
      withTimeoutOrNull(8_000L) {
        if (startupHydrationJob.isActive) {
          startupHydrationJob.join()
        } else {
          hydrateInitialData()
        }
      }
    }
    minSplash.await()
    dataSync.await()
  }

  suspend fun resolveStartRouteAfterSplash(): String {
    val didOnboard = sessionStore.onboardingCompleted.first()
    val didSetup = sessionStore.setupCompleted.first()
    return when {
      didSetup -> com.example.ui.navigation.MovieOrbitRoutes.HOME
      didOnboard -> com.example.ui.navigation.MovieOrbitRoutes.TELEGRAM_SIGN_IN
      else -> com.example.ui.navigation.MovieOrbitRoutes.ONBOARDING_1
    }
  }

  fun completeOnboarding() {
    viewModelScope.launch {
      sessionStore.markOnboardingCompleted(true)
    }
  }

  fun skipSetupToBrowse() {
    viewModelScope.launch {
      sessionStore.markOnboardingCompleted(true)
      sessionStore.markSetupCompleted(true)
    }
  }

  fun startTelegramSignIn() {
    viewModelScope.launch {
      _telegramAuthState.value = TelegramAuthUiState.LOADING
      val url = sessionStore.apiBaseUrl.first()
      val status = repository.checkBackendCapabilities(url)
      if (!status.isBackendReachable || !status.isTelegramConfigured) {
        _telegramAuthState.value = TelegramAuthUiState.FAILED
        _snackbarMessages.tryEmit(
          if (!status.isBackendReachable) {
            "Unable to reach MovieOrbit services. Check your connection or server settings."
          } else {
            "Telegram sign-in is not ready yet. Please try again shortly."
          }
        )
        return@launch
      }

      val deepLink = repository.startTelegramAuthDeepLink()
      if (deepLink.isNullOrBlank()) {
        _telegramAuthState.value = TelegramAuthUiState.FAILED
        _snackbarMessages.tryEmit("Could not start Telegram sign-in. Please try again.")
      } else {
        _pendingExternalUri.tryEmit(deepLink)
      }
    }
  }

  fun handleTelegramAuthCallback(params: Map<String, String>, onSignedIn: () -> Unit) {
    viewModelScope.launch {
      _telegramAuthState.value = TelegramAuthUiState.LOADING
      val ok = repository.completeTelegramAuthFromCallback(params)
      if (ok) {
        _telegramAuthState.value = TelegramAuthUiState.CONNECTED
        repository.syncCatalogueAndAccount()
        onSignedIn()
      } else {
        _telegramAuthState.value = TelegramAuthUiState.FAILED
        _snackbarMessages.tryEmit("Could not verify Telegram login signature.")
      }
    }
  }

  fun resetTelegramAuthState() {
    _telegramAuthState.value = TelegramAuthUiState.DEFAULT
  }

  fun requestPersonalChannelCreation(consentAccepted: Boolean) {
    if (!consentAccepted) {
      _snackbarMessages.tryEmit("Explicit consent is required before creating a personal channel.")
      return
    }
    viewModelScope.launch {
      val url = sessionStore.apiBaseUrl.first()
      val status = repository.checkBackendCapabilities(url)
      if (!status.isBackendReachable || !status.isTelegramConfigured) {
        _snackbarMessages.tryEmit("Connect to MovieOrbit services first before creating your channel.")
        return@launch
      }
      val challenge = repository.requestPersonalChannelChallenge()
      if (challenge == null) {
        _snackbarMessages.tryEmit("Sign in with Telegram before setting up your personal channel.")
      } else {
        _activePairingNonce.value = challenge.pairingNonce
        _pendingExternalUri.tryEmit(challenge.qrDeepLinkUrl)
      }
    }
  }

  fun verifyPersonalChannelPairing(telegramChannelId: String, onPaired: () -> Unit) {
    val nonce = _activePairingNonce.value
    if (nonce.isNullOrBlank() || telegramChannelId.trim().length < 2) {
      _snackbarMessages.tryEmit("Start the QR setup challenge and enter a valid Telegram channel ID.")
      return
    }
    viewModelScope.launch {
      val ok = repository.verifyChannelPairing(nonce = nonce, channelId = telegramChannelId.trim())
      if (ok) {
        _activePairingNonce.value = null
        sessionStore.markSetupCompleted(true)
        _snackbarMessages.tryEmit("Personal MovieOrbit channel connected.")
        onPaired()
      } else {
        _snackbarMessages.tryEmit("Pairing verification failed. Check the channel ID or restart challenge.")
      }
    }
  }

  fun initializeTdlibDeviceSession(apiIdInput: String? = null, apiHashInput: String? = null) {
    viewModelScope.launch {
      val parsedId = apiIdInput?.trim()?.toIntOrNull()
      val cleanHash = apiHashInput?.trim()?.takeIf { it.isNotBlank() }
      val ok = repository.ensureTdlibInitialized(parsedId, cleanHash)
      if (!ok) {
        _snackbarMessages.tryEmit("Connect to MovieOrbit or enter your Telegram app credentials to enable direct playback.")
      } else {
        _snackbarMessages.tryEmit("Direct channel streaming is ready.")
      }
    }
  }

  fun startTdlibQrAuth() {
    viewModelScope.launch {
      if (tdlibAuthStage.value is TdlibAuthStage.Uninitialized) {
        repository.ensureTdlibInitialized()
      }
      repository.tdlibHost.requestQrAuthentication().onFailure { err ->
        _snackbarMessages.tryEmit(err.message ?: "Unable to open Telegram QR approval.")
      }
    }
  }

  fun submitTdlibPhone(phoneNumber: String) {
    viewModelScope.launch {
      repository.tdlibHost.submitPhoneNumber(phoneNumber).onFailure { err ->
        _snackbarMessages.tryEmit(err.message ?: "Invalid phone number.")
      }
    }
  }

  fun submitTdlibCode(code: String) {
    viewModelScope.launch {
      repository.tdlibHost.submitAuthCode(code).onFailure { err ->
        _snackbarMessages.tryEmit(err.message ?: "Verification code rejected.")
      }
    }
  }

  fun submitTdlibPassword(password: String) {
    viewModelScope.launch {
      repository.tdlibHost.submitPassword(password).onFailure { err ->
        _snackbarMessages.tryEmit(err.message ?: "2FA password incorrect.")
      }
    }
  }

  fun createAndPairChannelViaTdlib(onPaired: () -> Unit = {}) {
    viewModelScope.launch {
      val result = repository.autoCreateAndPairPersonalChannelViaTdlib()
      result.onSuccess {
        _activePairingNonce.value = null
        sessionStore.markSetupCompleted(true)
        _snackbarMessages.tryEmit("Personal channel created and connected.")
        onPaired()
      }.onFailure { err ->
        _snackbarMessages.tryEmit(err.message ?: "Could not create your personal channel right now.")
      }
    }
  }

  fun updateBackendUrl(newUrl: String) {
    viewModelScope.launch {
      val trimmed = newUrl.trim()
      if (trimmed.isEmpty()) {
        _snackbarMessages.tryEmit("Please enter a valid server address.")
        return@launch
      }
      val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
        trimmed
      } else {
        "https://$trimmed"
      }
      if (!MovieOrbitNetworkClient.isSecureProductionUrl(withScheme)) {
        _snackbarMessages.tryEmit("Please use an HTTPS server address.")
        return@launch
      }
      val normalized = MovieOrbitNetworkClient.normalizeApiBaseUrl(withScheme).trimEnd('/')
      sessionStore.updateApiBaseUrl(normalized)
      val status = repository.checkBackendCapabilities(normalized)
      _isOffline.value = !status.isBackendReachable
      if (status.isBackendReachable) {
        repository.syncCatalogueAndAccount()
      }
      _snackbarMessages.tryEmit(
        if (status.isBackendReachable) {
          "Connected to MovieOrbit."
        } else {
          "Could not connect to that server address."
        }
      )
    }
  }

  fun retryConnection() {
    viewModelScope.launch {
      _isHomeLoading.value = true
      val url = sessionStore.apiBaseUrl.first()
      val status = repository.checkBackendCapabilities(url)
      _isOffline.value = !status.isBackendReachable
      if (status.isBackendReachable) {
        repository.syncCatalogueAndAccount()
      }
      _isHomeLoading.value = false
    }
  }

  fun toggleFavorite(movieId: String) {
    repository.toggleFavorite(movieId)
  }

  fun saveUserPreferences(prefs: UserPreferences) {
    repository.enqueuePreferencesSync(prefs)
    _snackbarMessages.tryEmit("Preferences saved.")
  }

  fun updateSearchQuery(query: String) {
    _searchFilterState.value = _searchFilterState.value.copy(query = query)
  }

  fun submitSearch(query: String) {
    val clean = query.trim()
    _searchFilterState.value = _searchFilterState.value.copy(query = clean)
    viewModelScope.launch {
      if (clean.isNotEmpty()) {
        sessionStore.addRecentSearch(clean)
      }
    }
  }

  fun removeRecentSearch(query: String) {
    viewModelScope.launch {
      sessionStore.removeRecentSearch(query)
    }
  }

  fun clearRecentSearches() {
    viewModelScope.launch {
      sessionStore.clearRecentSearches()
    }
  }

  fun applySearchFilters(filter: SearchFilterState) {
    _searchFilterState.value = filter
  }

  fun cycleSearchSort() {
    val entries = MovieSortOption.entries
    val currentIdx = entries.indexOf(_searchFilterState.value.sortBy)
    val nextSort = entries[(currentIdx + 1) % entries.size]
    _searchFilterState.value = _searchFilterState.value.copy(sortBy = nextSort)
  }

  fun countMatchingMovies(draft: SearchFilterState): Int = repository.filterMovies(draft).size

  fun findMovieById(movieId: String): Movie? = repository.findMovieById(movieId)

  fun relatedMoviesFor(movie: Movie?): List<Movie> {
    if (movie == null) return emptyList()
    return movies.value.filter { candidate ->
      candidate.id != movie.id && candidate.genres.any { movie.genres.contains(it) }
    }
  }

  fun remindMeWhenAvailable(movieId: String) {
    val title = repository.findMovieById(movieId)?.title ?: "Movie"
    _snackbarMessages.tryEmit("Reminder saved for $title when delivered to your channel.")
  }

  fun requestDownload(movieId: String) {
    val movie = repository.findMovieById(movieId) ?: return
    viewModelScope.launch {
      repository.startDownload(movieId = movie.id, title = movie.title)
      _snackbarMessages.tryEmit("Queued offline download for ${movie.title}.")
    }
  }

  fun cancelOrRemoveDownload(movieId: String) {
    viewModelScope.launch {
      repository.cancelDownload(movieId)
      _snackbarMessages.tryEmit("Download removed.")
    }
  }

  suspend fun resolvePlaybackSource(movieId: String): MovieOrbitRepository.PlaybackSourceInfo =
    repository.resolvePlaybackSource(movieId)

  suspend fun loadInitialProgressMs(movieId: String): Long =
    repository.findWatchProgress(movieId)?.watchedPositionMs ?: 0L

  suspend fun loadAdSessionState(movieId: String, sessionId: String): AdSessionState =
    repository.loadOrCreateAdSessionState(movieId, sessionId)

  suspend fun saveAdSessionState(state: AdSessionState) = repository.saveAdSessionState(state)

  fun saveWatchProgress(movieId: String, positionMs: Long, durationMs: Long, completed: Boolean) {
    repository.saveWatchProgress(movieId, positionMs, durationMs, completed)
  }

  fun recordAnalyticsEvent(
    eventType: String,
    movieId: String,
    sessionId: String,
    watchedMs: Long,
    completionPct: Int,
  ) {
    viewModelScope.launch {
      val analyticsEnabled = sessionStore.userPreferences.first().analyticsConsent
      if (!analyticsEnabled && eventType == "WATCH_HEARTBEAT") return@launch
      repository.enqueueAnalyticsEvent(eventType, movieId, sessionId, watchedMs, completionPct)
    }
  }

  fun recordAdEvent(campaignId: String, eventType: String, movieId: String, sessionId: String, slotIndex: Int) {
    repository.enqueueAdEvent(campaignId, eventType, movieId, sessionId, slotIndex)
  }

  fun markAllNotificationsRead() {
    repository.markAllNotificationsRead()
  }

  fun markNotificationRead(id: String) {
    repository.markNotificationRead(id)
  }

  fun clearWatchHistory() {
    repository.clearWatchHistory()
    _snackbarMessages.tryEmit("Watch history cleared.")
  }

  fun disconnectPersonalChannel() {
    repository.disconnectPersonalChannel()
    _snackbarMessages.tryEmit("Personal MovieOrbit channel disconnected.")
  }

  fun signOut() {
    viewModelScope.launch {
      repository.signOut()
      _telegramAuthState.value = TelegramAuthUiState.DEFAULT
      _snackbarMessages.tryEmit("Signed out from MovieOrbit.")
    }
  }

  fun deleteAccount() {
    viewModelScope.launch {
      repository.deleteAccount()
      _telegramAuthState.value = TelegramAuthUiState.DEFAULT
      _snackbarMessages.tryEmit("Your MovieOrbit account and local data were deleted.")
    }
  }

  fun personalChannelStateSummary(): PersonalChannelState = personalChannel.value.state

  class Factory(
    private val repository: MovieOrbitRepository,
    private val sessionStore: MovieOrbitSessionStore,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return MovieOrbitViewModel(repository, sessionStore) as T
    }
  }
}
