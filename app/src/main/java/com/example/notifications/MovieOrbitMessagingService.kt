package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.MovieOrbitSessionStore
import com.example.data.local.MovieOrbitDatabase
import com.example.data.local.NotificationEntity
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

/**
 * Handles Firebase Cloud Messaging token rotation and incoming push notifications,
 * persisting them into Room and deep-linking directly to the target MovieOrbit destination
 * whether the app is closed, backgrounded, or active.
 */
class MovieOrbitMessagingService : FirebaseMessagingService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onNewToken(token: String) {
    super.onNewToken(token)
    serviceScope.launch {
      val vault = DeviceCryptoVault(applicationContext)
      if (vault.getAccessToken().isNullOrBlank()) return@launch
      val sessionStore = MovieOrbitSessionStore(applicationContext)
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
    val title = data["title"] ?: message.notification?.title ?: "MovieOrbit Update"
    val body = data["body"] ?: message.notification?.body ?: ""
    val kind = data["kind"] ?: "NEW_MOVIE"
    val targetMovieId = data["targetMovieId"]?.takeIf { it.isNotBlank() }
    val targetRoute = data["targetRoute"]?.takeIf { it.isNotBlank() }
    val notificationId = data["notificationId"]?.takeIf { it.isNotBlank() } ?: "fcm_${UUID.randomUUID()}"

    val deepLink = resolveDeepLink(kind, targetMovieId, targetRoute)

    serviceScope.launch {
      val db = MovieOrbitDatabase.getInstance(applicationContext)
      db.notificationDao().upsertAll(
        listOf(
          NotificationEntity(
            id = notificationId,
            title = title,
            body = body,
            timestampLabel = "Just now",
            kind = kind,
            isUnread = true,
            targetMovieId = targetMovieId,
            targetRoute = deepLink,
          )
        )
      )

      val prefs = MovieOrbitSessionStore(applicationContext).userPreferences.first()
      if (!prefs.notificationsEnabled) return@launch

      ensureChannel()
      val pendingIntent = PendingIntent.getActivity(
        applicationContext,
        notificationId.hashCode(),
        Intent(Intent.ACTION_VIEW, Uri.parse(deepLink), applicationContext, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

      val built = NotificationCompat.Builder(applicationContext, CHANNEL_UPDATES)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setContentTitle(title)
        .setContentText(body)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

      val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      manager.notify(notificationId.hashCode(), built)
    }
  }

  private fun resolveDeepLink(kind: String, targetMovieId: String?, targetRoute: String?): String {
    if (!targetMovieId.isNullOrBlank()) return "movieorbit://movie/$targetMovieId"
    if (!targetRoute.isNullOrBlank() && targetRoute.startsWith("movieorbit://")) return targetRoute
    return when (kind) {
      "DOWNLOAD_COMPLETE" -> "movieorbit://history"
      "TELEGRAM_ACCOUNT" -> "movieorbit://telegram"
      else -> "movieorbit://notifications"
    }
  }

  private fun ensureChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel = NotificationChannel(
        CHANNEL_UPDATES,
        "Movies & Account Updates",
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = "New movies, recommendations, and MovieOrbit account notices"
      }
      manager.createNotificationChannel(channel)
    }
  }

  companion object {
    private const val CHANNEL_UPDATES = "movieorbit_updates"
  }
}
