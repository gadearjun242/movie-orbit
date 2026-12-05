package com.example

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
}
