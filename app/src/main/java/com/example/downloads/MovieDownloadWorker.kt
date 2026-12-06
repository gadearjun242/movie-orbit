package com.example.downloads

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.StatFs
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import com.example.data.MovieOrbitSessionStore
import com.example.data.local.DownloadRecordEntity
import com.example.data.local.MovieOrbitDatabase
import com.example.data.local.SyncOutboxEntity
import com.example.network.MovieOrbitNetworkClient
import com.example.security.DeviceCryptoVault
import com.example.sync.SyncOutboxWorker
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * WorkManager foreground worker that downloads authorized MovieOrbit MP4s from the authenticated
 * backend Byte-Range proxy to app-private offline storage, verifies SHA-256 integrity, enforces
 * Wi-Fi-only and storage checks, supports pause/resume from .part files, and shows progress +
 * completion notifications.
 */
class MovieDownloadWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  private val db = MovieOrbitDatabase.getInstance(appContext)
  private val sessionStore = MovieOrbitSessionStore(appContext)
  private val cryptoVault = DeviceCryptoVault(appContext)
  private val networkClient = MovieOrbitNetworkClient(cryptoVault)

  override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
    val movieId = inputData.getString(KEY_MOVIE_ID).orEmpty()
    val movieTitle = inputData.getString(KEY_MOVIE_TITLE).orEmpty().ifBlank { "MovieOrbit Title" }
    if (movieId.isBlank()) return@withContext Result.failure()

    ensureNotificationChannel()

    val prefs = sessionStore.userPreferences.first()
    if (prefs.wifiOnlyDownloads && !isOnUnmeteredWifi()) {
      upsertRecord(
        movieId = movieId,
        title = movieTitle,
        localFilePath = "",
        checksum = "",
        downloadedBytes = 0L,
        totalBytes = 0L,
        status = "PAUSED",
      )
      return@withContext Result.retry()
    }

    val baseUrl = sessionStore.apiBaseUrl.first()
    val api = networkClient.serviceFor(baseUrl)

    val manifestRes = try {
      api.getDownloadManifest(movieId)
    } catch (_: Exception) {
      return@withContext Result.retry()
    }

    if (!manifestRes.isSuccessful) {
      upsertRecord(movieId, movieTitle, "", "", 0L, 0L, "FAILED")
      postStatusNotification(
        movieId = movieId,
        title = "Download unavailable",
        body = "Authorize and deliver $movieTitle to your personal channel before downloading.",
        deepLinkUri = "movieorbit://movie/$movieId",
      )
      return@withContext Result.failure()
    }

    val manifest = manifestRes.body() ?: return@withContext Result.failure()
    val expectedSize = manifest.fileSizeBytes
    val downloadsDir = File(applicationContext.filesDir, "offline_movies").apply { mkdirs() }
    val partFile = File(downloadsDir, "$movieId.mp4.part")
    val finalFile = File(downloadsDir, "$movieId.mp4")

    val availableBytes = StatFs(downloadsDir.absolutePath).availableBytes
    val requiredBytes = expectedSize + MIN_FREE_STORAGE_BUFFER_BYTES
    if (expectedSize > 0L && availableBytes < requiredBytes) {
      upsertRecord(movieId, movieTitle, "", manifest.sha256Checksum, 0L, expectedSize, "FAILED")
      postStatusNotification(
        movieId = movieId,
        title = "Insufficient storage",
        body = "Free up space on your device to download $movieTitle.",
        deepLinkUri = "movieorbit://history",
      )
      return@withContext Result.failure()
    }

    val existingBytes = if (partFile.exists()) partFile.length() else 0L
    val tdlibHost = com.example.telegram.TdlibClientHost.getInstance(applicationContext)
    val channelIdLong = manifest.telegramChannelId.toLongOrNull()

    return@withContext try {
      setForeground(createForegroundInfo(movieId, movieTitle, 0))

      if (tdlibHost.isReady() && channelIdLong != null && manifest.deliveredMessageId > 0L) {
        val tdFile = tdlibHost.resolveChannelVideoFile(channelIdLong, manifest.deliveredMessageId)
        val totalBytes = maxOf(tdFile.totalSize, expectedSize)
        var downloaded = existingBytes
        var lastUiUpdateMs = 0L
        val chunkSize = 512 * 1024 // 512 KB chunk window

        FileOutputStream(partFile, existingBytes > 0L).use { output ->
          while (totalBytes <= 0L || downloaded < totalBytes) {
            if (isStopped) throw CancellationException("Download cancelled")
            val slice = tdlibHost.downloadByteSlice(
              fileId = tdFile.fileId,
              offset = downloaded,
              length = chunkSize,
              totalSize = totalBytes,
              priority = 16,
            )
            if (slice.isEmpty()) break
            output.write(slice)
            downloaded += slice.size

            val now = System.currentTimeMillis()
            if (now - lastUiUpdateMs >= 450L) {
              lastUiUpdateMs = now
              val pct = if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99) else 0
              upsertRecord(movieId, movieTitle, partFile.absolutePath, manifest.sha256Checksum, downloaded, totalBytes, "DOWNLOADING")
              setForeground(createForegroundInfo(movieId, movieTitle, pct))
            }
          }
        }

        if (manifest.sha256Checksum.isNotBlank()) {
          val actualDigest = computeSha256(partFile)
          if (!actualDigest.equals(manifest.sha256Checksum, ignoreCase = true)) {
            partFile.delete()
            upsertRecord(movieId, movieTitle, "", manifest.sha256Checksum, 0L, totalBytes, "FAILED")
            return@withContext Result.failure()
          }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }

        upsertRecord(
          movieId = movieId,
          title = movieTitle,
          localFilePath = finalFile.absolutePath,
          checksum = manifest.sha256Checksum,
          downloadedBytes = finalFile.length(),
          totalBytes = finalFile.length(),
          status = "COMPLETED",
        )
        enqueueDownloadCompletedAnalytics(movieId)
        postStatusNotification(
          movieId = movieId,
          title = "Download complete",
          body = "$movieTitle is ready to watch offline.",
          deepLinkUri = "movieorbit://history",
        )
        return@withContext Result.success()
      }

      val downloadClient = networkClient.okHttpClient.newBuilder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

      val reqBuilder = Request.Builder().url(manifest.streamUrl)
      if (existingBytes > 0L) {
        reqBuilder.header("Range", "bytes=$existingBytes-")
      }

      downloadClient.newCall(reqBuilder.build()).execute().use { response ->
        if (!response.isSuccessful && response.code != 206) {
          return@use if (response.code in 500..599) Result.retry() else Result.failure()
        }

        val append = response.code == 206 && existingBytes > 0L
        val responseBody = response.body ?: return@use Result.retry()
        val totalBytes = if (expectedSize > 0L) {
          expectedSize
        } else {
          val len = responseBody.contentLength()
          if (len > 0L) existingBytes + len else 0L
        }

        var downloaded = if (append) existingBytes else 0L
        var lastUiUpdateMs = 0L
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

        responseBody.byteStream().use { input ->
          FileOutputStream(partFile, append).use { output ->
            while (true) {
              if (isStopped) throw CancellationException("Download cancelled")
              val read = input.read(buffer)
              if (read == -1) break
              output.write(buffer, 0, read)
              downloaded += read

              val now = System.currentTimeMillis()
              if (now - lastUiUpdateMs >= 450L) {
                lastUiUpdateMs = now
                val pct = if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99) else 0
                upsertRecord(movieId, movieTitle, partFile.absolutePath, manifest.sha256Checksum, downloaded, totalBytes, "DOWNLOADING")
                setForeground(createForegroundInfo(movieId, movieTitle, pct))
              }
            }
          }
        }

        if (manifest.sha256Checksum.isNotBlank()) {
          val actualDigest = computeSha256(partFile)
          if (!actualDigest.equals(manifest.sha256Checksum, ignoreCase = true)) {
            partFile.delete()
            upsertRecord(movieId, movieTitle, "", manifest.sha256Checksum, 0L, totalBytes, "FAILED")
            return@use Result.failure()
          }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }

        upsertRecord(
          movieId = movieId,
          title = movieTitle,
          localFilePath = finalFile.absolutePath,
          checksum = manifest.sha256Checksum,
          downloadedBytes = finalFile.length(),
          totalBytes = finalFile.length(),
          status = "COMPLETED",
        )

        enqueueDownloadCompletedAnalytics(movieId)

        postStatusNotification(
          movieId = movieId,
          title = "Download complete",
          body = "$movieTitle is ready to watch offline.",
          deepLinkUri = "movieorbit://history",
        )
        Result.success()
      }
    } catch (_: CancellationException) {
      upsertRecord(movieId, movieTitle, partFile.absolutePath, manifest.sha256Checksum, partFile.length(), expectedSize, "PAUSED")
      Result.failure()
    } catch (_: Exception) {
      upsertRecord(movieId, movieTitle, partFile.absolutePath, manifest.sha256Checksum, partFile.length(), expectedSize, "PAUSED")
      Result.retry()
    }
  }

  private suspend fun enqueueDownloadCompletedAnalytics(movieId: String) {
    db.syncOutboxDao().enqueue(
      SyncOutboxEntity(
        id = "evt_${UUID.randomUUID()}",
        operationType = SyncOutboxWorker.OP_ANALYTICS_EVENT,
        targetId = movieId,
        payloadJson = JSONObject().apply {
          put("eventType", "DOWNLOAD_COMPLETE")
          put("sessionId", id.toString())
          put("watchedMs", 0)
          put("completionPercent", 100)
        }.toString(),
        clientUpdatedAtIso = Instant.now().toString(),
      )
    )
    SyncOutboxWorker.enqueue(applicationContext)
  }

  private suspend fun upsertRecord(
    movieId: String,
    title: String,
    localFilePath: String,
    checksum: String,
    downloadedBytes: Long,
    totalBytes: Long,
    status: String,
  ) {
    db.downloadRecordDao().upsert(
      DownloadRecordEntity(
        movieId = movieId,
        title = title,
        localFilePath = localFilePath,
        sha256Checksum = checksum,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        status = status,
        workRequestId = id.toString(),
      )
    )
  }

  private fun isOnUnmeteredWifi(): Boolean {
    val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
  }

  private fun computeSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { stream ->
      val buf = ByteArray(DEFAULT_BUFFER_SIZE)
      while (true) {
        val read = stream.read(buf)
        if (read == -1) break
        digest.update(buf, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel = NotificationChannel(
        CHANNEL_DOWNLOADS,
        "Offline Downloads",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Progress and completion alerts for MovieOrbit offline downloads"
      }
      manager.createNotificationChannel(channel)
    }
  }

  private fun createForegroundInfo(movieId: String, title: String, progressPercent: Int): ForegroundInfo {
    val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
    val openIntent = PendingIntent.getActivity(
      applicationContext,
      movieId.hashCode(),
      Intent(Intent.ACTION_VIEW, Uri.parse("movieorbit://history"), applicationContext, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_DOWNLOADS)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle("Downloading $title")
      .setContentText(if (progressPercent > 0) "$progressPercent% complete" else "Preparing offline download...")
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .setProgress(100, progressPercent, progressPercent == 0)
      .addAction(0, "Cancel", cancelIntent)
      .build()

    val notificationId = NOTIFICATION_BASE_ID + (movieId.hashCode() and 0x7FFF)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
      ForegroundInfo(notificationId, notification)
    }
  }

  private fun postStatusNotification(movieId: String, title: String, body: String, deepLinkUri: String) {
    val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val openIntent = PendingIntent.getActivity(
      applicationContext,
      (movieId + "_done").hashCode(),
      Intent(Intent.ACTION_VIEW, Uri.parse(deepLinkUri), applicationContext, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_DOWNLOADS)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle(title)
      .setContentText(body)
      .setAutoCancel(true)
      .setContentIntent(openIntent)
      .build()
    manager.notify(NOTIFICATION_BASE_ID + 10_000 + (movieId.hashCode() and 0x7FFF), notification)
  }

  companion object {
    const val KEY_MOVIE_ID = "movie_id"
    const val KEY_MOVIE_TITLE = "movie_title"
    private const val CHANNEL_DOWNLOADS = "movieorbit_downloads"
    private const val NOTIFICATION_BASE_ID = 42000
    private const val MIN_FREE_STORAGE_BUFFER_BYTES = 50L * 1024L * 1024L

    fun uniqueWorkName(movieId: String): String = "movieorbit_download_$movieId"

    fun enqueue(context: Context, movieId: String, title: String, wifiOnly: Boolean) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresStorageNotLow(true)
        .build()
      val req = OneTimeWorkRequestBuilder<MovieDownloadWorker>()
        .setConstraints(constraints)
        .setInputData(workDataOf(KEY_MOVIE_ID to movieId, KEY_MOVIE_TITLE to title))
        .build()
      WorkManager.getInstance(context).enqueueUniqueWork(
        uniqueWorkName(movieId),
        ExistingWorkPolicy.KEEP,
        req,
      )
    }

    fun cancel(context: Context, movieId: String) {
      WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(movieId))
    }
  }
}
