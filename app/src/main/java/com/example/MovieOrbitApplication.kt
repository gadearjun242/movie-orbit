package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ads.UnityAdsManager
import com.example.security.DeviceCryptoVault
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

class MovieOrbitApplication : Application(), ImageLoaderFactory {
  lateinit var cryptoVault: DeviceCryptoVault
    private set

  @Volatile
  private var coilImageLoader: ImageLoader? = null

  override fun onCreate() {
    super.onCreate()
    cryptoVault = DeviceCryptoVault(applicationContext)
    UnityAdsManager.initializeIfConfigured(applicationContext)
  }

  override fun newImageLoader(): ImageLoader {
    val existing = coilImageLoader
    if (existing != null) return existing
    return synchronized(this) {
      coilImageLoader ?: run {
        val imageOkHttpClient = OkHttpClient.Builder()
          .connectTimeout(10, TimeUnit.SECONDS)
          .readTimeout(15, TimeUnit.SECONDS)
          .build()

        ImageLoader.Builder(this)
          .okHttpClient(imageOkHttpClient)
          .memoryCache {
            MemoryCache.Builder(this)
              .maxSizePercent(0.20)
              .build()
          }
          .diskCache {
            DiskCache.Builder()
              .directory(File(cacheDir, "image_cache"))
              .maxSizeBytes(128L * 1024 * 1024)
              .build()
          }
          .respectCacheHeaders(false)
          .allowHardware(true)
          .crossfade(true)
          .build()
          .also { coilImageLoader = it }
      }
    }
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
      coilImageLoader?.memoryCache?.clear()
    }
  }

  override fun onLowMemory() {
    super.onLowMemory()
    coilImageLoader?.memoryCache?.clear()
  }
}
