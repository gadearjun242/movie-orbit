package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.BottomNavTab
import com.example.ui.components.MovieOrbitBottomBar
import com.example.ui.navigation.MovieOrbitRoutes
import com.example.ui.screens.auth.PersonalChannelSetupScreen
import com.example.ui.screens.auth.SetupCompleteScreen
import com.example.ui.screens.auth.TelegramConnectedScreen
import com.example.ui.screens.auth.TelegramSignInScreen
import com.example.ui.screens.details.MovieDetailsScreen
import com.example.ui.screens.discovery.HomeScreen
import com.example.ui.screens.discovery.MoviesBrowseScreen
import com.example.ui.screens.discovery.SearchFiltersScreen
import com.example.ui.screens.discovery.SearchResultsScreen
import com.example.ui.screens.discovery.SearchScreen
import com.example.ui.screens.library.DownloadsScreen
import com.example.ui.screens.library.FavoritesScreen
import com.example.ui.screens.library.MyPreferencesScreen
import com.example.ui.screens.library.ProfileScreen
import com.example.ui.screens.library.WatchHistoryScreen
import com.example.ui.screens.onboarding.OnboardingFlowScreen
import com.example.ui.screens.onboarding.SplashScreen
import com.example.ui.screens.player.MoviePlayerScreen
import com.example.ui.screens.settings.AboutMovieOrbitScreen
import com.example.ui.screens.settings.HelpSupportScreen
import com.example.ui.screens.settings.NotificationsScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.TelegramAccountScreen
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoTextPrimary
import kotlinx.coroutines.launch

@Composable
fun MovieOrbitApp(
  viewModel: MovieOrbitViewModel,
  pendingDeepLinkUri: Uri? = null,
  onDeepLinkConsumed: () -> Unit = {},
) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val lifecycleOwner = LocalLifecycleOwner.current

  val movies by viewModel.movies.collectAsStateWithLifecycle()
  val recommendedMovies by viewModel.recommendedMovies.collectAsStateWithLifecycle()
  val favorites by viewModel.favorites.collectAsStateWithLifecycle()
  val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
  val downloads by viewModel.downloads.collectAsStateWithLifecycle()
  val activeAds by viewModel.activeAds.collectAsStateWithLifecycle()
  val activePairingNonce by viewModel.activePairingNonce.collectAsStateWithLifecycle()
  val notifications by viewModel.notifications.collectAsStateWithLifecycle()
  val hasUnreadNotifications by viewModel.hasUnreadNotifications.collectAsStateWithLifecycle()
  val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
  val personalChannel by viewModel.personalChannel.collectAsStateWithLifecycle()
  val backendStatus by viewModel.backendStatus.collectAsStateWithLifecycle()
  val tdlibAuthStage by viewModel.tdlibAuthStage.collectAsStateWithLifecycle()
  val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
  val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
  val telegramAuthState by viewModel.telegramAuthState.collectAsStateWithLifecycle()
  val authWaitingMessage by viewModel.authWaitingMessage.collectAsStateWithLifecycle()
  val isPhoneAuthInProgress by viewModel.isPhoneAuthInProgress.collectAsStateWithLifecycle()
  val searchFilterState by viewModel.searchFilterState.collectAsStateWithLifecycle()
  val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
  val isHomeLoading by viewModel.isHomeLoading.collectAsStateWithLifecycle()
  val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
  val isSearchingRemote by viewModel.isSearchingRemote.collectAsStateWithLifecycle()
  val isOffline by viewModel.isOffline.collectAsStateWithLifecycle()
  val isSettingUpChannel by viewModel.isSettingUpChannel.collectAsStateWithLifecycle()
  val channelSetupError by viewModel.channelSetupError.collectAsStateWithLifecycle()
  val notificationPermissionRequested by viewModel.notificationPermissionRequested.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val uriHandler = LocalUriHandler.current

  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    viewModel.onNotificationPermissionResult(granted)
  }

  LaunchedEffect(currentRoute, notificationPermissionRequested) {
    if (currentRoute == MovieOrbitRoutes.HOME &&
      notificationPermissionRequested == false &&
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    ) {
      val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
      if (granted) {
        viewModel.onNotificationPermissionResult(true)
      } else {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    }
  }

  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.onAppResumed()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(observer)
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.snackbarMessages.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.pendingExternalUri.collect { extUrl ->
      runCatching { uriHandler.openUri(extUrl) }
    }
  }

  LaunchedEffect(viewModel) {
    viewModel.authCompletedEvent.collect {
      if (navController.currentBackStackEntry?.destination?.route != MovieOrbitRoutes.TELEGRAM_CONNECTED) {
        navController.navigate(MovieOrbitRoutes.TELEGRAM_CONNECTED) {
          popUpTo(MovieOrbitRoutes.TELEGRAM_SIGN_IN) { inclusive = true }
        }
      }
    }
  }

  LaunchedEffect(pendingDeepLinkUri) {
    val uri = pendingDeepLinkUri ?: return@LaunchedEffect
    val host = uri.host.orEmpty()
    val segments = uri.pathSegments
    when (host) {
      "auth" -> {
        if (uri.path?.startsWith("/telegram/callback") == true) {
          val params = uri.queryParameterNames.associateWith { key -> uri.getQueryParameter(key).orEmpty() }
          viewModel.handleTelegramAuthCallback(params) {
            navController.navigate(MovieOrbitRoutes.TELEGRAM_CONNECTED) {
              popUpTo(MovieOrbitRoutes.TELEGRAM_SIGN_IN) { inclusive = true }
            }
          }
        }
      }
      "movie", "movies", "notifications", "telegram", "history", "downloads", "favorites", "home" -> {
        if (!viewModel.canAccessProtectedAppContent()) {
          val gateRoute = if (!userProfile.isSignedIn) {
            MovieOrbitRoutes.TELEGRAM_SIGN_IN
          } else {
            MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP
          }
          navController.navigate(gateRoute) {
            launchSingleTop = true
          }
        } else {
          when (host) {
            "movie" -> {
              val id = segments.firstOrNull()?.takeIf { it.isNotBlank() && it.length <= 64 }
              if (id != null) {
                navController.navigate(MovieOrbitRoutes.movieDetails(id))
              }
            }
            "movies" -> navController.navigate(MovieOrbitRoutes.MOVIES) {
              popUpTo(MovieOrbitRoutes.HOME) { saveState = true }
              launchSingleTop = true
              restoreState = true
            }
            "notifications" -> navController.navigate(MovieOrbitRoutes.NOTIFICATIONS)
            "telegram" -> navController.navigate(MovieOrbitRoutes.TELEGRAM_ACCOUNT)
            "history" -> navController.navigate(MovieOrbitRoutes.WATCH_HISTORY)
            "downloads" -> navController.navigate(MovieOrbitRoutes.DOWNLOADS)
            "favorites" -> navController.navigate(MovieOrbitRoutes.FAVORITES)
            "home" -> navController.navigate(MovieOrbitRoutes.HOME)
          }
        }
      }
    }
    onDeepLinkConsumed()
  }

  val showBottomBar = currentRoute in MovieOrbitRoutes.topLevelTabRoutes
  val selectedTab = when (currentRoute) {
    MovieOrbitRoutes.MOVIES -> BottomNavTab.MOVIES
    MovieOrbitRoutes.SEARCH -> BottomNavTab.SEARCH
    MovieOrbitRoutes.FAVORITES -> BottomNavTab.FAVORITES
    MovieOrbitRoutes.PROFILE -> BottomNavTab.PROFILE
    else -> BottomNavTab.HOME
  }

  fun navigateTopTab(tab: BottomNavTab) {
    val target = when (tab) {
      BottomNavTab.HOME -> MovieOrbitRoutes.HOME
      BottomNavTab.MOVIES -> MovieOrbitRoutes.MOVIES
      BottomNavTab.SEARCH -> MovieOrbitRoutes.SEARCH
      BottomNavTab.FAVORITES -> MovieOrbitRoutes.FAVORITES
      BottomNavTab.PROFILE -> MovieOrbitRoutes.PROFILE
    }
    if (currentRoute == target) return
    navController.navigate(target) {
      popUpTo(MovieOrbitRoutes.HOME) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  fun navigateSignOutToLogin() {
    viewModel.signOut()
    navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN) {
      popUpTo(0) { inclusive = true }
    }
  }

  Scaffold(
    containerColor = MoBackground,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { data ->
        Snackbar(
          snackbarData = data,
          containerColor = MoSurfaceRaised,
          contentColor = MoTextPrimary,
          actionColor = MoOrangePrimary,
        )
      }
    },
    bottomBar = {
      if (showBottomBar) {
        MovieOrbitBottomBar(
          selectedTab = selectedTab,
          onTabSelected = ::navigateTopTab,
        )
      }
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      NavHost(
        navController = navController,
        startDestination = MovieOrbitRoutes.SPLASH,
      ) {
        composable(MovieOrbitRoutes.SPLASH) {
          SplashScreen(
            awaitStartupHydration = { viewModel.awaitStartupHydration() },
            onFinished = {
              scope.launch {
                val target = viewModel.resolveStartRouteAfterSplash()
                navController.navigate(target) {
                  popUpTo(MovieOrbitRoutes.SPLASH) { inclusive = true }
                }
              }
            },
          )
        }

        composable(MovieOrbitRoutes.ONBOARDING_1) {
          OnboardingFlowScreen(
            initialPage = 0,
            onSkip = {
              viewModel.completeOnboarding()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN)
            },
            onConnectTelegram = {
              viewModel.completeOnboarding()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN)
            },
          )
        }

        composable(MovieOrbitRoutes.ONBOARDING_2) {
          OnboardingFlowScreen(
            initialPage = 1,
            onSkip = {
              viewModel.completeOnboarding()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN)
            },
            onConnectTelegram = {
              viewModel.completeOnboarding()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN)
            },
          )
        }

        composable(MovieOrbitRoutes.ONBOARDING_3) {
          OnboardingFlowScreen(
            initialPage = 2,
            onSkip = {
              viewModel.completeOnboarding()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN)
            },
            onConnectTelegram = {
              viewModel.completeOnboarding()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN)
            },
          )
        }

        composable(MovieOrbitRoutes.TELEGRAM_SIGN_IN) {
          TelegramSignInScreen(
            authState = telegramAuthState,
            backendStatus = backendStatus,
            waitingMessage = authWaitingMessage,
            tdlibStage = tdlibAuthStage,
            isPhoneAuthInProgress = isPhoneAuthInProgress,
            onBackClick = {
              if (!navController.popBackStack()) {
                navController.navigate(MovieOrbitRoutes.ONBOARDING_3)
              }
            },
            onCheckTelegramLoginNow = viewModel::checkTelegramLoginNow,
            onCancelTelegramSignIn = viewModel::cancelTelegramSignIn,
            onStartPhoneCodeSignIn = viewModel::startPhoneCodeSignIn,
            onRequestQrAuth = viewModel::startTdlibQrAuth,
            onOpenTelegramLink = { link -> runCatching { uriHandler.openUri(link) } },
            onSubmitPhone = viewModel::submitTdlibPhone,
            onSubmitCode = viewModel::submitTdlibCode,
            onSubmitPassword = viewModel::submitTdlibPassword,
            onContinueWhenReady = viewModel::advanceOrRetryTelegramReady,
            onOpenPrivacy = { navController.navigate(MovieOrbitRoutes.ABOUT_MOVIEORBIT) },
            onOpenTerms = { navController.navigate(MovieOrbitRoutes.ABOUT_MOVIEORBIT) },
          )
        }

        composable(MovieOrbitRoutes.TELEGRAM_CONNECTED) {
          TelegramConnectedScreen(
            profile = userProfile,
            onContinue = {
              if (viewModel.canAccessProtectedAppContent()) {
                viewModel.markChannelSetupCompleted()
                navController.navigate(MovieOrbitRoutes.HOME) {
                  popUpTo(0) { inclusive = true }
                }
              } else {
                navController.navigate(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP)
              }
            },
            onSignOut = ::navigateSignOutToLogin,
          )
        }

        composable(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP) {
          PersonalChannelSetupScreen(
            channelInfo = personalChannel,
            backendStatus = backendStatus,
            pairingNonce = activePairingNonce,
            tdlibStage = tdlibAuthStage,
            isSettingUpAutomatically = isSettingUpChannel,
            autoSetupError = channelSetupError,
            onBackClick = {
              if (!navController.popBackStack()) {
                navController.navigate(MovieOrbitRoutes.TELEGRAM_CONNECTED)
              }
            },
            onConnectTelegramClick = {
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN) {
                launchSingleTop = true
              }
            },
            onCreatePersonalChannel = { consentAccepted ->
              viewModel.requestPersonalChannelCreation(consentAccepted)
            },
            onOpenTelegramLink = { link -> runCatching { uriHandler.openUri(link) } },
            onVerifyPairing = { channelId ->
              viewModel.verifyPersonalChannelPairing(channelId) {
                navController.navigate(MovieOrbitRoutes.SETUP_COMPLETE) {
                  popUpTo(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP) { inclusive = true }
                }
              }
            },
            onCheckChannelStatus = viewModel::refreshPersonalChannelStatus,
            onChannelConnected = {
              navController.navigate(MovieOrbitRoutes.SETUP_COMPLETE) {
                popUpTo(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP) { inclusive = true }
              }
            },
            onAutoCreateChannelViaTdlib = {
              viewModel.createAndPairChannelViaTdlib {
                navController.navigate(MovieOrbitRoutes.SETUP_COMPLETE) {
                  popUpTo(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP) { inclusive = true }
                }
              }
            },
          )
        }

        composable(MovieOrbitRoutes.SETUP_COMPLETE) {
          LaunchedEffect(Unit) {
            viewModel.markChannelSetupCompleted()
            viewModel.refreshLibrary(showFeedback = false)
          }
          SetupCompleteScreen(
            onExploreMovies = {
              if (viewModel.canAccessProtectedAppContent()) {
                viewModel.markChannelSetupCompleted()
                navController.navigate(MovieOrbitRoutes.HOME) {
                  popUpTo(0) { inclusive = true }
                }
              } else {
                navController.navigate(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP) {
                  popUpTo(MovieOrbitRoutes.SETUP_COMPLETE) { inclusive = true }
                }
              }
            },
          )
        }

        composable(MovieOrbitRoutes.HOME) {
          val homeBanner = activeAds.firstOrNull { it.placement == "BANNER_HOME" }
          val activeDlCount = remember(downloads) {
            downloads.count {
              it.status == com.example.model.DownloadStatus.DOWNLOADING ||
                it.status == com.example.model.DownloadStatus.QUEUED
            }
          }
          HomeScreen(
            movies = movies,
            recommendedMovies = recommendedMovies,
            bannerAd = homeBanner,
            onAdImpression = { ad -> viewModel.recordAdEvent(ad.id, "IMPRESSION", "", "", 0) },
            onAdClick = { ad -> viewModel.recordAdEvent(ad.id, "CLICK", "", "", 0) },
            isLoading = isHomeLoading,
            isRefreshing = isRefreshing,
            isOffline = isOffline,
            backendStatus = backendStatus,
            activeDownloadsCount = activeDlCount,
            onDownloadsClick = { navController.navigate(MovieOrbitRoutes.DOWNLOADS) },
            onRefresh = { viewModel.refreshLibrary(showFeedback = true) },
            onSearchClick = { navigateTopTab(BottomNavTab.SEARCH) },
            onMovieClick = { id -> navController.navigate(MovieOrbitRoutes.movieDetails(id)) },
            onWatchMovieClick = { id -> navController.navigate(MovieOrbitRoutes.moviePlayer(id)) },
            onFavoriteToggle = viewModel::toggleFavorite,
            onSeeAllMoviesClick = { navigateTopTab(BottomNavTab.MOVIES) },
            onOpenSettingsClick = { navController.navigate(MovieOrbitRoutes.SETTINGS) },
            onOpenFavoritesClick = { navigateTopTab(BottomNavTab.FAVORITES) },
            onRetryConnection = viewModel::retryConnection,
          )
        }

        composable(MovieOrbitRoutes.MOVIES) {
          MoviesBrowseScreen(
            allMovies = movies,
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshLibrary(showFeedback = true) },
            onSearchClick = { navigateTopTab(BottomNavTab.SEARCH) },
            onMovieClick = { id -> navController.navigate(MovieOrbitRoutes.movieDetails(id)) },
            onFavoriteToggle = viewModel::toggleFavorite,
            onOpenSearchFilters = { navController.navigate(MovieOrbitRoutes.SEARCH_FILTERS) },
          )
        }

        composable(MovieOrbitRoutes.SEARCH) {
          SearchScreen(
            query = searchFilterState.query,
            recentSearches = recentSearches,
            popularMovies = movies,
            liveResults = searchResults,
            isSearchingRemote = isSearchingRemote,
            onQueryChange = viewModel::updateSearchQuery,
            onSubmitSearch = { submitted ->
              viewModel.submitSearch(submitted)
              navController.navigate(MovieOrbitRoutes.SEARCH_RESULTS)
            },
            onRemoveRecentSearch = viewModel::removeRecentSearch,
            onClearRecentSearches = viewModel::clearRecentSearches,
            onMovieClick = { id -> navController.navigate(MovieOrbitRoutes.movieDetails(id)) },
            onFavoriteToggle = viewModel::toggleFavorite,
            onOpenAllResults = { navController.navigate(MovieOrbitRoutes.SEARCH_RESULTS) },
          )
        }

        composable(MovieOrbitRoutes.SEARCH_RESULTS) {
          SearchResultsScreen(
            filterState = searchFilterState,
            results = searchResults,
            isSearchingRemote = isSearchingRemote,
            onBackClick = { navController.popBackStack() },
            onQueryChange = viewModel::updateSearchQuery,
            onSubmitSearch = viewModel::submitSearch,
            onOpenFilters = { navController.navigate(MovieOrbitRoutes.SEARCH_FILTERS) },
            onCycleSort = viewModel::cycleSearchSort,
            onMovieClick = { id -> navController.navigate(MovieOrbitRoutes.movieDetails(id)) },
            onFavoriteToggle = viewModel::toggleFavorite,
          )
        }

        composable(MovieOrbitRoutes.SEARCH_FILTERS) {
          SearchFiltersScreen(
            currentFilter = searchFilterState,
            matchingCountProvider = viewModel::countMatchingMovies,
            onBackClick = { navController.popBackStack() },
            onApplyFilters = { applied ->
              viewModel.applySearchFilters(applied)
              navController.navigate(MovieOrbitRoutes.SEARCH_RESULTS) {
                popUpTo(MovieOrbitRoutes.SEARCH_FILTERS) { inclusive = true }
              }
            },
          )
        }

        composable(
          route = MovieOrbitRoutes.MOVIE_DETAILS,
          arguments = listOf(navArgument("movieId") { type = NavType.StringType }),
        ) { entry ->
          val movieId = entry.arguments?.getString("movieId").orEmpty()
          LaunchedEffect(movieId) {
            viewModel.refreshMovieDetails(movieId)
          }
          val movie = remember(movies, movieId) { movies.firstOrNull { it.id == movieId } }
          val relatedMovies = remember(movies, movie) {
            if (movie == null) emptyList()
            else movies.filter { candidate ->
              candidate.id != movie.id && candidate.genres.any { movie.genres.contains(it) }
            }
          }
          val downloadRec = remember(downloads, movieId) { downloads.firstOrNull { it.movieId == movieId } }
          val detailsBanner = activeAds.firstOrNull { it.placement == "BANNER_DETAILS" }
          MovieDetailsScreen(
            movie = movie,
            relatedMovies = relatedMovies,
            downloadRecord = downloadRec,
            bannerAd = detailsBanner,
            onAdImpression = { ad -> viewModel.recordAdEvent(ad.id, "IMPRESSION", movieId, "", 0) },
            onAdClick = { ad -> viewModel.recordAdEvent(ad.id, "CLICK", movieId, "", 0) },
            onBackClick = { navController.popBackStack() },
            onPlayClick = { id -> navController.navigate(MovieOrbitRoutes.moviePlayer(id)) },
            onDownloadClick = viewModel::requestDownload,
            onPauseDownloadClick = viewModel::pauseDownload,
            onCancelDownloadClick = viewModel::cancelOrRemoveDownload,
            onOpenDownloadsClick = { navController.navigate(MovieOrbitRoutes.DOWNLOADS) },
            onFavoriteToggle = viewModel::toggleFavorite,
            onRemindMeClick = viewModel::remindMeWhenAvailable,
            onRelatedMovieClick = { relatedId ->
              navController.navigate(MovieOrbitRoutes.movieDetails(relatedId))
            },
          )
        }

        composable(
          route = MovieOrbitRoutes.MOVIE_PLAYER,
          arguments = listOf(navArgument("movieId") { type = NavType.StringType }),
        ) { entry ->
          val movieId = entry.arguments?.getString("movieId").orEmpty()
          val movie = remember(movies, movieId) { movies.firstOrNull { it.id == movieId } }
          MoviePlayerScreen(
            movie = movie,
            activeAds = activeAds,
            resolveSource = viewModel::resolvePlaybackSource,
            loadInitialProgressMs = viewModel::loadInitialProgressMs,
            loadAdSessionState = viewModel::loadAdSessionState,
            saveAdSessionState = viewModel::saveAdSessionState,
            onSaveProgress = viewModel::saveWatchProgress,
            onAnalyticsEvent = viewModel::recordAnalyticsEvent,
            onAdEvent = viewModel::recordAdEvent,
            onSetupDirectStreamingClick = {
              navController.navigate(MovieOrbitRoutes.TELEGRAM_ACCOUNT) {
                launchSingleTop = true
              }
            },
            onSetupPersonalChannelClick = {
              navController.navigate(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP) {
                launchSingleTop = true
              }
            },
            onClose = { navController.popBackStack() },
          )
        }

        composable(MovieOrbitRoutes.FAVORITES) {
          FavoritesScreen(
            favorites = favorites,
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshLibrary(showFeedback = true) },
            onSearchClick = { navigateTopTab(BottomNavTab.SEARCH) },
            onMovieClick = { id -> navController.navigate(MovieOrbitRoutes.movieDetails(id)) },
            onFavoriteToggle = viewModel::toggleFavorite,
            onDiscoverMoviesClick = { navigateTopTab(BottomNavTab.MOVIES) },
          )
        }

        composable(MovieOrbitRoutes.PROFILE) {
          val activeDlCount = remember(downloads) {
            downloads.count { it.status == com.example.model.DownloadStatus.DOWNLOADING || it.status == com.example.model.DownloadStatus.QUEUED }
          }
          ProfileScreen(
            profile = userProfile,
            channelInfo = personalChannel,
            hasUnreadNotifications = hasUnreadNotifications,
            activeDownloadsCount = activeDlCount,
            isRefreshing = isRefreshing,
            onRefresh = { viewModel.refreshLibrary(showFeedback = true) },
            onSearchClick = { navigateTopTab(BottomNavTab.SEARCH) },
            onTelegramAccountClick = { navController.navigate(MovieOrbitRoutes.TELEGRAM_ACCOUNT) },
            onDownloadsClick = { navController.navigate(MovieOrbitRoutes.DOWNLOADS) },
            onWatchHistoryClick = { navController.navigate(MovieOrbitRoutes.WATCH_HISTORY) },
            onPreferencesClick = { navController.navigate(MovieOrbitRoutes.MY_PREFERENCES) },
            onNotificationsClick = { navController.navigate(MovieOrbitRoutes.NOTIFICATIONS) },
            onSettingsClick = { navController.navigate(MovieOrbitRoutes.SETTINGS) },
            onHelpSupportClick = { navController.navigate(MovieOrbitRoutes.HELP_SUPPORT) },
            onAboutClick = { navController.navigate(MovieOrbitRoutes.ABOUT_MOVIEORBIT) },
            onSignInClick = {
              viewModel.resetTelegramAuthState()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN)
            },
            onConfirmSignOut = ::navigateSignOutToLogin,
          )
        }

        composable(MovieOrbitRoutes.DOWNLOADS) {
          DownloadsScreen(
            downloads = downloads,
            wifiOnlyDownloads = userPreferences.wifiOnlyDownloads,
            onToggleWifiOnly = { enabled ->
              viewModel.saveUserPreferences(userPreferences.copy(wifiOnlyDownloads = enabled))
            },
            onBackClick = { navController.popBackStack() },
            onMovieClick = { id -> navController.navigate(MovieOrbitRoutes.movieDetails(id)) },
            onPlayClick = { id -> navController.navigate(MovieOrbitRoutes.moviePlayer(id)) },
            onPauseClick = viewModel::pauseDownload,
            onResumeClick = viewModel::requestDownload,
            onCancelOrDeleteClick = viewModel::cancelOrRemoveDownload,
            onDiscoverClick = { navigateTopTab(BottomNavTab.MOVIES) },
          )
        }

        composable(MovieOrbitRoutes.WATCH_HISTORY) {
          WatchHistoryScreen(
            history = watchHistory,
            downloads = downloads,
            onBackClick = { navController.popBackStack() },
            onMovieClick = { id -> navController.navigate(MovieOrbitRoutes.movieDetails(id)) },
            onResumeClick = { id -> navController.navigate(MovieOrbitRoutes.moviePlayer(id)) },
            onCancelDownload = viewModel::cancelOrRemoveDownload,
            onClearHistory = viewModel::clearWatchHistory,
            onDiscoverClick = { navigateTopTab(BottomNavTab.MOVIES) },
          )
        }

        composable(MovieOrbitRoutes.MY_PREFERENCES) {
          MyPreferencesScreen(
            initialPreferences = userPreferences,
            onBackClick = { navController.popBackStack() },
            onSavePreferences = { updated ->
              viewModel.saveUserPreferences(updated)
              navController.popBackStack()
            },
          )
        }

        composable(MovieOrbitRoutes.NOTIFICATIONS) {
          NotificationsScreen(
            notifications = notifications,
            onBackClick = { navController.popBackStack() },
            onMarkAllRead = viewModel::markAllNotificationsRead,
            onNotificationClick = { item ->
              viewModel.markNotificationRead(item.id)
              val movieId = item.targetMovieId
              val route = item.targetRoute.orEmpty()
              when {
                !movieId.isNullOrBlank() -> navController.navigate(MovieOrbitRoutes.movieDetails(movieId))
                route == "movieorbit://movies" -> navigateTopTab(BottomNavTab.MOVIES)
                route == "movieorbit://history" -> navController.navigate(MovieOrbitRoutes.WATCH_HISTORY)
                route == "movieorbit://downloads" || item.kind == com.example.model.NotificationKind.DOWNLOAD_COMPLETE ->
                  navController.navigate(MovieOrbitRoutes.DOWNLOADS)
                route == "movieorbit://telegram" || item.kind == com.example.model.NotificationKind.TELEGRAM_ACCOUNT ->
                  navController.navigate(MovieOrbitRoutes.TELEGRAM_ACCOUNT)
                route == "movieorbit://favorites" || item.kind == com.example.model.NotificationKind.FAVORITE_UPDATE ->
                  navigateTopTab(BottomNavTab.FAVORITES)
                route == "movieorbit://home" -> navigateTopTab(BottomNavTab.HOME)
              }
            },
          )
        }

        composable(MovieOrbitRoutes.SETTINGS) {
          SettingsScreen(
            preferences = userPreferences,
            profile = userProfile,
            backendStatus = backendStatus,
            onBackClick = { navController.popBackStack() },
            onUpdatePreferences = viewModel::saveUserPreferences,
            onUpdateBackendUrl = viewModel::updateBackendUrl,
            onTelegramAccountClick = { navController.navigate(MovieOrbitRoutes.TELEGRAM_ACCOUNT) },
            onHelpSupportClick = { navController.navigate(MovieOrbitRoutes.HELP_SUPPORT) },
            onAboutClick = { navController.navigate(MovieOrbitRoutes.ABOUT_MOVIEORBIT) },
          )
        }

        composable(MovieOrbitRoutes.TELEGRAM_ACCOUNT) {
          TelegramAccountScreen(
            profile = userProfile,
            channelInfo = personalChannel,
            tdlibStage = tdlibAuthStage,
            onBackClick = { navController.popBackStack() },
            onSetupOrReconnectChannel = { navController.navigate(MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP) },
            onDisconnectChannel = viewModel::disconnectPersonalChannel,
            onSignOut = ::navigateSignOutToLogin,
            onDeleteAccount = {
              viewModel.deleteAccount()
              navController.navigate(MovieOrbitRoutes.TELEGRAM_SIGN_IN) {
                popUpTo(0) { inclusive = true }
              }
            },
            onInitializeTdlib = viewModel::initializeTdlibDeviceSession,
            onRequestTdlibQr = viewModel::startTdlibQrAuth,
            onOpenTelegramLink = { link -> runCatching { uriHandler.openUri(link) } },
            onSubmitTdlibPhone = viewModel::submitTdlibPhone,
            onSubmitTdlibCode = viewModel::submitTdlibCode,
            onSubmitTdlibPassword = viewModel::submitTdlibPassword,
            onAutoCreateChannelViaTdlib = { viewModel.createAndPairChannelViaTdlib() },
          )
        }

        composable(MovieOrbitRoutes.ABOUT_MOVIEORBIT) {
          AboutMovieOrbitScreen(
            onBackClick = { navController.popBackStack() },
            onOpenHelp = { navController.navigate(MovieOrbitRoutes.HELP_SUPPORT) },
          )
        }

        composable(MovieOrbitRoutes.HELP_SUPPORT) {
          HelpSupportScreen(
            onBackClick = { navController.popBackStack() },
            onReturnHome = {
              val target = if (viewModel.canAccessProtectedAppContent()) {
                MovieOrbitRoutes.HOME
              } else if (userProfile.isSignedIn) {
                MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP
              } else {
                MovieOrbitRoutes.TELEGRAM_SIGN_IN
              }
              navController.navigate(target) {
                popUpTo(target) { inclusive = true }
              }
            },
          )
        }
      }
    }
  }
}
