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
  val recommendedMovies: StateFlow<List<Movie>> = combine(
    repository.recommendedMovies,
    repository.movies,
  ) { recs, allMovies ->
    val byId = allMovies.associateBy { it.id }
    recs.map { rec -> byId[rec.id]?.let { rec.copy(isFavorite = it.isFavorite) } ?: rec }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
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

  val notificationPermissionRequested: StateFlow<Boolean?> = sessionStore.notificationPermissionRequested
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  private val _telegramAuthState = MutableStateFlow(TelegramAuthUiState.DEFAULT)
  val telegramAuthState: StateFlow<TelegramAuthUiState> = _telegramAuthState.asStateFlow()

  private val _activeAuthNonce = MutableStateFlow<String?>(null)
  val activeAuthNonce: StateFlow<String?> = _activeAuthNonce.asStateFlow()

  private val _activeAuthBotUsername = MutableStateFlow("")
  val activeAuthBotUsername: StateFlow<String> = _activeAuthBotUsername.asStateFlow()

  private val _activeAuthDeepLink = MutableStateFlow<String?>(null)

  private val _authWaitingMessage = MutableStateFlow("Tap Start inside Telegram to confirm your account.")
  val authWaitingMessage: StateFlow<String> = _authWaitingMessage.asStateFlow()

  private val _isPhoneAuthInProgress = MutableStateFlow(false)
  val isPhoneAuthInProgress: StateFlow<Boolean> = _isPhoneAuthInProgress.asStateFlow()

  private val _authCompletedEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
  val authCompletedEvent: SharedFlow<Unit> = _authCompletedEvent.asSharedFlow()

  private val _pendingExternalUri = MutableSharedFlow<String>(extraBufferCapacity = 2)
  val pendingExternalUri: SharedFlow<String> = _pendingExternalUri.asSharedFlow()

  private val _activePairingNonce = MutableStateFlow<String?>(null)
  val activePairingNonce: StateFlow<String?> = _activePairingNonce.asStateFlow()

  private val _isSettingUpChannel = MutableStateFlow(false)
  val isSettingUpChannel: StateFlow<Boolean> = _isSettingUpChannel.asStateFlow()

  private val _channelSetupError = MutableStateFlow<String?>(null)
  val channelSetupError: StateFlow<String?> = _channelSetupError.asStateFlow()

  private val _searchFilterState = MutableStateFlow(SearchFilterState())
  val searchFilterState: StateFlow<SearchFilterState> = _searchFilterState.asStateFlow()

  val searchResults: StateFlow<List<Movie>> = combine(movies, _searchFilterState) { _, filter ->
    repository.filterMovies(filter)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _isHomeLoading = MutableStateFlow(false)
  val isHomeLoading: StateFlow<Boolean> = _isHomeLoading.asStateFlow()

  private val _isRefreshing = MutableStateFlow(false)
  val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

  private val _isSearchingRemote = MutableStateFlow(false)
  val isSearchingRemote: StateFlow<Boolean> = _isSearchingRemote.asStateFlow()

  private val _isOffline = MutableStateFlow(false)
  val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 6)
  val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

  private var authPollingJob: Job? = null
  private var searchDebounceJob: Job? = null
  private var phoneLoginFlowActive: Boolean = false
  private var activePhoneLoginNonce: String? = null
  private var activePhoneLoginBot: String? = null

  private val startupHydrationJob: Job = viewModelScope.launch {
    hydrateInitialData()
  }

  init {
    viewModelScope.launch {
      tdlibAuthStage.collect { stage ->
        if (stage is TdlibAuthStage.Ready && phoneLoginFlowActive) {
          if (userProfile.value.isSignedIn) {
            phoneLoginFlowActive = false
            _isPhoneAuthInProgress.value = false
            _telegramAuthState.value = TelegramAuthUiState.CONNECTED
            _authCompletedEvent.tryEmit(Unit)
          } else {
            finishPhoneTdlibSignIn()
          }
        } else if (stage is TdlibAuthStage.Error && phoneLoginFlowActive) {
          _isPhoneAuthInProgress.value = false
        }
      }
    }
  }

  private suspend fun hydrateInitialData() {
    repository.restoreProfileFromVault()
    val savedUrl = sessionStore.apiBaseUrl.first()
    val status = repository.checkBackendCapabilities(savedUrl)
    _isOffline.value = !status.isBackendReachable
    if (status.isBackendReachable) {
      repository.syncCatalogueAndAccount()
    }
  }

  /**
   * Holds the splash screen for at least 3 seconds AND until initial user/catalogue
   * hydration completes (bounded at 16s so serverless cold-starts load movies cleanly before Home,
   * while offline devices exit right at 3s once reachability check fails).
   */
  suspend fun awaitStartupHydration() = coroutineScope {
    val minSplash = async { delay(3_000L) }
    val dataSync = async {
      withTimeoutOrNull(16_000L) {
        if (startupHydrationJob.isActive) {
          startupHydrationJob.join()
        } else {
          hydrateInitialData()
        }
        // Allow Room Flow StateFlow observers one tick to publish synced movies before leaving Splash.
        delay(50L)
      }
    }
    minSplash.await()
    dataSync.await()
  }

  suspend fun resolveStartRouteAfterSplash(): String {
    val didOnboard = sessionStore.onboardingCompleted.first()
    val didSetup = sessionStore.setupCompleted.first()
    return resolveStartDestination(
      didOnboard = didOnboard,
      isSignedIn = userProfile.value.isSignedIn,
      channelState = personalChannel.value.state,
      isOffline = isOffline.value,
      setupFlagSaved = didSetup,
    )
  }

  fun canAccessProtectedAppContent(): Boolean =
    userProfile.value.isSignedIn &&
      (personalChannel.value.state == PersonalChannelState.CONNECTED || setupCompleted.value)

  fun completeOnboarding() {
    viewModelScope.launch {
      sessionStore.markOnboardingCompleted(true)
    }
  }

  fun markChannelSetupCompleted() {
    viewModelScope.launch {
      sessionStore.markOnboardingCompleted(true)
      if (userProfile.value.isSignedIn && personalChannel.value.state == PersonalChannelState.CONNECTED) {
        sessionStore.savePersonalChannel(personalChannel.value)
        sessionStore.markSetupCompleted(true)
      }
    }
  }

  fun startTelegramSignIn() {
    startPhoneCodeSignIn()
  }

  private fun beginAuthStatusPolling(nonce: String) {
    authPollingJob?.cancel()
    authPollingJob = viewModelScope.launch {
      delay(1_200L)
      repeat(45) {
        if (userProfile.value.isSignedIn || _telegramAuthState.value != TelegramAuthUiState.LOADING) {
          return@launch
        }
        val finished = pollSingleLoginCheck(nonce)
        if (finished) return@launch
        delay(2_000L)
      }
      if (_telegramAuthState.value == TelegramAuthUiState.LOADING && !userProfile.value.isSignedIn) {
        _telegramAuthState.value = TelegramAuthUiState.FAILED
        _snackbarMessages.tryEmit("Timed out waiting for Telegram confirmation. Tap Continue with Telegram to try again.")
      }
    }
  }

  private suspend fun pollSingleLoginCheck(nonce: String): Boolean {
    return when (repository.pollTelegramAuthStatus(nonce)) {
      MovieOrbitRepository.AuthStatusPollResult.Connected -> {
        _activeAuthNonce.value = null
        activePhoneLoginNonce = null
        _telegramAuthState.value = TelegramAuthUiState.CONNECTED
        _authCompletedEvent.tryEmit(Unit)
        viewModelScope.launch { repository.syncCatalogueAndAccount() }
        true
      }
      MovieOrbitRepository.AuthStatusPollResult.Expired,
      MovieOrbitRepository.AuthStatusPollResult.Consumed -> {
        if (userProfile.value.isSignedIn) {
          _telegramAuthState.value = TelegramAuthUiState.CONNECTED
          _authCompletedEvent.tryEmit(Unit)
        } else {
          _activeAuthNonce.value = null
          _telegramAuthState.value = TelegramAuthUiState.FAILED
          _snackbarMessages.tryEmit("That Telegram sign-in session expired. Please tap Continue with Telegram again.")
        }
        true
      }
      MovieOrbitRepository.AuthStatusPollResult.Pending,
      MovieOrbitRepository.AuthStatusPollResult.Error -> false
    }
  }

  fun checkTelegramLoginNow() {
    val nonce = _activeAuthNonce.value ?: activePhoneLoginNonce ?: return
    viewModelScope.launch {
      if (userProfile.value.isSignedIn) {
        _telegramAuthState.value = TelegramAuthUiState.CONNECTED
        _authCompletedEvent.tryEmit(Unit)
        return@launch
      }
      val matched = pollSingleLoginCheck(nonce)
      if (!matched && _telegramAuthState.value == TelegramAuthUiState.LOADING) {
        _authWaitingMessage.value =
          "Still confirming your direct Telegram session. Please wait a moment and tap Check now."
      }
    }
  }

  fun reopenTelegramBotLink() {
    val deepLink = _activeAuthDeepLink.value
    if (!deepLink.isNullOrBlank()) {
      _pendingExternalUri.tryEmit(deepLink)
    } else {
      startTelegramSignIn()
    }
  }

  fun cancelTelegramSignIn() {
    authPollingJob?.cancel()
    phoneLoginFlowActive = false
    _isPhoneAuthInProgress.value = false
    _activeAuthNonce.value = null
    activePhoneLoginNonce = null
    _telegramAuthState.value = TelegramAuthUiState.CANCELLED
  }

  fun advanceOrRetryTelegramReady() {
    if (userProfile.value.isSignedIn && tdlibAuthStage.value is TdlibAuthStage.Ready) {
      phoneLoginFlowActive = false
      _isPhoneAuthInProgress.value = false
      _telegramAuthState.value = TelegramAuthUiState.CONNECTED
      _authCompletedEvent.tryEmit(Unit)
      viewModelScope.launch { repository.syncCatalogueAndAccount() }
      return
    }
    if (tdlibAuthStage.value is TdlibAuthStage.Ready && activePhoneLoginNonce != null && activePhoneLoginBot != null) {
      viewModelScope.launch { finishPhoneTdlibSignIn() }
      return
    }
    startPhoneCodeSignIn()
  }

  fun startPhoneCodeSignIn() {
    if (_isPhoneAuthInProgress.value) return
    val stage = tdlibAuthStage.value
    if (userProfile.value.isSignedIn && stage is TdlibAuthStage.Ready) {
      phoneLoginFlowActive = false
      _telegramAuthState.value = TelegramAuthUiState.CONNECTED
      _authCompletedEvent.tryEmit(Unit)
      viewModelScope.launch { repository.syncCatalogueAndAccount() }
      return
    }
    if (phoneLoginFlowActive && activePhoneLoginNonce != null &&
      stage !is TdlibAuthStage.Uninitialized &&
      stage !is TdlibAuthStage.Error
    ) {
      return
    }
    authPollingJob?.cancel()
    viewModelScope.launch {
      _isPhoneAuthInProgress.value = true
      try {
        val challenge = kotlinx.coroutines.withTimeoutOrNull(25_000L) {
          repository.startPhoneTelegramAuthChallenge()
        }
        if (challenge == null) {
          _telegramAuthState.value = TelegramAuthUiState.FAILED
          _snackbarMessages.tryEmit("Unable to connect right now. Check your internet and tap Try again.")
          return@launch
        }
        activePhoneLoginNonce = challenge.stateNonce
        activePhoneLoginBot = challenge.botUsername
        phoneLoginFlowActive = true
        _telegramAuthState.value = TelegramAuthUiState.DEFAULT
        if (tdlibAuthStage.value is TdlibAuthStage.Ready) {
          finishPhoneTdlibSignIn()
        }
      } finally {
        _isPhoneAuthInProgress.value = false
      }
    }
  }

  private suspend fun finishPhoneTdlibSignIn() {
    val nonce = activePhoneLoginNonce ?: return
    val bot = activePhoneLoginBot ?: return
    phoneLoginFlowActive = false
    _telegramAuthState.value = TelegramAuthUiState.LOADING
    _authWaitingMessage.value = "Setting up your movie space..."
    val ok = repository.completePhoneTdlibChallenge(nonce, bot)
    _isPhoneAuthInProgress.value = false
    if (ok) {
      _activeAuthNonce.value = null
      activePhoneLoginNonce = null
      _telegramAuthState.value = TelegramAuthUiState.CONNECTED
      _authCompletedEvent.tryEmit(Unit)
      viewModelScope.launch { repository.syncCatalogueAndAccount() }
    } else {
      _activeAuthNonce.value = nonce
      _activeAuthBotUsername.value = bot
      _telegramAuthState.value = TelegramAuthUiState.FAILED
      _snackbarMessages.tryEmit("Couldn't finish confirmation right now. Tap Try again.")
    }
  }

  fun onAppResumed() {
    if (_telegramAuthState.value == TelegramAuthUiState.LOADING && !userProfile.value.isSignedIn) {
      checkTelegramLoginNow()
    }
    if (userProfile.value.isSignedIn &&
      (personalChannel.value.state == PersonalChannelState.AWAITING_QR_APPROVAL ||
        personalChannel.value.state == PersonalChannelState.VERIFYING_NONCE)
    ) {
      refreshPersonalChannelStatus()
    }
  }

  fun refreshPersonalChannelStatus() {
    viewModelScope.launch {
      repository.pollPersonalChannelStatus()
    }
  }

  fun handleTelegramAuthCallback(params: Map<String, String>, onSignedIn: () -> Unit) {
    viewModelScope.launch {
      if (userProfile.value.isSignedIn) {
        authPollingJob?.cancel()
        _telegramAuthState.value = TelegramAuthUiState.CONNECTED
        onSignedIn()
        return@launch
      }
      _telegramAuthState.value = TelegramAuthUiState.LOADING
      _authWaitingMessage.value = "Completing sign-in..."
      val nonce = params["nonce"]
      val claim = params["claim"]
      val ok = when {
        !nonce.isNullOrBlank() && !claim.isNullOrBlank() ->
          repository.exchangeTelegramAuthClaim(nonce, claim)
        !params["hash"].isNullOrBlank() ->
          repository.completeTelegramAuthFromCallback(params)
        else -> false
      }
      if (ok) {
        authPollingJob?.cancel()
        _activeAuthNonce.value = null
        activePhoneLoginNonce = null
        _telegramAuthState.value = TelegramAuthUiState.CONNECTED
        repository.syncCatalogueAndAccount()
        onSignedIn()
      } else if (userProfile.value.isSignedIn) {
        _telegramAuthState.value = TelegramAuthUiState.CONNECTED
        onSignedIn()
      } else {
        _telegramAuthState.value = TelegramAuthUiState.FAILED
        _snackbarMessages.tryEmit("Could not verify Telegram sign-in link. Please try again.")
      }
    }
  }

  fun resetTelegramAuthState() {
    authPollingJob?.cancel()
    phoneLoginFlowActive = false
    _isPhoneAuthInProgress.value = false
    _activeAuthNonce.value = null
    activePhoneLoginNonce = null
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
      if (!userProfile.value.isSignedIn && activePhoneLoginNonce == null) {
        val url = sessionStore.apiBaseUrl.first()
        val status = repository.checkBackendCapabilities(url)
        if (status.isBackendReachable) {
          val challenge = repository.startPhoneTelegramAuthChallenge()
          if (challenge != null) {
            activePhoneLoginNonce = challenge.stateNonce
            activePhoneLoginBot = challenge.botUsername
            phoneLoginFlowActive = true
          }
        }
      } else if (tdlibAuthStage.value is TdlibAuthStage.Uninitialized) {
        repository.ensureTdlibInitialized()
      }
      repository.tdlibHost.requestQrAuthentication().onFailure { err ->
        _snackbarMessages.tryEmit(err.message ?: "Unable to open Telegram approval.")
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
    if (_isSettingUpChannel.value) return
    viewModelScope.launch {
      _isSettingUpChannel.value = true
      _channelSetupError.value = null
      val result = repository.autoCreateAndPairPersonalChannelViaTdlib()
      _isSettingUpChannel.value = false
      result.onSuccess {
        _activePairingNonce.value = null
        sessionStore.markSetupCompleted(true)
        onPaired()
      }.onFailure { err ->
        val friendly = err.message?.takeIf { it.isNotBlank() && !it.contains("TDLib", ignoreCase = true) }
          ?: "We couldn't finish setup just now. Please try again."
        _channelSetupError.value = friendly
        _snackbarMessages.tryEmit(friendly)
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
    refreshLibrary(showFeedback = false, showSkeletonIfEmpty = true)
  }

  fun refreshLibrary(showFeedback: Boolean = true, showSkeletonIfEmpty: Boolean = false) {
    if (_isRefreshing.value || _isHomeLoading.value) return
    viewModelScope.launch {
      _isRefreshing.value = true
      if (showSkeletonIfEmpty && movies.value.isEmpty()) {
        _isHomeLoading.value = true
      }
      val url = sessionStore.apiBaseUrl.first()
      val status = repository.checkBackendCapabilities(url)
      _isOffline.value = !status.isBackendReachable
      val synced = if (status.isBackendReachable) {
        repository.syncCatalogueAndAccount()
      } else {
        false
      }
      _isHomeLoading.value = false
      _isRefreshing.value = false
      if (showFeedback) {
        _snackbarMessages.tryEmit(
          if (synced) "Movies and library refreshed."
          else "Unable to refresh right now. Showing saved library."
        )
      }
    }
  }

  fun toggleFavorite(movieId: String) {
    viewModelScope.launch {
      val nowFavorite = repository.toggleFavorite(movieId)
      _snackbarMessages.tryEmit(
        if (nowFavorite) "Added to favorites." else "Removed from favorites."
      )
    }
  }

  fun refreshMovieDetails(movieId: String) {
    viewModelScope.launch {
      repository.refreshMovieDetails(movieId)
    }
  }

  fun saveUserPreferences(prefs: UserPreferences) {
    repository.enqueuePreferencesSync(prefs)
    _snackbarMessages.tryEmit("Preferences saved.")
  }

  fun onNotificationPermissionResult(granted: Boolean) {
    viewModelScope.launch {
      sessionStore.markNotificationPermissionRequested(true)
      val current = sessionStore.userPreferences.first()
      if (current.notificationsEnabled != granted) {
        repository.enqueuePreferencesSync(current.copy(notificationsEnabled = granted))
      } else {
        repository.syncFcmRegistrationAndTopics()
      }
    }
  }

  fun updateSearchQuery(query: String) {
    _searchFilterState.value = _searchFilterState.value.copy(query = query)
    searchDebounceJob?.cancel()
    val clean = query.trim()
    if (clean.length < 2) {
      _isSearchingRemote.value = false
      return
    }
    searchDebounceJob = viewModelScope.launch {
      delay(2_000L)
      _isSearchingRemote.value = true
      repository.searchCatalogueRemote(clean)
      _isSearchingRemote.value = false
    }
  }

  fun submitSearch(query: String) {
    val clean = query.trim()
    searchDebounceJob?.cancel()
    _searchFilterState.value = _searchFilterState.value.copy(query = clean)
    viewModelScope.launch {
      if (clean.isNotEmpty()) {
        sessionStore.addRecentSearch(clean)
        _isSearchingRemote.value = true
        repository.searchCatalogueRemote(clean)
        _isSearchingRemote.value = false
      } else {
        _isSearchingRemote.value = false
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
    val movie = repository.findMovieById(movieId)
    val existingDownload = downloads.value.firstOrNull { it.movieId == movieId }
    val title = movie?.title ?: existingDownload?.title ?: return
    val posterUrl = movie?.posterUrl ?: existingDownload?.posterUrl
    viewModelScope.launch {
      repository.startDownload(movieId = movieId, title = title, posterUrl = posterUrl)
      _snackbarMessages.tryEmit("Queued offline download for $title.")
    }
  }

  fun pauseDownload(movieId: String) {
    viewModelScope.launch {
      repository.pauseDownload(movieId)
      _snackbarMessages.tryEmit("Download paused.")
    }
  }

  fun cancelOrRemoveDownload(movieId: String) {
    viewModelScope.launch {
      repository.cancelDownload(movieId)
      _snackbarMessages.tryEmit("Download removed.")
    }
  }

  suspend fun resolvePlaybackSource(
    movieId: String,
    preferredQuality: String? = null,
    preferredAssetId: String? = null,
  ): MovieOrbitRepository.PlaybackSourceInfo =
    repository.resolvePlaybackSource(movieId, preferredQuality, preferredAssetId)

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

  companion object {
    fun resolveStartDestination(
      didOnboard: Boolean,
      isSignedIn: Boolean,
      channelState: PersonalChannelState,
      isOffline: Boolean,
      setupFlagSaved: Boolean,
    ): String {
      if (!didOnboard) {
        return com.example.ui.navigation.MovieOrbitRoutes.ONBOARDING_1
      }
      if (!isSignedIn) {
        return com.example.ui.navigation.MovieOrbitRoutes.TELEGRAM_SIGN_IN
      }
      if (channelState != PersonalChannelState.CONNECTED && !(isOffline && setupFlagSaved)) {
        return com.example.ui.navigation.MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP
      }
      return com.example.ui.navigation.MovieOrbitRoutes.HOME
    }
  }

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
