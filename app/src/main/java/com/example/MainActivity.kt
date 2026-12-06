package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.MovieOrbitRepository
import com.example.data.MovieOrbitSessionStore
import com.example.ui.MovieOrbitApp
import com.example.ui.MovieOrbitViewModel
import com.example.ui.theme.MovieOrbitTheme

class MainActivity : ComponentActivity() {
  private var pendingDeepLinkUri by mutableStateOf<Uri?>(null)

  private val viewModel: MovieOrbitViewModel by viewModels {
    val app = application as MovieOrbitApplication
    val sessionStore = MovieOrbitSessionStore(applicationContext)
    val repository = MovieOrbitRepository(
      appContext = applicationContext,
      sessionStore = sessionStore,
      cryptoVault = app.cryptoVault,
    )
    MovieOrbitViewModel.Factory(repository = repository, sessionStore = sessionStore)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    pendingDeepLinkUri = intent?.data
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      MovieOrbitTheme {
        MovieOrbitApp(
          viewModel = viewModel,
          pendingDeepLinkUri = pendingDeepLinkUri,
          onDeepLinkConsumed = { pendingDeepLinkUri = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    pendingDeepLinkUri = intent.data
  }
}
