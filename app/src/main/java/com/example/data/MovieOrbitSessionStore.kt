package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appPreferencesDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "movieorbit_app_prefs")

class MovieOrbitSessionStore(private val context: Context) {

  companion object {
    private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    private val KEY_SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
    private val KEY_PERSONAL_CHANNEL_STATE = stringPreferencesKey("personal_channel_state")
    private val KEY_PERSONAL_CHANNEL_TITLE = stringPreferencesKey("personal_channel_title")
    private val KEY_PERSONAL_CHANNEL_BOT = stringPreferencesKey("personal_channel_bot")
    private val KEY_API_BASE_URL = stringPreferencesKey("api_base_url")
    private val KEY_FAV_GENRES = stringSetPreferencesKey("pref_favorite_genres")
    private val KEY_PREF_LANGUAGES = stringSetPreferencesKey("pref_languages")
    private val KEY_RECENT_SEARCHES = stringSetPreferencesKey("recent_searches")
    private val KEY_WIFI_ONLY = booleanPreferencesKey("pref_wifi_only")
    private val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("pref_notifications_enabled")
    private val KEY_NOTIF_PERMISSION_REQUESTED = booleanPreferencesKey("notif_permission_requested")
    private val KEY_ANALYTICS_CONSENT = booleanPreferencesKey("pref_analytics_consent")
    private val KEY_REC_CONSENT = booleanPreferencesKey("pref_rec_consent")
    private val KEY_PLAYBACK_QUALITY = stringPreferencesKey("pref_playback_quality")
    private val KEY_APP_LANGUAGE = stringPreferencesKey("pref_app_language")
  }

  val onboardingCompleted: Flow<Boolean> =
    context.appPreferencesDataStore.data.map { it[KEY_ONBOARDING_COMPLETED] ?: false }

  val setupCompleted: Flow<Boolean> =
    context.appPreferencesDataStore.data.map { it[KEY_SETUP_COMPLETED] ?: false }

  val cachedPersonalChannel: Flow<com.example.model.PersonalChannelInfo?> =
    context.appPreferencesDataStore.data.map { prefs ->
      val rawState = prefs[KEY_PERSONAL_CHANNEL_STATE] ?: return@map null
      val parsedState = runCatching {
        com.example.model.PersonalChannelState.valueOf(rawState)
      }.getOrNull() ?: return@map null
      com.example.model.PersonalChannelInfo(
        channelTitle = prefs[KEY_PERSONAL_CHANNEL_TITLE] ?: "MovieOrbit — My Movies",
        state = parsedState,
        botUsername = prefs[KEY_PERSONAL_CHANNEL_BOT] ?: "",
      )
    }

  val apiBaseUrl: Flow<String> =
    context.appPreferencesDataStore.data.map { prefs ->
      val stored = prefs[KEY_API_BASE_URL]
      if (stored.isNullOrBlank() ||
        stored == "http://10.0.2.2:3000/api/v1" ||
        stored == "http://localhost:3000/api/v1"
      ) {
        BuildConfig.API_BASE_URL
      } else {
        stored
      }
    }

  val recentSearches: Flow<List<String>> =
    context.appPreferencesDataStore.data.map { prefs ->
      prefs[KEY_RECENT_SEARCHES]?.toList() ?: emptyList()
    }

  val userPreferences: Flow<UserPreferences> =
    context.appPreferencesDataStore.data.map { prefs ->
      UserPreferences(
        favoriteGenres = prefs[KEY_FAV_GENRES] ?: emptySet(),
        preferredLanguages = prefs[KEY_PREF_LANGUAGES] ?: emptySet(),
        appearanceMode = "Dark",
        playbackQuality = prefs[KEY_PLAYBACK_QUALITY] ?: "Auto quality",
        wifiOnlyDownloads = prefs[KEY_WIFI_ONLY] ?: false,
        notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED] ?: true,
        recommendationsConsent = prefs[KEY_REC_CONSENT] ?: true,
        analyticsConsent = prefs[KEY_ANALYTICS_CONSENT] ?: false,
        appLanguage = prefs[KEY_APP_LANGUAGE] ?: "English",
      )
    }

  val notificationPermissionRequested: Flow<Boolean> =
    context.appPreferencesDataStore.data.map { it[KEY_NOTIF_PERMISSION_REQUESTED] ?: false }

  suspend fun markOnboardingCompleted(completed: Boolean = true) {
    context.appPreferencesDataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
  }

  suspend fun markSetupCompleted(completed: Boolean = true) {
    context.appPreferencesDataStore.edit { it[KEY_SETUP_COMPLETED] = completed }
  }

  suspend fun savePersonalChannel(info: com.example.model.PersonalChannelInfo) {
    context.appPreferencesDataStore.edit { prefs ->
      prefs[KEY_PERSONAL_CHANNEL_STATE] = info.state.name
      prefs[KEY_PERSONAL_CHANNEL_TITLE] = info.channelTitle
      prefs[KEY_PERSONAL_CHANNEL_BOT] = info.botUsername
      if (info.state == com.example.model.PersonalChannelState.CONNECTED) {
        prefs[KEY_ONBOARDING_COMPLETED] = true
        prefs[KEY_SETUP_COMPLETED] = true
      }
    }
  }

  suspend fun clearPersonalChannel() {
    context.appPreferencesDataStore.edit { prefs ->
      prefs.remove(KEY_PERSONAL_CHANNEL_STATE)
      prefs.remove(KEY_PERSONAL_CHANNEL_TITLE)
      prefs.remove(KEY_PERSONAL_CHANNEL_BOT)
      prefs[KEY_SETUP_COMPLETED] = false
    }
  }

  suspend fun markNotificationPermissionRequested(requested: Boolean = true) {
    context.appPreferencesDataStore.edit { it[KEY_NOTIF_PERMISSION_REQUESTED] = requested }
  }

  suspend fun updateApiBaseUrl(url: String) {
    context.appPreferencesDataStore.edit { it[KEY_API_BASE_URL] = url.trim() }
  }

  suspend fun savePreferences(prefsValue: UserPreferences) {
    context.appPreferencesDataStore.edit { prefs ->
      prefs[KEY_FAV_GENRES] = prefsValue.favoriteGenres
      prefs[KEY_PREF_LANGUAGES] = prefsValue.preferredLanguages
      prefs[KEY_WIFI_ONLY] = prefsValue.wifiOnlyDownloads
      prefs[KEY_NOTIFICATIONS_ENABLED] = prefsValue.notificationsEnabled
      prefs[KEY_ANALYTICS_CONSENT] = prefsValue.analyticsConsent
      prefs[KEY_REC_CONSENT] = prefsValue.recommendationsConsent
      prefs[KEY_PLAYBACK_QUALITY] = prefsValue.playbackQuality
      prefs[KEY_APP_LANGUAGE] = prefsValue.appLanguage
    }
  }

  suspend fun addRecentSearch(query: String) {
    val normalized = query.trim()
    if (normalized.isEmpty()) return
    context.appPreferencesDataStore.edit { prefs ->
      val current = prefs[KEY_RECENT_SEARCHES]?.toMutableSet() ?: mutableSetOf()
      current.add(normalized)
      prefs[KEY_RECENT_SEARCHES] = current.take(10).toSet()
    }
  }

  suspend fun removeRecentSearch(query: String) {
    context.appPreferencesDataStore.edit { prefs ->
      val current = prefs[KEY_RECENT_SEARCHES]?.toMutableSet() ?: mutableSetOf()
      current.remove(query)
      prefs[KEY_RECENT_SEARCHES] = current
    }
  }

  suspend fun clearRecentSearches() {
    context.appPreferencesDataStore.edit { it.remove(KEY_RECENT_SEARCHES) }
  }
}
