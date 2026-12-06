package com.example

import com.example.ads.UnityAdsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityBuildConfigTest {
  @Test
  fun buildConfigDoesNotEmbedTelegramApiCredentials() {
    val fieldNames = BuildConfig::class.java.declaredFields.map { it.name.uppercase() }
    assertFalse(fieldNames.any { it.contains("TELEGRAM_API_ID") })
    assertFalse(fieldNames.any { it.contains("TELEGRAM_API_HASH") })
    assertFalse(fieldNames.any { it.contains("TELEGRAM_BOT_TOKEN") })
    assertTrue(BuildConfig.API_BASE_URL.isNotBlank())
  }

  @Test
  fun unityAdsConfigSafelyIgnoresPlaceholdersAndAcceptsRealGameId() {
    assertFalse(UnityAdsManager.isValidGameId(""))
    assertFalse(UnityAdsManager.isValidGameId("YOUR_UNITY_GAME_ID"))
    assertFalse(UnityAdsManager.isValidGameId("\"YOUR_UNITY_GAME_ID\""))
    assertFalse(UnityAdsManager.isValidGameId("123"))
    assertTrue(UnityAdsManager.isValidGameId("5712345"))
    assertTrue(UnityAdsManager.isValidGameId("\"5712345\""))

    val cfg = UnityAdsManager.currentConfig()
    assertEquals("Banner_Android", cfg.bannerPlacementId)
    assertEquals("Interstitial_Android", cfg.interstitialPlacementId)
    assertFalse(UnityAdsManager.isConfigured())
  }
}
