package com.example.network

import com.example.security.DeviceCryptoVault
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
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

  private val authInterceptor = Interceptor { chain ->
    val original = chain.request()
    val token = runBlocking { cryptoVault.getAccessToken() }
    val reqBuilder = original.newBuilder()
    if (!token.isNullOrBlank()) {
      reqBuilder.header("Authorization", "Bearer $token")
    }
    chain.proceed(reqBuilder.build())
  }

  val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .addInterceptor(authInterceptor)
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
