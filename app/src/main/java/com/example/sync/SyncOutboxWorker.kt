package com.example.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MovieOrbitApplication
import com.example.data.MovieOrbitSessionStore
import com.example.data.local.MovieOrbitDatabase
import com.example.network.AdEventRequestDto
import com.example.network.AnalyticsEventRequestDto
import com.example.network.MovieOrbitNetworkClient
import com.example.network.PreferencesDto
import com.example.network.ProgressPutRequestDto
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SyncOutboxWorker(
  appContext: Context,
  workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

  override suspend fun doWork(): Result {
    val app = applicationContext as MovieOrbitApplication
    val db = MovieOrbitDatabase.getInstance(applicationContext)
    val sessionStore = MovieOrbitSessionStore(applicationContext)
    val outboxDao = db.syncOutboxDao()
    val pending = outboxDao.listPending()
    if (pending.isEmpty()) return Result.success()

    val token = app.cryptoVault.getAccessToken()
    if (token.isNullOrBlank()) {
      return Result.success()
    }

    val apiUrl = sessionStore.apiBaseUrl.first()
    val api = MovieOrbitNetworkClient(app.cryptoVault).serviceFor(apiUrl)

    var shouldRetry = false
    for (item in pending) {
      try {
        val json = if (item.payloadJson.isNotBlank()) JSONObject(item.payloadJson) else JSONObject()
        val response = when (item.operationType) {
          OP_FAVORITE_ADD -> api.addFavorite(item.targetId)
          OP_FAVORITE_REMOVE -> api.removeFavorite(item.targetId)
          OP_PROGRESS_UPDATE -> api.updateWatchProgress(
            movieId = item.targetId,
            body = ProgressPutRequestDto(
              positionMs = json.optLong("positionMs", 0L),
              durationMs = json.optLong("durationMs", 0L),
              completed = json.optBoolean("completed", false),
              clientUpdatedAt = item.clientUpdatedAtIso,
            ),
          )
          OP_HISTORY_CLEAR -> api.clearHistory()
          OP_NOTIF_READ -> api.markNotificationRead(item.targetId)
          OP_NOTIF_READ_ALL -> api.markAllNotificationsRead()
          OP_PREFS_UPDATE -> {
            val prefs = sessionStore.userPreferences.first()
            api.updatePreferences(
              PreferencesDto(
                favoriteGenres = prefs.favoriteGenres.toList(),
                preferredLanguages = prefs.preferredLanguages.toList(),
                playbackQuality = prefs.playbackQuality,
                wifiOnlyDownloads = prefs.wifiOnlyDownloads,
                notificationsEnabled = prefs.notificationsEnabled,
                recommendationsConsent = prefs.recommendationsConsent,
                analyticsConsent = prefs.analyticsConsent,
                appLanguage = prefs.appLanguage,
                clientUpdatedAt = item.clientUpdatedAtIso,
              )
            )
          }
          OP_ANALYTICS_EVENT -> api.recordAnalyticsEvent(
            AnalyticsEventRequestDto(
              eventId = item.id,
              movieId = item.targetId,
              sessionId = json.optString("sessionId", ""),
              eventType = json.optString("eventType", "MOVIE_VIEW"),
              watchedMs = json.optLong("watchedMs", 0L),
              completionPercent = json.optInt("completionPercent", 0),
            )
          )
          OP_AD_EVENT -> api.recordAdEvent(
            AdEventRequestDto(
              idempotencyKey = item.id,
              campaignId = json.optString("campaignId", ""),
              movieId = item.targetId,
              sessionId = json.optString("sessionId", ""),
              slotIndex = json.optInt("slotIndex", 0),
              eventType = json.optString("eventType", "IMPRESSION"),
            )
          )
          else -> null
        }

        if (response == null || response.isSuccessful || response.code() in 400..499) {
          outboxDao.remove(item.id)
        } else {
          outboxDao.incrementRetry(item.id)
          shouldRetry = true
        }
      } catch (_: Exception) {
        outboxDao.incrementRetry(item.id)
        shouldRetry = true
      }
    }

    return if (shouldRetry) Result.retry() else Result.success()
  }

  companion object {
    const val OP_FAVORITE_ADD = "FAVORITE_ADD"
    const val OP_FAVORITE_REMOVE = "FAVORITE_REMOVE"
    const val OP_PROGRESS_UPDATE = "PROGRESS_UPDATE"
    const val OP_HISTORY_CLEAR = "HISTORY_CLEAR"
    const val OP_PREFS_UPDATE = "PREFS_UPDATE"
    const val OP_NOTIF_READ = "NOTIF_READ"
    const val OP_NOTIF_READ_ALL = "NOTIF_READ_ALL"
    const val OP_ANALYTICS_EVENT = "ANALYTICS_EVENT"
    const val OP_AD_EVENT = "AD_EVENT"

    private const val UNIQUE_WORK_NAME = "movieorbit_sync_outbox"

    fun enqueue(context: Context) {
      val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

      val req = OneTimeWorkRequestBuilder<SyncOutboxWorker>()
        .setConstraints(constraints)
        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
        .build()

      WorkManager.getInstance(context)
        .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }
  }
}
