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
import androidx.work.BackoffPolicy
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
import com.example.data.local.NotificationEntity
import com.example.data.local.SyncOutboxEntity
import com.example.network.MovieOrbitNetworkClient
import com.example.security.DeviceCryptoVault
import com.example.sync.SyncOutboxWorker
import com.example.telegram.TdlibAuthStage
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
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONObject

object DownloadProgressFormatter {
  fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
      String.format(Locale.US, "%.2f GB", mb / 1024.0)
    } else {
      String.format(Locale.US, "%.1f MB", mb)
    }
  }

  fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return ""
    val kb = bytesPerSec.toDouble() / 1024.0
    return if (kb >= 1024.0) {
      String.format(Locale.US, " · %.1f MB/s", kb / 1024.0)
    } else {
      String.format(Locale.US, " · %.0f KB/s", kb)
    }
  }

  fun buildProgressText(
    downloadedBytes: Long,
    totalBytes: Long,
    progressPercent: Int,
    speedBytesPerSec: Long,
  ): String {
    val speedLabel = formatSpeed(speedBytesPerSec)
    return when {
      totalBytes > 0L ->
        "$progressPercent% · ${formatSize(downloadedBytes)} / ${formatSize(totalBytes)}$speedLabel"
      downloadedBytes > 0L ->
        "${formatSize(downloadedBytes)} downloaded$speedLabel"
      else -> "Preparing offline download..."
    }
  }

  fun buildCompletedText(totalBytes: Long): String =
    if (totalBytes > 0L) {
      "100% · ${formatSize(totalBytes)} saved for offline playback"
    } else {
      "100% · Ready to watch offline"
    }
}

/**
 * WorkManager foreground worker that downloads authorized MovieOrbit MP4s either directly via
 * TDLib's full-speed parallel DC pipeline or via the authenticated backend Byte-Range proxy.
 * Continues running in the background even when the app is closed, supports Wi-Fi + mobile data
 * by default (or Wi-Fi only when toggled by user), tracks live percentage + MB/total MB + speed,
 * and supports clean pause/resume from .part files.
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

    ensureNotificationChannels()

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

    val downloadsDir = File(applicationContext.filesDir, "offline_movies").apply { mkdirs() }
    val partFile = File(downloadsDir, "$movieId.mp4.part")
    val finalFile = File(downloadsDir, "$movieId.mp4")

    val preExistingBytes = if (partFile.exists()) partFile.length() else (existingDb?.downloadedBytes ?: 0L)
    val preTotalBytes = existingDb?.totalBytes ?: 0L
    val prePct = if (preTotalBytes > 0L) ((preExistingBytes * 100L) / preTotalBytes).toInt().coerceIn(0, 99) else 0

    // Promote immediately to ForegroundService (dataSync) so OS does not stop closed-app background work
    runCatching {
      setForeground(
        createForegroundInfo(
          movieId = movieId,
          title = movieTitle,
          progressPercent = prePct,
          downloadedBytes = preExistingBytes,
          totalBytes = preTotalBytes,
          speedBytesPerSec = 0L,
        )
      )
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
      cancelProgressNotification(movieId)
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
      cancelProgressNotification(movieId)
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

    // Ensure TDLib is hydrated even when worker starts in a fresh background process after app close
    if (!tdlibHost.isReady() && channelIdLong != null && manifest.deliveredMessageId > 0L) {
      val tdParams = cryptoVault.getTdlibParams()
        ?: runCatching { api.getTdlibParams().body() }
          .getOrNull()
          ?.takeIf { it.configured && it.apiId > 0 && it.apiHash.isNotBlank() }
          ?.let {
            cryptoVault.saveTdlibParams(it.apiId, it.apiHash)
            it.apiId to it.apiHash
          }
      if (tdParams != null) {
        val initOk = tdlibHost.initialize(tdParams.first, tdParams.second)
        if (initOk) {
          withTimeoutOrNull(4_000L) {
            tdlibHost.authStage.first { it is TdlibAuthStage.Ready || it is TdlibAuthStage.Error }
          }
        }
      }
    }

    return@withContext try {
      val startPct = if (expectedSize > 0L) ((existingBytes * 100L) / expectedSize).toInt().coerceIn(0, 99) else 0
      setForeground(
        createForegroundInfo(
          movieId = movieId,
          title = movieTitle,
          progressPercent = startPct,
          downloadedBytes = existingBytes,
          totalBytes = expectedSize,
          speedBytesPerSec = 0L,
        )
      )

      var lastNotifUpdateMs = 0L

      // Primary path: direct TDLib parallel MTProto download when device Telegram session is ready
      var tdlibHandled = false
      if (tdlibHost.isReady() && channelIdLong != null && manifest.deliveredMessageId > 0L) {
        try {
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
              val now = System.currentTimeMillis()
              if (now - lastNotifUpdateMs >= NOTIFICATION_UPDATE_INTERVAL_MS) {
                lastNotifUpdateMs = now
                setForeground(
                  createForegroundInfo(
                    movieId = movieId,
                    title = movieTitle,
                    progressPercent = pct,
                    downloadedBytes = downloaded,
                    totalBytes = total,
                    speedBytesPerSec = speedBps,
                  )
                )
              }
            },
          )
          tdlibHandled = true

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
              cancelProgressNotification(movieId)
              return@withContext Result.failure()
            }
          }

          if (finalFile.exists()) finalFile.delete()
          if (!partFile.renameTo(finalFile)) {
            partFile.copyTo(finalFile, overwrite = true)
            partFile.delete()
          }
          tdlibHost.deleteTdlibCacheFile(tdFile.fileId)

          val finalSize = finalFile.length()
          finalizeSuccess(
            movieId = movieId,
            movieTitle = movieTitle,
            finalFile = finalFile,
            checksum = manifest.sha256Checksum,
            finalSize = finalSize,
            posterUrl = posterUrl,
          )
          return@withContext Result.success()
        } catch (ce: CancellationException) {
          throw ce
        } catch (_: Exception) {
          if (tdlibHandled) throw IllegalStateException("TDLib finalization failed")
          // Fall through seamlessly to HTTP Byte-Range proxy fallback
        }
      }

      // HTTP Byte-Range fallback when TDLib is not directly authorized or unavailable
      val downloadClient = networkClient.okHttpClient.newBuilder()
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

      val currentPartBytes = if (partFile.exists()) partFile.length() else 0L
      val reqBuilder = Request.Builder().url(manifest.streamUrl)
      if (currentPartBytes > 0L) {
        reqBuilder.header("Range", "bytes=$currentPartBytes-")
      }

      downloadClient.newCall(reqBuilder.build()).execute().use { response ->
        if (!response.isSuccessful && response.code != 206) {
          return@use if (response.code in 500..599) Result.retry() else {
            upsertRecord(
              movieId = movieId,
              title = movieTitle,
              localFilePath = if (partFile.exists()) partFile.absolutePath else "",
              checksum = manifest.sha256Checksum,
              downloadedBytes = currentPartBytes,
              totalBytes = expectedSize,
              status = "FAILED",
              posterUrl = posterUrl,
              speedBytesPerSec = 0L,
              errorMessage = "Server responded HTTP ${response.code}",
            )
            cancelProgressNotification(movieId)
            Result.failure()
          }
        }

        val append = response.code == 206 && currentPartBytes > 0L
        val responseBody = response.body ?: return@use Result.retry()
        val totalBytes = if (expectedSize > 0L) {
          expectedSize
        } else {
          val len = responseBody.contentLength()
          if (len > 0L) (if (append) currentPartBytes + len else len) else 0L
        }

        var downloaded = if (append) currentPartBytes else 0L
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
                if (now - lastNotifUpdateMs >= NOTIFICATION_UPDATE_INTERVAL_MS) {
                  lastNotifUpdateMs = now
                  setForeground(
                    createForegroundInfo(
                      movieId = movieId,
                      title = movieTitle,
                      progressPercent = pct,
                      downloadedBytes = downloaded,
                      totalBytes = totalBytes,
                      speedBytesPerSec = currentSpeedBps.coerceAtLeast(0L),
                    )
                  )
                }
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
            cancelProgressNotification(movieId)
            return@use Result.failure()
          }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!partFile.renameTo(finalFile)) {
          partFile.copyTo(finalFile, overwrite = true)
          partFile.delete()
        }

        val finalSize = finalFile.length()
        finalizeSuccess(
          movieId = movieId,
          movieTitle = movieTitle,
          finalFile = finalFile,
          checksum = manifest.sha256Checksum,
          finalSize = finalSize,
          posterUrl = posterUrl,
        )
        Result.success()
      }
    } catch (_: CancellationException) {
      cancelProgressNotification(movieId)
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
      cancelProgressNotification(movieId)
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

  private suspend fun finalizeSuccess(
    movieId: String,
    movieTitle: String,
    finalFile: File,
    checksum: String,
    finalSize: Long,
    posterUrl: String?,
  ) {
    upsertRecord(
      movieId = movieId,
      title = movieTitle,
      localFilePath = finalFile.absolutePath,
      checksum = checksum,
      downloadedBytes = finalSize,
      totalBytes = finalSize,
      status = "COMPLETED",
      posterUrl = posterUrl,
      speedBytesPerSec = 0L,
      errorMessage = "",
    )
    cancelProgressNotification(movieId)
    enqueueDownloadCompletedAnalytics(movieId)

    val completedBody = DownloadProgressFormatter.buildCompletedText(finalSize)
    db.notificationDao().upsertAll(
      listOf(
        NotificationEntity(
          id = "dl_complete_$movieId",
          title = "Downloaded $movieTitle",
          body = completedBody,
          timestampLabel = "Just now",
          kind = "DOWNLOAD_COMPLETE",
          isUnread = true,
          targetMovieId = movieId,
          targetRoute = "movieorbit://downloads",
        )
      )
    )

    postStatusNotification(
      movieId = movieId,
      title = "Downloaded $movieTitle",
      body = completedBody,
      deepLinkUri = "movieorbit://downloads",
      useAlertsChannel = true,
    )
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

  private fun ensureNotificationChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_DOWNLOADS,
          "Offline Download Progress",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Live progress bar and MB downloaded for offline movies"
        }
      )
      manager.createNotificationChannel(
        NotificationChannel(
          CHANNEL_DOWNLOAD_ALERTS,
          "Download Completions",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Alerts when an offline movie download finishes or needs attention"
        }
      )
    }
  }

  private fun progressNotificationId(movieId: String): Int =
    NOTIFICATION_BASE_ID + (movieId.hashCode() and 0x7FFF)

  private fun cancelProgressNotification(movieId: String) {
    val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.cancel(progressNotificationId(movieId))
  }

  private fun createForegroundInfo(
    movieId: String,
    title: String,
    progressPercent: Int,
    downloadedBytes: Long,
    totalBytes: Long,
    speedBytesPerSec: Long,
  ): ForegroundInfo {
    val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
    val openIntent = PendingIntent.getActivity(
      applicationContext,
      movieId.hashCode(),
      Intent(Intent.ACTION_VIEW, Uri.parse("movieorbit://downloads"), applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val bodyText = DownloadProgressFormatter.buildProgressText(
      downloadedBytes = downloadedBytes,
      totalBytes = totalBytes,
      progressPercent = progressPercent,
      speedBytesPerSec = speedBytesPerSec,
    )
    val indeterminate = totalBytes <= 0L && downloadedBytes == 0L

    val builder = NotificationCompat.Builder(applicationContext, CHANNEL_DOWNLOADS)
      .setSmallIcon(R.drawable.ic_movieorbit_emblem)
      .setContentTitle("Downloading $title")
      .setContentText(bodyText)
      .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
      .addAction(0, "Pause", cancelIntent)

    if (totalBytes > 0L || downloadedBytes > 0L) {
      builder.setSubText("$progressPercent%")
    }

    val notification = builder.build()
    val notificationId = progressNotificationId(movieId)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
      ForegroundInfo(notificationId, notification)
    }
  }

  private fun postStatusNotification(
    movieId: String,
    title: String,
    body: String,
    deepLinkUri: String,
    useAlertsChannel: Boolean = false,
  ) {
    val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val openIntent = PendingIntent.getActivity(
      applicationContext,
      (movieId + "_done").hashCode(),
      Intent(Intent.ACTION_VIEW, Uri.parse(deepLinkUri), applicationContext, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val channelId = if (useAlertsChannel) CHANNEL_DOWNLOAD_ALERTS else CHANNEL_DOWNLOADS
    val notification = NotificationCompat.Builder(applicationContext, channelId)
      .setSmallIcon(R.drawable.ic_movieorbit_emblem)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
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
    private const val CHANNEL_DOWNLOAD_ALERTS = "movieorbit_download_alerts"
    private const val NOTIFICATION_BASE_ID = 42000
    private const val MIN_FREE_STORAGE_BUFFER_BYTES = 50L * 1024L * 1024L
    private const val NOTIFICATION_UPDATE_INTERVAL_MS = 650L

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
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
        .addTag("movieorbit_download")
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
