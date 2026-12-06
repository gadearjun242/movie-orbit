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
import com.example.telegram.TdlibClientHost
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/**
 * WorkManager foreground worker that downloads authorized MovieOrbit MP4s either directly via
 * TDLib's full-speed parallel DC pipeline or via the authenticated backend Byte-Range proxy.
 * Tracks live speed (bytes/sec), supports clean pause/resume from .part files without race
 * conditions on cancel, verifies SHA-256 integrity, and posts progress notifications.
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
    val inputPosterUrl = inputData.getString(KEY_POSTER_URL)
    if (movieId.isBlank()) return@withContext Result.failure()

    val existingDb = db.downloadRecordDao().findByMovieId(movieId)
    val posterUrl = inputPosterUrl ?: existingDb?.posterUrl
      ?: db.movieDao().findById(movieId)?.posterUrl

    ensureNotificationChannel()

    val prefs = sessionStore.userPreferences.first()
    if (prefs.wifiOnlyDownloads && !isOnUnmeteredWifi()) {
      upsertRecord(
        movieId = movieId,
        title = movieTitle,
        localFilePath = existingDb?.localFilePath.orEmpty(),
        checksum = existingDb?.sha256Checksum.orEmpty(),
        downloadedBytes = existingDb?.downloadedBytes ?: 0L,
        totalBytes = existingDb?.totalBytes ?: 0L,
        status = "PAUSED",
        posterUrl = posterUrl,
        speedBytesPerSec = 0L,
        errorMessage = "Waiting for Wi-Fi connection",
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
      val msg = "Authorize and deliver $movieTitle to your personal channel before downloading."
      upsertRecord(
        movieId = movieId,
        title = movieTitle,
        localFilePath = "",
        checksum = "",
        downloadedBytes = 0L,
        totalBytes = 0L,
        status = "FAILED",
        posterUrl = posterUrl,
        speedBytesPerSec = 0L,
        errorMessage = msg,
      )
      postStatusNotification(
        movieId = movieId,
        title = "Download unavailable",
        body = msg,
        deepLinkUri = "movieorbit://movie/$movieId",
      )
      return@withContext Result.failure()
    }

    val manifest = manifestRes.body() ?: return@withContext Result.failure()
    val expectedSize = manifest.fileSizeBytes
    val downloadsDir = File(applicationContext.filesDir, "offline_movies").apply { mkdirs() }
    val partFile = File(downloadsDir, "$movieId.mp4.part")
    val finalFile = File(downloadsDir, "$movieId.mp4")

    val existingBytes = if (partFile.exists()) partFile.length() else 0L
    val remainingNeeded = (expectedSize - existingBytes).coerceAtLeast(0L)
    val availableBytes = StatFs(downloadsDir.absolutePath).availableBytes
    if (expectedSize > 0L && availableBytes < remainingNeeded + MIN_FREE_STORAGE_BUFFER_BYTES) {
      val msg = "Not enough device storage for $movieTitle."
      upsertRecord(
        movieId = movieId,
        title = movieTitle,
        localFilePath = "",
        checksum = manifest.sha256Checksum,
        downloadedBytes = existingBytes,
        totalBytes = expectedSize,
        status = "FAILED",
        posterUrl = posterUrl,
        speedBytesPerSec = 0L,
        errorMessage = msg,
      )
      postStatusNotification(
        movieId = movieId,
        title = "Insufficient storage",
        body = "Free up space on your device to download $movieTitle.",
        deepLinkUri = "movieorbit://downloads",
      )
      return@withContext Result.failure()
    }

    val tdlibHost = TdlibClientHost.getInstance(applicationContext)
    val channelIdLong = manifest.telegramChannelId.toLongOrNull()

    return@withContext try {
      val startPct = if (expectedSize > 0L) ((existingBytes * 100L) / expectedSize).toInt().coerceIn(0, 99) else 0
      setForeground(createForegroundInfo(movieId, movieTitle, startPct, 0L))

      if (tdlibHost.isReady() && channelIdLong != null && manifest.deliveredMessageId > 0L) {
        val tdFile = tdlibHost.resolveChannelVideoFile(channelIdLong, manifest.deliveredMessageId)
        val totalBytes = maxOf(tdFile.totalSize, expectedSize)

        tdlibHost.downloadFileToPartFile(
          fileId = tdFile.fileId,
          totalSize = totalBytes,
          partFile = partFile,
          existingBytes = existingBytes,
          isStopped = { isStopped },
          onProgress = { downloaded, total, speedBps ->
            val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 99) else 0
            upsertRecord(
              movieId = movieId,
              title = movieTitle,
              localFilePath = partFile.absolutePath,
              checksum = manifest.sha256Checksum,
              downloadedBytes = downloaded,
              totalBytes = total,
              status = "DOWNLOADING",
              posterUrl = posterUrl,
              speedBytesPerSec = speedBps,
              errorMessage = "",
            )
            setForeground(createForegroundInfo(movieId, movieTitle, pct, speedBps))
          },
        )

        if (manifest.sha256Checksum.isNotBlank()) {
          val actualDigest = computeSha256(partFile)
          if (!actualDigest.equals(manifest.sha256Checksum, ignoreCase = true)) {
            partFile.delete()
            upsertRecord(
              movieId = movieId,
              title = movieTitle,
              localFilePath = "",
              checksum = manifest.sha256Checksum,
              downloadedBytes = 0L,
              totalBytes = totalBytes,
              status = "FAILED",
              posterUrl = posterUrl,
              speedBytesPerSec = 0L,
              errorMessage = "File verification failed. Please retry.",
            )
            return@withContext Result.failure()
          }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }
        // Clean up duplicate copy inside TDLib temp cache after moving to offline_movies
        tdlibHost.deleteTdlibCacheFile(tdFile.fileId)

        val finalSize = finalFile.length()
        upsertRecord(
          movieId = movieId,
          title = movieTitle,
          localFilePath = finalFile.absolutePath,
          checksum = manifest.sha256Checksum,
          downloadedBytes = finalSize,
          totalBytes = finalSize,
          status = "COMPLETED",
          posterUrl = posterUrl,
          speedBytesPerSec = 0L,
          errorMessage = "",
        )
        enqueueDownloadCompletedAnalytics(movieId)
        postStatusNotification(
          movieId = movieId,
          title = "Download complete",
          body = "$movieTitle is ready to watch offline.",
          deepLinkUri = "movieorbit://downloads",
        )
        return@withContext Result.success()
      }

      // HTTP Byte-Range fallback when TDLib is not directly authorized on this device
      val downloadClient = networkClient.okHttpClient.newBuilder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

      val reqBuilder = Request.Builder().url(manifest.streamUrl)
      if (existingBytes > 0L) {
        reqBuilder.header("Range", "bytes=$existingBytes-")
      }

      downloadClient.newCall(reqBuilder.build()).execute().use { response ->
        if (!response.isSuccessful && response.code != 206) {
          return@use if (response.code in 500..599) Result.retry() else {
            upsertRecord(
              movieId = movieId,
              title = movieTitle,
              localFilePath = if (partFile.exists()) partFile.absolutePath else "",
              checksum = manifest.sha256Checksum,
              downloadedBytes = existingBytes,
              totalBytes = expectedSize,
              status = "FAILED",
              posterUrl = posterUrl,
              speedBytesPerSec = 0L,
              errorMessage = "Server responded HTTP ${response.code}",
            )
            Result.failure()
          }
        }

        val append = response.code == 206 && existingBytes > 0L
        val responseBody = response.body ?: return@use Result.retry()
        val totalBytes = if (expectedSize > 0L) {
          expectedSize
        } else {
          val len = responseBody.contentLength()
          if (len > 0L) (if (append) existingBytes + len else len) else 0L
        }

        var downloaded = if (append) existingBytes else 0L
        var lastUiUpdateMs = 0L
        var speedWindowStartMs = System.currentTimeMillis()
        var speedWindowStartBytes = downloaded
        var currentSpeedBps = 0L
        val buffer = ByteArray(256 * 1024)

        responseBody.byteStream().use { input ->
          BufferedOutputStream(FileOutputStream(partFile, append), 256 * 1024).use { output ->
            while (true) {
              if (isStopped) {
                output.flush()
                throw CancellationException("Download paused or cancelled")
              }
              val read = input.read(buffer)
              if (read == -1) break
              output.write(buffer, 0, read)
              downloaded += read

              val now = System.currentTimeMillis()
              val elapsedMs = (now - speedWindowStartMs).coerceAtLeast(1L)
              if (elapsedMs >= 1_000L) {
                currentSpeedBps = ((downloaded - speedWindowStartBytes) * 1_000L) / elapsedMs
                speedWindowStartMs = now
                speedWindowStartBytes = downloaded
              }
              if (now - lastUiUpdateMs >= 450L) {
                lastUiUpdateMs = now
                val pct = if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99) else 0
                upsertRecord(
                  movieId = movieId,
                  title = movieTitle,
                  localFilePath = partFile.absolutePath,
                  checksum = manifest.sha256Checksum,
                  downloadedBytes = downloaded,
                  totalBytes = totalBytes,
                  status = "DOWNLOADING",
                  posterUrl = posterUrl,
                  speedBytesPerSec = currentSpeedBps.coerceAtLeast(0L),
                  errorMessage = "",
                )
                setForeground(createForegroundInfo(movieId, movieTitle, pct, currentSpeedBps))
              }
            }
            output.flush()
          }
        }

        if (manifest.sha256Checksum.isNotBlank()) {
          val actualDigest = computeSha256(partFile)
          if (!actualDigest.equals(manifest.sha256Checksum, ignoreCase = true)) {
            partFile.delete()
            upsertRecord(
              movieId = movieId,
              title = movieTitle,
              localFilePath = "",
              checksum = manifest.sha256Checksum,
              downloadedBytes = 0L,
              totalBytes = totalBytes,
              status = "FAILED",
              posterUrl = posterUrl,
              speedBytesPerSec = 0L,
              errorMessage = "File verification failed. Please retry.",
            )
            return@use Result.failure()
          }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }

        val finalSize = finalFile.length()
        upsertRecord(
          movieId = movieId,
          title = movieTitle,
          localFilePath = finalFile.absolutePath,
          checksum = manifest.sha256Checksum,
          downloadedBytes = finalSize,
          totalBytes = finalSize,
          status = "COMPLETED",
          posterUrl = posterUrl,
          speedBytesPerSec = 0L,
          errorMessage = "",
        )

        enqueueDownloadCompletedAnalytics(movieId)

        postStatusNotification(
          movieId = movieId,
          title = "Download complete",
          body = "$movieTitle is ready to watch offline.",
          deepLinkUri = "movieorbit://downloads",
        )
        Result.success()
      }
    } catch (_: CancellationException) {
      // Only mark PAUSED if the record was not already deleted by cancelDownload()
      val currentRecord = runCatching { db.downloadRecordDao().findByMovieId(movieId) }.getOrNull()
      if (currentRecord != null && partFile.exists()) {
        upsertRecord(
          movieId = movieId,
          title = movieTitle,
          localFilePath = partFile.absolutePath,
          checksum = manifest.sha256Checksum,
          downloadedBytes = partFile.length(),
          totalBytes = maxOf(expectedSize, currentRecord.totalBytes),
          status = "PAUSED",
          posterUrl = posterUrl,
          speedBytesPerSec = 0L,
          errorMessage = "Paused",
        )
      }
      Result.failure()
    } catch (e: Exception) {
      val currentRecord = runCatching { db.downloadRecordDao().findByMovieId(movieId) }.getOrNull()
      if (currentRecord != null) {
        upsertRecord(
          movieId = movieId,
          title = movieTitle,
          localFilePath = if (partFile.exists()) partFile.absolutePath else "",
          checksum = manifest.sha256Checksum,
          downloadedBytes = if (partFile.exists()) partFile.length() else 0L,
          totalBytes = maxOf(expectedSize, currentRecord.totalBytes),
          status = "PAUSED",
          posterUrl = posterUrl,
          speedBytesPerSec = 0L,
          errorMessage = e.message?.take(120) ?: "Connection interrupted, waiting to resume",
        )
      }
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
    posterUrl: String?,
    speedBytesPerSec: Long,
    errorMessage: String,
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
        posterUrl = posterUrl,
        speedBytesPerSec = speedBytesPerSec,
        errorMessage = errorMessage,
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
      val buf = ByteArray(256 * 1024)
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

  private fun createForegroundInfo(
    movieId: String,
    title: String,
    progressPercent: Int,
    speedBytesPerSec: Long,
  ): ForegroundInfo {
    val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
    val openIntent = PendingIntent.getActivity(
      applicationContext,
      movieId.hashCode(),
      Intent(Intent.ACTION_VIEW, Uri.parse("movieorbit://downloads"), applicationContext, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val speedLabel = if (speedBytesPerSec > 0L) {
      val mbPerSec = speedBytesPerSec.toDouble() / (1024.0 * 1024.0)
      String.format(Locale.US, " · %.1f MB/s", mbPerSec)
    } else ""

    val notification = NotificationCompat.Builder(applicationContext, CHANNEL_DOWNLOADS)
      .setSmallIcon(R.drawable.ic_launcher_foreground)
      .setContentTitle("Downloading $title")
      .setContentText(
        if (progressPercent > 0) "$progressPercent% complete$speedLabel"
        else "Preparing offline download..."
      )
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .setProgress(100, progressPercent, progressPercent == 0)
      .addAction(0, "Pause", cancelIntent)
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
    const val KEY_POSTER_URL = "poster_url"
    private const val CHANNEL_DOWNLOADS = "movieorbit_downloads"
    private const val NOTIFICATION_BASE_ID = 42000
    private const val MIN_FREE_STORAGE_BUFFER_BYTES = 50L * 1024L * 1024L

    fun uniqueWorkName(movieId: String): String = "movieorbit_download_$movieId"

    fun enqueue(
      context: Context,
      movieId: String,
      title: String,
      wifiOnly: Boolean,
      posterUrl: String? = null,
    ) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresStorageNotLow(true)
        .build()
      val req = OneTimeWorkRequestBuilder<MovieDownloadWorker>()
        .setConstraints(constraints)
        .setInputData(
          workDataOf(
            KEY_MOVIE_ID to movieId,
            KEY_MOVIE_TITLE to title,
            KEY_POSTER_URL to posterUrl,
          )
        )
        .build()
      WorkManager.getInstance(context).enqueueUniqueWork(
        uniqueWorkName(movieId),
        ExistingWorkPolicy.REPLACE,
        req,
      )
    }

    fun cancel(context: Context, movieId: String) {
      WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(movieId))
    }
  }
}
