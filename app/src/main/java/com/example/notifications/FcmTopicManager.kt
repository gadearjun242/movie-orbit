package com.example.notifications

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

object FcmTopicManager {
  const val TOPIC_ALL = "movieorbit_all"
  const val TOPIC_NEW_MOVIES = "movieorbit_new_movies"
  const val TOPIC_RECOMMENDATIONS = "movieorbit_recommendations"

  fun isFirebaseConfigured(context: Context): Boolean {
    return runCatching {
      if (FirebaseApp.getApps(context).isNotEmpty()) {
        true
      } else {
        FirebaseApp.initializeApp(context) != null
      }
    }.getOrDefault(false)
  }

  suspend fun syncTopicsAndFetchToken(
    context: Context,
    notificationsEnabled: Boolean,
  ): String? {
    if (!isFirebaseConfigured(context)) return null
    val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull() ?: return null

    val topics = listOf(TOPIC_ALL, TOPIC_NEW_MOVIES, TOPIC_RECOMMENDATIONS)
    topics.forEach { topic ->
      runCatching {
        if (notificationsEnabled) {
          messaging.subscribeToTopic(topic).await()
        } else {
          messaging.unsubscribeFromTopic(topic).await()
        }
      }
    }

    return if (notificationsEnabled) {
      runCatching { messaging.token.await() }.getOrNull()?.takeIf { it.isNotBlank() }
    } else {
      null
    }
  }
}
