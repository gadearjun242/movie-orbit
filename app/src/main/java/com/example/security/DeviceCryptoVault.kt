package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.encryptedSessionDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "movieorbit_encrypted_vault")

/**
 * Hardware-backed Android Keystore (AES-256-GCM) vault for user tokens and encrypted
 * Telegram session envelopes on the device.
 *
 * Security invariant: TELEGRAM_API_ID and TELEGRAM_API_HASH are NEVER stored or compiled
 * into the Android client; they reside exclusively on the MovieOrbit backend.
 */
class DeviceCryptoVault(private val context: Context) {

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "movieorbit_device_vault_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val IV_LENGTH_BYTES = 12

    private val KEY_ACCESS_TOKEN = stringPreferencesKey("enc_access_token")
    private val KEY_REFRESH_TOKEN = stringPreferencesKey("enc_refresh_token")
    private val KEY_TG_SESSION_BLOB = stringPreferencesKey("enc_tg_session_blob")
    private val KEY_USER_PROFILE_JSON = stringPreferencesKey("enc_user_profile_json")
    private val KEY_TDLIB_PARAMS_JSON = stringPreferencesKey("enc_tdlib_params_json")
  }

  private fun getOrCreateSecretKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
    if (existing != null) {
      return existing.secretKey
    }

    val keyGenerator =
      KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)
        .build()

    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  fun encryptString(plaintext: String): String {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))

    val buffer = ByteBuffer.allocate(4 + iv.size + ciphertext.size)
    buffer.putInt(iv.size)
    buffer.put(iv)
    buffer.put(ciphertext)
    return Base64.encodeToString(buffer.array(), Base64.NO_WRAP)
  }

  fun decryptString(encodedPayload: String): String? {
    return try {
      val raw = Base64.decode(encodedPayload, Base64.NO_WRAP)
      val buffer = ByteBuffer.wrap(raw)
      val ivSize = buffer.int
      if (ivSize != IV_LENGTH_BYTES || ivSize > buffer.remaining()) {
        return null
      }
      val iv = ByteArray(ivSize)
      buffer.get(iv)
      val ciphertext = ByteArray(buffer.remaining())
      buffer.get(ciphertext)

      val cipher = Cipher.getInstance(TRANSFORMATION)
      val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
      cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), spec)
      String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
    } catch (_: Exception) {
      null
    }
  }

  suspend fun saveAuthTokens(accessToken: String, refreshToken: String) {
    val encAccess = encryptString(accessToken)
    val encRefresh = encryptString(refreshToken)
    context.encryptedSessionDataStore.edit { prefs ->
      prefs[KEY_ACCESS_TOKEN] = encAccess
      prefs[KEY_REFRESH_TOKEN] = encRefresh
    }
  }

  suspend fun getAccessToken(): String? {
    val encoded = context.encryptedSessionDataStore.data.first()[KEY_ACCESS_TOKEN] ?: return null
    return decryptString(encoded)
  }

  suspend fun getRefreshToken(): String? {
    val encoded = context.encryptedSessionDataStore.data.first()[KEY_REFRESH_TOKEN] ?: return null
    return decryptString(encoded)
  }

  suspend fun saveEncryptedTelegramSession(encryptedSessionEnvelope: String) {
    val deviceWrapped = encryptString(encryptedSessionEnvelope)
    context.encryptedSessionDataStore.edit { prefs ->
      prefs[KEY_TG_SESSION_BLOB] = deviceWrapped
    }
  }

  suspend fun getEncryptedTelegramSession(): String? {
    val encoded = context.encryptedSessionDataStore.data.first()[KEY_TG_SESSION_BLOB] ?: return null
    return decryptString(encoded)
  }

  suspend fun saveUserProfileJson(profileJson: String) {
    val encrypted = encryptString(profileJson)
    context.encryptedSessionDataStore.edit { prefs ->
      prefs[KEY_USER_PROFILE_JSON] = encrypted
    }
  }

  suspend fun getUserProfileJson(): String? {
    val encoded = context.encryptedSessionDataStore.data.first()[KEY_USER_PROFILE_JSON] ?: return null
    return decryptString(encoded)
  }

  suspend fun saveTdlibParams(apiId: Int, apiHash: String) {
    val payload = org.json.JSONObject().apply {
      put("apiId", apiId)
      put("apiHash", apiHash.trim())
    }.toString()
    val encrypted = encryptString(payload)
    context.encryptedSessionDataStore.edit { prefs ->
      prefs[KEY_TDLIB_PARAMS_JSON] = encrypted
    }
  }

  suspend fun getTdlibParams(): Pair<Int, String>? {
    val encoded = context.encryptedSessionDataStore.data.first()[KEY_TDLIB_PARAMS_JSON] ?: return null
    val raw = decryptString(encoded) ?: return null
    return try {
      val obj = org.json.JSONObject(raw)
      val id = obj.optInt("apiId", 0)
      val hash = obj.optString("apiHash", "")
      if (id > 0 && hash.isNotBlank()) id to hash else null
    } catch (_: Exception) {
      null
    }
  }

  suspend fun getOrCreateDeviceId(): String {
    val key = stringPreferencesKey("device_installation_id")
    val existing = context.encryptedSessionDataStore.data.first()[key]
    if (!existing.isNullOrBlank()) return existing
    val generated = "mo_and_${java.util.UUID.randomUUID()}"
    context.encryptedSessionDataStore.edit { it[key] = generated }
    return generated
  }

  fun observeHasSession(): Flow<Boolean> =
    context.encryptedSessionDataStore.data.map { prefs ->
      !prefs[KEY_ACCESS_TOKEN].isNullOrBlank()
    }

  suspend fun clearAllSessionSecrets() {
    context.encryptedSessionDataStore.edit { it.clear() }
  }
}
