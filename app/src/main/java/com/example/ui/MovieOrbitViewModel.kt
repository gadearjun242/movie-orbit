package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.MovieOrbitRepository
import com.example.data.MovieOrbitSessionStore
import com.example.model.BackendConnectionConfig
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

class MovieOrbitViewModel(
  private val repository: MovieOrbitRepository,
  private val sessionStore: MovieOrbitSessionStore,
) : ViewModel() {

  val movies: StateFlow<List<Movie>> = repository.movies
  val favorites: StateFlow<List<Movie>> = repository.movies
    .map { list -> list.filter { it.isFavorite } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val watchHistory: StateFlow<List<WatchHistoryEntry>> = repository.watchHistory
  val notifications: StateFlow<List<NotificationItem>> = repository.notifications
  val hasUnreadNotifications: StateFlow<Boolean> = repository.notifications
    .map { list -> list.any { it.isUnread } }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  val userProfile: StateFlow<UserProfile> = repository.userProfile
  val personalChannel: StateFlow<PersonalChannelInfo> = repository.personalChannel
  val backendStatus: StateFlow<BackendConnectionConfig> = repository.backendStatus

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

  private val _searchFilterState = MutableStateFlow(SearchFilterState())
  val searchFilterState: StateFlow<SearchFilterState> = _searchFilterState.asStateFlow()

  val searchResults: StateFlow<List<Movie>> = combine(movies, _searchFilterState) { _, filter ->
    repository.filterMovies(filter)
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _isHomeLoading = MutableStateFlow(false)
  val isHomeLoading: StateFlow<Boolean> = _isHomeLoading.asStateFlow()

  private val _isOffline = MutableStateFlow(false)
  val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

  init {
    viewModelScope.launch {
      val savedUrl = sessionStore.apiBaseUrl.first()
      repository.checkBackendCapabilities(savedUrl)
    }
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
            "Backend unreachable at ${status.apiBaseUrl}. Configure server in Settings."
          } else {
            "Telegram backend credentials are not configured yet."
          }
        )
      } else {
        // Real /auth/telegram/start challenge-response integration is implemented in Phase 3/4.
        _telegramAuthState.value = TelegramAuthUiState.FAILED
        _snackbarMessages.tryEmit("Backend reachable. Complete Telegram auth endpoints in Phase 3.")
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
        _snackbarMessages.tryEmit("Configure MovieOrbit backend & Telegram credentials first.")
      } else {
        _snackbarMessages.tryEmit("MTProto personal channel challenge flow will execute in Phase 4.")
      }
    }
  }

  fun updateBackendUrl(newUrl: String) {
    viewModelScope.launch {
      val trimmed = newUrl.trim()
      if (trimmed.isEmpty()) {
        _snackbarMessages.tryEmit("Please enter a valid backend URL.")
        return@launch
      }
      sessionStore.updateApiBaseUrl(trimmed)
      val status = repository.checkBackendCapabilities(trimmed)
      _isOffline.value = false
      _snackbarMessages.tryEmit(
        if (status.isBackendReachable) {
          "Connected to MovieOrbit backend."
        } else {
          "Could not reach $trimmed"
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
      _isHomeLoading.value = false
    }
  }

  fun toggleFavorite(movieId: String) {
    repository.toggleFavorite(movieId)
  }

  fun saveUserPreferences(prefs: UserPreferences) {
    viewModelScope.launch {
      sessionStore.savePreferences(prefs)
      _snackbarMessages.tryEmit("Preferences saved.")
    }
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

  fun countMatchingMovies(draft: SearchFilterState): Int {
    return repository.filterMovies(draft).size
  }

  fun findMovieById(movieId: String): Movie? = repository.findMovieById(movieId)

  fun relatedMoviesFor(movie: Movie?): List<Movie> {
    if (movie == null) return emptyList()
    return movies.value.filter { candidate ->
      candidate.id != movie.id && candidate.genres.any { movie.genres.contains(it) }
    }
  }

  fun remindMeWhenAvailable(movieId: String) {
    val title = repository.findMovieById(movieId)?.title ?: "Movie"
    _snackbarMessages.tryEmit("Reminder noted for $title when available in your channel.")
  }

  fun requestDownload(movieId: String) {
    val title = repository.findMovieById(movieId)?.title ?: "Movie"
    _snackbarMessages.tryEmit("Offline download for $title will be queued once Telegram media is connected.")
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
