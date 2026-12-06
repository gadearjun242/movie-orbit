package com.example.ui.navigation

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object MovieOrbitRoutes {
  const val SPLASH = "splash"
  const val ONBOARDING_1 = "onboarding_1"
  const val ONBOARDING_2 = "onboarding_2"
  const val ONBOARDING_3 = "onboarding_3"
  const val TELEGRAM_SIGN_IN = "telegram_sign_in"
  const val TELEGRAM_CONNECTED = "telegram_connected"
  const val PERSONAL_CHANNEL_SETUP = "personal_channel_setup"
  const val SETUP_COMPLETE = "setup_complete"

  // Top-level bottom navigation tabs
  const val HOME = "home"
  const val MOVIES = "movies"
  const val SEARCH = "search"
  const val FAVORITES = "favorites"
  const val PROFILE = "profile"

  // Discovery, details & playback
  const val SEARCH_RESULTS = "search_results"
  const val SEARCH_FILTERS = "search_filters"
  const val MOVIE_DETAILS = "movie_details/{movieId}"
  const val MOVIE_PLAYER = "movie_player/{movieId}"

  // Library, account & settings
  const val WATCH_HISTORY = "watch_history"
  const val DOWNLOADS = "downloads"
  const val MY_PREFERENCES = "my_preferences"
  const val NOTIFICATIONS = "notifications"
  const val SETTINGS = "settings"
  const val TELEGRAM_ACCOUNT = "telegram_account"
  const val ABOUT_MOVIEORBIT = "about_movieorbit"
  const val HELP_SUPPORT = "help_support"

  val topLevelTabRoutes = setOf(HOME, MOVIES, SEARCH, FAVORITES, PROFILE)

  private fun encodeSegment(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

  fun movieDetails(movieId: String): String = "movie_details/${encodeSegment(movieId)}"
  fun moviePlayer(movieId: String): String = "movie_player/${encodeSegment(movieId)}"
}
