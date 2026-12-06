package com.example.network

import com.example.security.DeviceCryptoVault
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class MovieOrbitNetworkClient(
  private val cryptoVault: DeviceCryptoVault,
) {
  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  @Volatile
  private var cachedBaseUrl: String = ""

  @Volatile
  private var cachedService: MovieOrbitApiService? = null

  private val refreshLock = Any()

  private val authInterceptor = Interceptor { chain ->
    val original = chain.request()
    val token = runBlocking { cryptoVault.getAccessToken() }
    val reqBuilder = original.newBuilder()
    if (!token.isNullOrBlank()) {
      reqBuilder.header("Authorization", "Bearer $token")
    }
    chain.proceed(reqBuilder.build())
  }

  private val refreshHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(12, TimeUnit.SECONDS)
    .build()

  private val tokenAuthenticator = Authenticator { _: Route?, response: Response ->
    val path = response.request.url.encodedPath
    if (path.contains("/auth/telegram/refresh") || path.contains("/auth/refresh") ||
      path.contains("/auth/telegram/callback") || path.contains("/auth/telegram/start") ||
      path.contains("/auth/telegram/phone-start") || path.contains("/auth/telegram/status") ||
      path.contains("/auth/telegram/exchange")
    ) {
      return@Authenticator null
    }
    if (responseCount(response) >= 2) {
      return@Authenticator null
    }

    val refreshToken = runBlocking { cryptoVault.getRefreshToken() }
    if (refreshToken.isNullOrBlank()) {
      return@Authenticator null
    }

    val currentAccess = runBlocking { cryptoVault.getAccessToken() }
    val requestBearer = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()

    synchronized(refreshLock) {
      val latestAccess = runBlocking { cryptoVault.getAccessToken() }
      if (!latestAccess.isNullOrBlank() && latestAccess != requestBearer && latestAccess != currentAccess) {
        return@synchronized response.request.newBuilder()
          .header("Authorization", "Bearer $latestAccess")
          .build()
      }

      val activeBase = cachedBaseUrl.ifBlank {
        val u = response.request.url
        val apiIdx = u.encodedPath.indexOf("/api/v1")
        if (apiIdx >= 0) "${u.scheme}://${u.host}${if (u.port != 80 && u.port != 443) ":${u.port}" else ""}/api/v1/" else ""
      }
      if (activeBase.isBlank()) return@synchronized null

      val deviceId = runBlocking { cryptoVault.getOrCreateDeviceId() }
      val payload = JSONObject().apply {
        put("refreshToken", refreshToken)
        put("deviceId", deviceId)
      }.toString()

      val refreshReq = Request.Builder()
        .url("${activeBase.trimEnd('/')}/auth/telegram/refresh")
        .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .build()

      val nextAccess = runCatching {
        refreshHttpClient.newCall(refreshReq).execute().use { res ->
          if (!res.isSuccessful) return@use null
          val bodyJson = JSONObject(res.body?.string().orEmpty())
          val access = bodyJson.optString("accessToken", "")
          val refresh = bodyJson.optString("refreshToken", "")
          if (access.isNotBlank() && refresh.isNotBlank()) {
            runBlocking { cryptoVault.saveAuthTokens(access, refresh) }
            access
          } else null
        }
      }.getOrNull() ?: return@synchronized null

      response.request.newBuilder()
        .header("Authorization", "Bearer $nextAccess")
        .build()
    }
  }

  private fun responseCount(response: Response): Int {
    var count = 1
    var prior = response.priorResponse
    while (prior != null) {
      count++
      prior = prior.priorResponse
    }
    return count
  }

  val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .addInterceptor(authInterceptor)
    .authenticator(tokenAuthenticator)
    .build()

  fun serviceFor(apiBaseUrl: String): MovieOrbitApiService {
    val normalized = normalizeApiBaseUrl(apiBaseUrl)
    val current = cachedService
    if (current != null && cachedBaseUrl == normalized) {
      return current
    }
    return synchronized(this) {
      val existing = cachedService
      if (existing != null && cachedBaseUrl == normalized) {
        existing
      } else {
        Retrofit.Builder()
          .baseUrl(normalized)
          .client(okHttpClient)
          .addConverterFactory(MoshiConverterFactory.create(moshi))
          .build()
          .create(MovieOrbitApiService::class.java)
          .also {
            cachedBaseUrl = normalized
            cachedService = it
          }
      }
    }
  }

  fun rawOkHttpClient(): OkHttpClient = okHttpClient

  companion object {
    fun normalizeApiBaseUrl(raw: String): String {
      val trimmed = raw.trim().trimEnd('/')
      val withVersion = if (trimmed.endsWith("/api/v1")) trimmed else "$trimmed/api/v1"
      return "$withVersion/"
    }

    fun isSecureProductionUrl(url: String): Boolean {
      return url.startsWith("https://") ||
        url.startsWith("http://10.0.2.2") ||
        url.startsWith("http://localhost") ||
        url.startsWith("http://127.0.0.1")
    }
  }
}
