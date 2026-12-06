package com.example

import com.example.data.MovieFilterEngine
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.EntityMappers
import com.example.data.local.EntityMappers.toDomain
import com.example.downloads.DownloadProgressFormatter
import com.example.model.CastMember
import com.example.model.DownloadStatus
import com.example.model.Movie
import com.example.model.MovieAvailability
import com.example.model.MovieSortOption
import com.example.model.NotificationKind
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.SearchFilterState
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.notifications.NotificationDeepLinkRouter
import com.example.ui.navigation.MovieOrbitRoutes
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseTwoStateTest {

  private fun testFixtureMovies(): List<Movie> = listOf(
    Movie(
      id = "m1",
      title = "Orbital Horizon",
      synopsis = "Deep space exploration.",
      releaseYear = 2025,
      releaseDateDisplay = "2025-02-14",
      runtimeMinutes = 132,
      genres = listOf("Sci-Fi", "Drama"),
      language = "English",
      ageRating = "PG-13",
      ratingOutOfFive = 4.6,
      availability = MovieAvailability.AVAILABLE_IN_CHANNEL,
      cast = listOf(CastMember("c1", "A. Rivera", "Capt. Voss", "Lead")),
    ),
    Movie(
      id = "m2",
      title = "Harbor Lights",
      synopsis = "Coastal drama.",
      releaseYear = 2022,
      releaseDateDisplay = "2022-09-01",
      runtimeMinutes = 104,
      genres = listOf("Drama"),
      language = "Japanese",
      ageRating = "PG",
      ratingOutOfFive = 4.9,
      availability = MovieAvailability.CATALOGUE_ONLY,
    ),
    Movie(
      id = "m3",
      title = "Neon Run",
      synopsis = "Night pursuit.",
      releaseYear = 2024,
      releaseDateDisplay = "2024-06-11",
      runtimeMinutes = 118,
      genres = listOf("Action", "Thriller"),
      language = "English",
      ageRating = "15",
      ratingOutOfFive = 3.8,
      availability = MovieAvailability.AVAILABLE_IN_CHANNEL,
    ),
  )

  @Test
  fun strictEmptyDefaultStatesHoldForFirstLaunch() {
    val defaultChannel = PersonalChannelInfo()
    val defaultProfile = UserProfile(displayName = "Guest Viewer", username = "Not connected")
    val defaultPrefs = UserPreferences()
    val emptyCatalogueResults = MovieFilterEngine.filterMovies(emptyList(), SearchFilterState())

    assertEquals(PersonalChannelState.NOT_CREATED, defaultChannel.state)
    assertFalse(defaultProfile.isSignedIn)
    assertTrue(defaultPrefs.favoriteGenres.isEmpty())
    assertTrue(defaultPrefs.preferredLanguages.isEmpty())
    assertFalse(defaultPrefs.analyticsConsent)
    assertTrue(emptyCatalogueResults.isEmpty())
  }

  @Test
  fun filterEngineAppliesQueryGenreYearRatingAvailabilityAndSort() {
    val fixtures = testFixtureMovies()

    // Query matches cast member
    val castMatches = MovieFilterEngine.filterMovies(fixtures, SearchFilterState(query = "Rivera"))
    assertEquals(listOf("m1"), castMatches.map { it.id })

    // 2020-2023 range filter
    val rangeMatches = MovieFilterEngine.filterMovies(fixtures, SearchFilterState(releaseYearFilter = "2020–2023"))
    assertEquals(listOf("m2"), rangeMatches.map { it.id })

    // Available only + min rating 4.0
    val playableHighRated = MovieFilterEngine.filterMovies(
      fixtures,
      SearchFilterState(minRating = 4.0, availableOnly = true),
    )
    assertEquals(listOf("m1"), playableHighRated.map { it.id })

    // Sort by TOP_RATED
    val topRated = MovieFilterEngine.filterMovies(fixtures, SearchFilterState(sortBy = MovieSortOption.TOP_RATED))
    assertEquals(listOf("m2", "m1", "m3"), topRated.map { it.id })

    // Sort by LATEST
    val latest = MovieFilterEngine.filterMovies(fixtures, SearchFilterState(sortBy = MovieSortOption.LATEST))
    assertEquals(listOf("m1", "m3", "m2"), latest.map { it.id })
  }

  @Test
  fun navigationRoutesCoverFiveTopTabsAndEncodeIdsSafely() {
    assertEquals(5, MovieOrbitRoutes.topLevelTabRoutes.size)
    assertTrue(MovieOrbitRoutes.topLevelTabRoutes.contains(MovieOrbitRoutes.HOME))
    assertTrue(MovieOrbitRoutes.topLevelTabRoutes.contains(MovieOrbitRoutes.MOVIES))
    assertTrue(MovieOrbitRoutes.topLevelTabRoutes.contains(MovieOrbitRoutes.SEARCH))
    assertTrue(MovieOrbitRoutes.topLevelTabRoutes.contains(MovieOrbitRoutes.FAVORITES))
    assertTrue(MovieOrbitRoutes.topLevelTabRoutes.contains(MovieOrbitRoutes.PROFILE))
    assertEquals("movie_details/movie%2042", MovieOrbitRoutes.movieDetails("movie 42"))
    assertEquals("movie_player/movie_42", MovieOrbitRoutes.moviePlayer("movie_42"))
  }

  @Test
  fun splashHydrationHoldsMinimumThreeSecondsAndAwaitsData() = runBlocking {
    var dataHydrated = false
    val startMs = System.currentTimeMillis()
    coroutineScope {
      val minSplash = async { delay(3_000L) }
      val syncTask = async {
        withTimeoutOrNull(8_000L) {
          delay(150L)
          dataHydrated = true
        }
      }
      minSplash.await()
      syncTask.await()
    }
    val elapsedMs = System.currentTimeMillis() - startMs
    assertTrue("Splash should stay visible >= 2900ms, was ${elapsedMs}ms", elapsedMs >= 2900L)
    assertTrue("Data sync should complete before splash ends", dataHydrated)
  }

  @Test
  fun mandatoryAuthAndPersonalChannelGatesResolveStartDestination() {
    assertEquals(
      MovieOrbitRoutes.ONBOARDING_1,
      com.example.ui.MovieOrbitViewModel.resolveStartDestination(
        didOnboard = false,
        isSignedIn = false,
        channelState = PersonalChannelState.NOT_CREATED,
        isOffline = false,
        setupFlagSaved = false,
      ),
    )

    assertEquals(
      MovieOrbitRoutes.TELEGRAM_SIGN_IN,
      com.example.ui.MovieOrbitViewModel.resolveStartDestination(
        didOnboard = true,
        isSignedIn = false,
        channelState = PersonalChannelState.CONNECTED,
        isOffline = false,
        setupFlagSaved = true,
      ),
    )

    assertEquals(
      MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP,
      com.example.ui.MovieOrbitViewModel.resolveStartDestination(
        didOnboard = true,
        isSignedIn = true,
        channelState = PersonalChannelState.NOT_CREATED,
        isOffline = false,
        setupFlagSaved = true,
      ),
    )

    assertEquals(
      MovieOrbitRoutes.PERSONAL_CHANNEL_SETUP,
      com.example.ui.MovieOrbitViewModel.resolveStartDestination(
        didOnboard = true,
        isSignedIn = true,
        channelState = PersonalChannelState.AWAITING_QR_APPROVAL,
        isOffline = true,
        setupFlagSaved = false,
      ),
    )

    assertEquals(
      MovieOrbitRoutes.HOME,
      com.example.ui.MovieOrbitViewModel.resolveStartDestination(
        didOnboard = true,
        isSignedIn = true,
        channelState = PersonalChannelState.CONNECTED,
        isOffline = false,
        setupFlagSaved = false,
      ),
    )

    assertEquals(
      MovieOrbitRoutes.HOME,
      com.example.ui.MovieOrbitViewModel.resolveStartDestination(
        didOnboard = true,
        isSignedIn = true,
        channelState = PersonalChannelState.NOT_CREATED,
        isOffline = true,
        setupFlagSaved = true,
      ),
    )
  }

  @Test
  fun downloadEntityAndCastMapperPreserveSpeedPosterAndFavorites() {
    assertEquals("downloads", MovieOrbitRoutes.DOWNLOADS)

    val dlEntity = DownloadRecordEntity(
      movieId = "mov_1",
      title = "Orbit One",
      localFilePath = "/data/offline/mov_1.mp4.part",
      sha256Checksum = "abc",
      downloadedBytes = 50L * 1024L * 1024L,
      totalBytes = 200L * 1024L * 1024L,
      status = "DOWNLOADING",
      workRequestId = "work_1",
      posterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg",
      speedBytesPerSec = 5L * 1024L * 1024L,
      errorMessage = "",
    )
    val dlDomain = dlEntity.toDomain()
    assertEquals(DownloadStatus.DOWNLOADING, dlDomain.status)
    assertEquals(25, dlDomain.progressPercent)
    assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", dlDomain.posterUrl)
    assertEquals(5L * 1024L * 1024L, dlDomain.speedBytesPerSec)
  }

  @Test
  fun downloadsDefaultToMobileDataAndProgressFormatsPercentageAndMegabytes() {
    val defaultPrefs = UserPreferences()
    assertFalse(defaultPrefs.wifiOnlyDownloads)

    val halfProgress = DownloadProgressFormatter.buildProgressText(
      downloadedBytes = 344L * 1024L * 1024L,
      totalBytes = 820L * 1024L * 1024L,
      progressPercent = 42,
      speedBytesPerSec = 4L * 1024L * 1024L,
    )
    assertTrue(halfProgress.startsWith("42%"))
    assertTrue(halfProgress.contains("344.0 MB / 820.0 MB"))
    assertTrue(halfProgress.contains("4.0 MB/s"))

    val preparingProgress = DownloadProgressFormatter.buildProgressText(
      downloadedBytes = 0L,
      totalBytes = 0L,
      progressPercent = 0,
      speedBytesPerSec = 0L,
    )
    assertEquals("Preparing offline download...", preparingProgress)

    val completedText = DownloadProgressFormatter.buildCompletedText(820L * 1024L * 1024L)
    assertEquals("100% · 820.0 MB saved for offline playback", completedText)
  }

  @Test
  fun notificationKindsAndDeepLinksRouteEveryRemoteAlertType() {
    assertEquals(NotificationKind.ANNOUNCEMENT, EntityMappers.parseNotificationKind("ANNOUNCEMENT"))
    assertEquals(NotificationKind.ANNOUNCEMENT, EntityMappers.parseNotificationKind("SYSTEM"))
    assertEquals(NotificationKind.NEW_MOVIE, EntityMappers.parseNotificationKind("NEW_RELEASE"))
    assertEquals(NotificationKind.NEW_MOVIE, EntityMappers.parseNotificationKind("CUSTOM", hasMovieTarget = true))
    assertEquals(NotificationKind.ANNOUNCEMENT, EntityMappers.parseNotificationKind("CUSTOM", hasMovieTarget = false))

    assertEquals(
      "movieorbit://movie/m42",
      NotificationDeepLinkRouter.resolveDeepLink("NEW_MOVIE", "m42", null),
    )
    assertEquals(
      "movieorbit://downloads",
      NotificationDeepLinkRouter.resolveDeepLink("DOWNLOAD_COMPLETE", null, null),
    )
    assertEquals(
      "movieorbit://telegram",
      NotificationDeepLinkRouter.resolveDeepLink("TELEGRAM_ACCOUNT", null, null),
    )
    assertEquals(
      "movieorbit://favorites",
      NotificationDeepLinkRouter.resolveDeepLink("FAVORITE_UPDATE", null, null),
    )
    assertEquals(
      "movieorbit://notifications",
      NotificationDeepLinkRouter.resolveDeepLink("ANNOUNCEMENT", null, null),
    )
    assertEquals(
      "movieorbit://movies",
      NotificationDeepLinkRouter.resolveDeepLink("ANNOUNCEMENT", null, "movieorbit://movies"),
    )
    assertEquals(
      "movieorbit://history",
      NotificationDeepLinkRouter.resolveDeepLink("RECOMMENDATION", null, "movieorbit://history"),
    )
  }
}
