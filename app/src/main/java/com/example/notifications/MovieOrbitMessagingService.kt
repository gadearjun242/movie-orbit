package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.MainActivity
import com.example.R
import com.example.data.MovieOrbitSessionStore
import com.example.data.local.EntityMappers
import com.example.data.local.EntityMappers.toEntity
import com.example.data.local.MovieOrbitDatabase
import com.example.data.local.NotificationEntity
import com.example.model.NotificationKind
import com.example.network.DeviceRegisterRequestDto
import com.example.network.MovieOrbitNetworkClient
import com.example.security.DeviceCryptoVault
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

object NotificationDeepLinkRouter {
  fun resolveDeepLink(kind: String?, targetMovieId: String?, targetRoute: String?): String {
    val cleanMovieId = targetMovieId?.trim()?.takeIf { it.isNotBlank() }
    if (cleanMovieId != null) return "movieorbit://movie/$cleanMovieId"

    val cleanRoute = targetRoute?.trim()?.takeIf { it.isNotBlank() }
    if (cleanRoute != null && cleanRoute.startsWith("movieorbit://")) return cleanRoute

    return when (EntityMappers.parseNotificationKind(kind, hasMovieTarget = false)) {
      NotificationKind.DOWNLOAD_COMPLETE -> "movieorbit://downloads"
      NotificationKind.TELEGRAM_ACCOUNT -> "movieorbit://telegram"
      NotificationKind.FAVORITE_UPDATE -> "movieorbit://favorites"
      NotificationKind.NEW_MOVIE,
      NotificationKind.RECOMMENDATION,
      NotificationKind.ANNOUNCEMENT -> "movieorbit://notifications"
    }
  }
}

/**
 * Handles Firebase Cloud Messaging token rotation and incoming push notifications across all
 * notification types (NEW_MOVIE, FAVORITE_UPDATE, TELEGRAM_ACCOUNT, DOWNLOAD_COMPLETE,
 * RECOMMENDATION, ANNOUNCEMENT, or Firebase Console notification payloads), persisting them
 * into Room and deep-linking directly to the target MovieOrbit destination.
 */
class MovieOrbitMessagingService : FirebaseMessagingService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    serviceScope.launch {
      val sessionStore = MovieOrbitSessionStore(applicationContext)
      val prefs = sessionStore.userPreferences.first()
      FcmTopicManager.syncTopicsAndFetchToken(applicationContext, prefs.notificationsEnabled)

      val vault = DeviceCryptoVault(applicationContext)
      if (vault.getAccessToken().isNullOrBlank()) return@launch
      val baseUrl = sessionStore.apiBaseUrl.first()
      val deviceId = vault.getOrCreateDeviceId()
      runCatching {
        MovieOrbitNetworkClient(vault).serviceFor(baseUrl).registerDevice(
          DeviceRegisterRequestDto(deviceId = deviceId, fcmToken = token)
        )
      }
    }
  }

  override fun onMessageReceived(message: RemoteMessage) {
    super.onMessageReceived(message)
    val data = message.data
    val remoteNotif = message.notification

    val targetMovieId = (data["targetMovieId"] ?: data["movieId"] ?: data["movie_id"])
      ?.trim()
      ?.takeIf { it.isNotBlank() }
    val targetRoute = (data["targetRoute"] ?: data["route"] ?: data["deepLink"])
      ?.trim()
      ?.takeIf { it.isNotBlank() }
    val rawKind = data["kind"] ?: data["type"] ?: data["notificationType"]
    val parsedKind = EntityMappers.parseNotificationKind(rawKind, hasMovieTarget = targetMovieId != null)

    val title = data["title"]?.takeIf { it.isNotBlank() }
      ?: remoteNotif?.title?.takeIf { it.isNotBlank() }
      ?: defaultTitleForKind(parsedKind)
    val body = data["body"]?.takeIf { it.isNotBlank() }
      ?: remoteNotif?.body?.takeIf { it.isNotBlank() }
      ?: ""
    val notificationId = (data["notificationId"] ?: data["id"] ?: message.messageId)
      ?.takeIf { it.isNotBlank() }
      ?: "fcm_${UUID.randomUUID()}"
    val imageUrl = (data["imageUrl"] ?: data["posterUrl"] ?: remoteNotif?.imageUrl?.toString())
      ?.trim()
      ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }

    val deepLink = NotificationDeepLinkRouter.resolveDeepLink(parsedKind.name, targetMovieId, targetRoute)

    serviceScope.launch {
      val db = MovieOrbitDatabase.getInstance(applicationContext)
      db.notificationDao().upsertAll(
        listOf(
          NotificationEntity(
            id = notificationId,
            title = title,
            body = body,
            timestampLabel = "Just now",
            kind = parsedKind.name,
            isUnread = true,
            targetMovieId = targetMovieId,
            targetRoute = deepLink,
          )
        )
      )

      // Pre-fetch movie details on NEW_MOVIE/RECOMMENDATION so tapping opens full screen immediately
      if (targetMovieId != null &&
        (parsedKind == NotificationKind.NEW_MOVIE || parsedKind == NotificationKind.RECOMMENDATION)
      ) {
        withTimeoutOrNull(3_000L) {
          runCatching {
            val sessionStore = MovieOrbitSessionStore(applicationContext)
            val baseUrl = sessionStore.apiBaseUrl.first()
            val vault = DeviceCryptoVault(applicationContext)
            val res = MovieOrbitNetworkClient(vault).serviceFor(baseUrl).getMovieDetails(targetMovieId)
            val detail = res.body()
            if (res.isSuccessful && detail != null) {
              db.movieDao().upsertAll(listOf(detail.movie.toEntity()) + detail.related.map { it.toEntity() })
            }
          }
        }
      }

      val prefs = MovieOrbitSessionStore(applicationContext).userPreferences.first()
      if (!prefs.notificationsEnabled) return@launch

      ensureChannels()
      val (channelId, priority) = channelAndPriorityForKind(parsedKind)

      val posterBitmap = if (imageUrl != null) {
        withTimeoutOrNull(2_500L) { fetchNotificationBitmap(imageUrl) }
      } else {
        null
      }

      val pendingIntent = PendingIntent.getActivity(
        applicationContext,
        notificationId.hashCode(),
        Intent(Intent.ACTION_VIEW, Uri.parse(deepLink), applicationContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      val builder = NotificationCompat.Builder(applicationContext, channelId)
        .setSmallIcon(R.drawable.ic_movieorbit_emblem)
        .setColor(ContextCompat.getColor(applicationContext, R.color.mo_orange_primary))
        .setContentTitle(title)
        .setContentText(body)
        .setPriority(priority)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)

      if (posterBitmap != null) {
        builder
          .setLargeIcon(posterBitmap)
          .setStyle(
            NotificationCompat.BigPictureStyle()
              .bigPicture(posterBitmap)
              .bigLargeIcon(null as Bitmap?)
              .setSummaryText(body)
          )
      } else if (body.isNotBlank()) {
        builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
      }

      val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.notify(notificationId.hashCode(), builder.build())
    }
  }

  private suspend fun fetchNotificationBitmap(url: String): Bitmap? {
    return runCatching {
      val loader = ImageLoader(applicationContext)
      val req = ImageRequest.Builder(applicationContext)
        .data(url)
        .allowHardware(false)
        .build()
      val result = loader.execute(req)
      if (result is SuccessResult) {
        (result.drawable as? BitmapDrawable)?.bitmap
      } else {
        null
      }
    }.getOrNull()
  }

  private fun defaultTitleForKind(kind: NotificationKind): String = when (kind) {
    NotificationKind.NEW_MOVIE -> "New Movie Added"
    NotificationKind.FAVORITE_UPDATE -> "Favorite Update"
    NotificationKind.TELEGRAM_ACCOUNT -> "Account & Channel Notice"
    NotificationKind.DOWNLOAD_COMPLETE -> "Download Complete"
    NotificationKind.RECOMMENDATION -> "Recommended For You"
    NotificationKind.ANNOUNCEMENT -> "MovieOrbit Announcement"
  }

  private fun channelAndPriorityForKind(kind: NotificationKind): Pair<String, Int> = when (kind) {
    NotificationKind.NEW_MOVIE -> CHANNEL_NEW_MOVIES to NotificationCompat.PRIORITY_HIGH
    NotificationKind.DOWNLOAD_COMPLETE -> CHANNEL_DOWNLOAD_ALERTS to NotificationCompat.PRIORITY_DEFAULT
    NotificationKind.TELEGRAM_ACCOUNT -> CHANNEL_ACCOUNT to NotificationCompat.PRIORITY_HIGH
    NotificationKind.FAVORITE_UPDATE,
    NotificationKind.RECOMMENDATION,
    NotificationKind.ANNOUNCEMENT -> CHANNEL_UPDATES to NotificationCompat.PRIORITY_DEFAULT
  }

  private fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.createNotificationChannels(
        listOf(
          NotificationChannel(
            CHANNEL_NEW_MOVIES,
            "New Movies & Releases",
            NotificationManager.IMPORTANCE_HIGH,
          ).apply {
            description = "Instant alerts when new movies are published to MovieOrbit"
          },
          NotificationChannel(
            CHANNEL_DOWNLOAD_ALERTS,
            "Download Completions",
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = "Alerts when offline movie downloads finish"
          },
          NotificationChannel(
            CHANNEL_ACCOUNT,
            "Account & Channel Alerts",
            NotificationManager.IMPORTANCE_HIGH,
          ).apply {
            description = "Telegram channel status and account security alerts"
          },
          NotificationChannel(
            CHANNEL_UPDATES,
            "Recommendations & Announcements",
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = "Personalized movie picks and administrator broadcasts"
          },
        )
      )
    }
  }

  companion object {
    const val CHANNEL_NEW_MOVIES = "movieorbit_new_movies"
    const val CHANNEL_DOWNLOAD_ALERTS = "movieorbit_download_alerts"
    const val CHANNEL_ACCOUNT = "movieorbit_account"
    const val CHANNEL_UPDATES = "movieorbit_updates"
  }
}
