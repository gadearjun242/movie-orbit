package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UnityAdsConfig(
  val gameId: String,
  val bannerPlacementId: String,
  val interstitialPlacementId: String,
  val testMode: Boolean,
)

/**
 * Non-Google monetization coordinator powered by Unity Ads SDK (v4.22.0).
 * Reads UNITY_ADS_GAME_ID, UNITY_ADS_BANNER_PLACEMENT, UNITY_ADS_INTERSTITIAL_PLACEMENT,
 * and UNITY_ADS_TEST_MODE via BuildConfig (injected from Secrets / .env).
 * Safely no-ops until a real Unity Game ID is configured so zero-config builds run cleanly.
 */
object UnityAdsManager {
  private const val TAG = "UnityAdsManager"
  private const val DEFAULT_PLACEHOLDER_GAME_ID = "YOUR_UNITY_GAME_ID"

  private val _isInitialized = MutableStateFlow(false)
  val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

  private val _interstitialReady = MutableStateFlow(false)
  val interstitialReady: StateFlow<Boolean> = _interstitialReady.asStateFlow()

  @Volatile
  private var initializationStarted = false

  @Volatile
  private var isInterstitialLoading = false

  fun cleanConfigValue(raw: String?): String =
    raw.orEmpty().trim().trim('"').trim('\'').trim()

  fun isValidGameId(gameId: String): Boolean {
    val cleaned = cleanConfigValue(gameId)
    if (cleaned.isBlank()) return false
    if (cleaned.equals(DEFAULT_PLACEHOLDER_GAME_ID, ignoreCase = true)) return false
    if (cleaned.startsWith("YOUR_", ignoreCase = true)) return false
    if (cleaned.contains("PLACEHOLDER", ignoreCase = true)) return false
    return cleaned.length >= 4
  }

  fun currentConfig(): UnityAdsConfig = UnityAdsConfig(
    gameId = cleanConfigValue(BuildConfig.UNITY_ADS_GAME_ID),
    bannerPlacementId = cleanConfigValue(BuildConfig.UNITY_ADS_BANNER_PLACEMENT).ifBlank { "Banner_Android" },
    interstitialPlacementId = cleanConfigValue(BuildConfig.UNITY_ADS_INTERSTITIAL_PLACEMENT)
      .ifBlank { "Interstitial_Android" },
    testMode = cleanConfigValue(BuildConfig.UNITY_ADS_TEST_MODE).lowercase() != "false",
  )

  fun isConfigured(): Boolean = isValidGameId(currentConfig().gameId)

  fun initializeIfConfigured(context: Context) {
    val config = currentConfig()
    if (!isValidGameId(config.gameId)) return
    if (initializationStarted || _isInitialized.value) return
    initializationStarted = true

    runCatching {
      if (UnityAds.isInitialized) {
        _isInitialized.value = true
        preloadInterstitial(config.interstitialPlacementId)
        return
      }
      UnityAds.initialize(
        context.applicationContext,
        config.gameId,
        config.testMode,
        object : IUnityAdsInitializationListener {
          override fun onInitializationComplete() {
            _isInitialized.value = true
            preloadInterstitial(config.interstitialPlacementId)
          }

          override fun onInitializationFailed(
            error: UnityAds.UnityAdsInitializationError?,
            message: String?,
          ) {
            initializationStarted = false
            _isInitialized.value = false
            Log.w(TAG, "Unity Ads init failed: $error - $message")
          }
        },
      )
    }.onFailure {
      initializationStarted = false
      Log.w(TAG, "Unity Ads init skipped: ${it.message}")
    }
  }

  fun preloadInterstitial(placementId: String = currentConfig().interstitialPlacementId) {
    if (!isConfigured() || !_isInitialized.value) return
    if (isInterstitialLoading || _interstitialReady.value) return
    isInterstitialLoading = true

    runCatching {
      UnityAds.load(
        placementId,
        object : IUnityAdsLoadListener {
          override fun onUnityAdsAdLoaded(loadedPlacementId: String?) {
            isInterstitialLoading = false
            _interstitialReady.value = true
          }

          override fun onUnityAdsFailedToLoad(
            failedPlacementId: String?,
            error: UnityAds.UnityAdsLoadError?,
            message: String?,
          ) {
            isInterstitialLoading = false
            _interstitialReady.value = false
            Log.d(TAG, "Unity interstitial load failed ($failedPlacementId): $error - $message")
          }
        },
      )
    }.onFailure {
      isInterstitialLoading = false
      _interstitialReady.value = false
    }
  }

  /**
   * Shows a preloaded Unity video/interstitial ad when available and invokes [onFinished]
   * once closed or if display fails. Returns false immediately without blocking if no ad is ready.
   */
  fun showInterstitialIfReady(
    activity: Activity?,
    onFinished: () -> Unit,
  ): Boolean {
    val config = currentConfig()
    if (activity == null || activity.isFinishing || activity.isDestroyed) return false
    if (!isValidGameId(config.gameId) || !_isInitialized.value || !_interstitialReady.value) {
      return false
    }
    _interstitialReady.value = false

    val started = runCatching {
      UnityAds.show(
        activity,
        config.interstitialPlacementId,
        UnityAdsShowOptions(),
        object : IUnityAdsShowListener {
          override fun onUnityAdsShowFailure(
            placementId: String?,
            error: UnityAds.UnityAdsShowError?,
            message: String?,
          ) {
            Log.w(TAG, "Unity interstitial show failed: $error - $message")
            preloadInterstitial(config.interstitialPlacementId)
            onFinished()
          }

          override fun onUnityAdsShowStart(placementId: String?) = Unit

          override fun onUnityAdsShowClick(placementId: String?) = Unit

          override fun onUnityAdsShowComplete(
            placementId: String?,
            state: UnityAds.UnityAdsShowCompletionState?,
          ) {
            preloadInterstitial(config.interstitialPlacementId)
            onFinished()
          }
        },
      )
      true
    }.getOrElse {
      preloadInterstitial(config.interstitialPlacementId)
      false
    }
    return started
  }
}
