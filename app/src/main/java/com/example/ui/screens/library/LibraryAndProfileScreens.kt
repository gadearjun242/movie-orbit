package com.example.ui.screens.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.Movie
import com.example.model.PersonalChannelInfo
import com.example.model.PersonalChannelState
import com.example.model.UserPreferences
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.ui.components.MovieOrbitBrandTopBar
import com.example.ui.components.MovieOrbitConfirmationDialog
import com.example.ui.components.MovieOrbitEmptyState
import com.example.ui.components.MovieOrbitFilterChip
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MoviePosterCard
import com.example.ui.components.OrbitPosterArtwork
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoError
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSuccess
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import com.example.ui.theme.MoWarning

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
  favorites: List<Movie>,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
  onSearchClick: () -> Unit,
  onMovieClick: (String) -> Unit,
  onFavoriteToggle: (String) -> Unit,
  onDiscoverMoviesClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var sortByTitle by remember { mutableStateOf(false) }
  val sorted = remember(favorites, sortByTitle) {
    if (sortByTitle) favorites.sortedBy { it.title } else favorites
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    MovieOrbitBrandTopBar(onSearchClick = onSearchClick)

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text("Favorites", style = MaterialTheme.typography.displaySmall, color = MoTextPrimary)
      Text("${favorites.size} saved", style = MaterialTheme.typography.bodyMedium, color = MoTextSecondary)
    }

    Spacer(modifier = Modifier.height(14.dp))

    Row(
      modifier = Modifier.padding(horizontal = 20.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      MovieOrbitFilterChip(
        label = "Recently added",
        selected = !sortByTitle,
        onClick = { sortByTitle = false },
      )
      MovieOrbitFilterChip(
        label = "Title",
        selected = sortByTitle,
        onClick = { sortByTitle = true },
      )
    }

    Spacer(modifier = Modifier.height(12.dp))
    HorizontalDivider(color = MoBorderSubtle, modifier = Modifier.padding(horizontal = 20.dp))

    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = onRefresh,
      modifier = Modifier.fillMaxSize(),
    ) {
      if (sorted.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
          contentAlignment = Alignment.Center,
        ) {
          MovieOrbitEmptyState(
            icon = Icons.Filled.FavoriteBorder,
            title = "Your favorites live here",
            subtitle = "Tap the heart on any movie to save it for later.",
            primaryCtaLabel = "Discover movies",
            onPrimaryCtaClick = onDiscoverMoviesClick,
          )
        }
      } else {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val columns = if (maxWidth >= 600.dp) 3 else 2
          LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            items(sorted, key = { it.id }, contentType = { "poster_card" }) { movie ->
              MoviePosterCard(
                movie = movie,
                onClick = { onMovieClick(movie.id) },
                onFavoriteToggle = { onFavoriteToggle(movie.id) },
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  profile: UserProfile,
  channelInfo: PersonalChannelInfo,
  hasUnreadNotifications: Boolean,
  activeDownloadsCount: Int = 0,
  isRefreshing: Boolean = false,
  onRefresh: () -> Unit = {},
  onSearchClick: () -> Unit,
  onTelegramAccountClick: () -> Unit,
  onDownloadsClick: () -> Unit = {},
  onWatchHistoryClick: () -> Unit,
  onPreferencesClick: () -> Unit,
  onNotificationsClick: () -> Unit,
  onSettingsClick: () -> Unit,
  onHelpSupportClick: () -> Unit,
  onAboutClick: () -> Unit,
  onSignInClick: () -> Unit,
  onConfirmSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showSignOutDialog by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(MoBackground),
  ) {
    MovieOrbitBrandTopBar(onSearchClick = onSearchClick)

    PullToRefreshBox(
      isRefreshing = isRefreshing,
      onRefresh = onRefresh,
      modifier = Modifier.fillMaxSize(),
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
      Text("Profile", style = MaterialTheme.typography.displaySmall, color = MoTextPrimary)

      // User Header Card
      Surface(
        onClick = { if (!profile.isSignedIn) onSignInClick() else onTelegramAccountClick() },
        shape = RoundedCornerShape(20.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(18.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Box(
            modifier = Modifier
              .size(60.dp)
              .clip(CircleShape)
              .background(MoSurfaceSecondary)
              .border(2.dp, MoOrangePrimary, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Filled.Person, contentDescription = null, tint = MoTextPrimary, modifier = Modifier.size(28.dp))
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(profile.displayName, style = MaterialTheme.typography.titleLarge, color = MoTextPrimary)
            Spacer(modifier = Modifier.height(2.dp))
            Text(profile.username, style = MaterialTheme.typography.bodyMedium, color = MoTextSecondary)
          }
        }
      }

      // Personal Telegram Channel Status Card
      Surface(
        onClick = onTelegramAccountClick,
        shape = RoundedCornerShape(20.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("profile_telegram_status_card"),
      ) {
        Row(
          modifier = Modifier.padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          val connected = channelInfo.state == PersonalChannelState.CONNECTED
          Box(
            modifier = Modifier
              .size(44.dp)
              .clip(CircleShape)
              .background((if (connected) MoSuccess else MoWarning).copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Filled.CheckCircle,
              contentDescription = null,
              tint = if (connected) MoSuccess else MoWarning,
              modifier = Modifier.size(22.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (connected) "Telegram connected" else "Personal channel not set up",
              style = MaterialTheme.typography.titleMedium,
              color = MoTextPrimary,
            )
            Text(
              text = if (connected) channelInfo.channelTitle else "Tap to connect your private MovieOrbit channel",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextSecondary,
            )
          }
          Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MoTextSecondary)
        }
      }

      // Grouped Menu List
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column {
          ProfileMenuRow(
            icon = Icons.Filled.Download,
            title = "Downloads",
            showBadgeDot = activeDownloadsCount > 0,
            onClick = onDownloadsClick,
          )
          HorizontalDivider(color = MoBorderSubtle)
          ProfileMenuRow(icon = Icons.Filled.History, title = "Watch history", onClick = onWatchHistoryClick)
          HorizontalDivider(color = MoBorderSubtle)
          ProfileMenuRow(icon = Icons.Filled.Tune, title = "My preferences", onClick = onPreferencesClick)
          HorizontalDivider(color = MoBorderSubtle)
          ProfileMenuRow(
            icon = Icons.Filled.Notifications,
            title = "Notifications",
            showBadgeDot = hasUnreadNotifications,
            onClick = onNotificationsClick,
          )
          HorizontalDivider(color = MoBorderSubtle)
          ProfileMenuRow(icon = Icons.Filled.Settings, title = "Settings", onClick = onSettingsClick)
          HorizontalDivider(color = MoBorderSubtle)
          ProfileMenuRow(icon = Icons.AutoMirrored.Rounded.HelpOutline, title = "Help & support", onClick = onHelpSupportClick)
          HorizontalDivider(color = MoBorderSubtle)
          ProfileMenuRow(icon = Icons.Filled.Info, title = "About MovieOrbit", onClick = onAboutClick)
        }
      }

      if (profile.isSignedIn) {
        Surface(
          onClick = { showSignOutDialog = true },
          shape = CircleShape,
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = MoError, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sign out", style = MaterialTheme.typography.labelLarge, color = MoError)
          }
        }
      } else {
        MovieOrbitPrimaryButton(
          text = "Sign in with Telegram",
          onClick = onSignInClick,
          modifier = Modifier.fillMaxWidth(),
        )
      }

        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }

  if (showSignOutDialog) {
    MovieOrbitConfirmationDialog(
      icon = Icons.AutoMirrored.Filled.Logout,
      title = "Sign out of MovieOrbit?",
      message = "You'll need to sign in with Telegram again to access your personal MovieOrbit channel on this device.",
      confirmLabel = "Sign out",
      onConfirm = {
        showSignOutDialog = false
        onConfirmSignOut()
      },
      onDismiss = { showSignOutDialog = false },
    )
  }
}

@Composable
private fun ProfileMenuRow(
  icon: ImageVector,
  title: String,
  showBadgeDot: Boolean = false,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clickable(onClick = onClick)
      .padding(horizontal = 18.dp, vertical = 16.dp)
      .testTag("profile_menu_${title.lowercase().replace(" ", "_")}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(22.dp))
    Spacer(modifier = Modifier.width(14.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary, modifier = Modifier.weight(1f))
    if (showBadgeDot) {
      Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(MoOrangePrimary))
      Spacer(modifier = Modifier.width(10.dp))
    }
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MoTextSecondary)
  }
}

@Composable
fun WatchHistoryScreen(
  history: List<WatchHistoryEntry>,
  downloads: List<DownloadRecord> = emptyList(),
  onBackClick: () -> Unit,
  onMovieClick: (String) -> Unit,
  onResumeClick: (String) -> Unit,
  onCancelDownload: (String) -> Unit = {},
  onClearHistory: () -> Unit,
  onDiscoverClick: () -> Unit,
) {
  var showClearDialog by remember { mutableStateOf(false) }
  val inProgress = remember(history) { history.firstOrNull { !it.isFinished } }
  val recentList = remember(history, inProgress) {
    if (inProgress != null) history.filterNot { it.movie.id == inProgress.movie.id } else history
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = "Watch history",
      onBackClick = onBackClick,
      trailingActionLabel = if (history.isNotEmpty()) "Clear" else null,
      onTrailingActionClick = { showClearDialog = true },
    )

    if (history.isEmpty() && downloads.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MovieOrbitEmptyState(
          icon = Icons.Filled.History,
          title = "No watch history yet",
          subtitle = "Movies you start watching or download for offline viewing will appear here.",
          primaryCtaLabel = "Explore movies",
          onPrimaryCtaClick = onDiscoverClick,
        )
      }
    } else {
      LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (downloads.isNotEmpty()) {
          item(key = "header_dl", contentType = "section_header") {
            Text("Offline downloads", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
          }
          items(downloads, key = { "dl_${it.movieId}" }, contentType = { "download_row" }) { dl ->
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = MoSurfaceRaised,
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(dl.title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                  val statusText = when (dl.status) {
                    DownloadStatus.QUEUED -> "Queued for download"
                    DownloadStatus.DOWNLOADING -> "Downloading · ${dl.progressPercent}%"
                    DownloadStatus.COMPLETED -> "Ready to watch offline"
                    DownloadStatus.PAUSED -> dl.errorMessage.ifBlank { "Paused · ${dl.progressPercent}%" }
                    DownloadStatus.FAILED -> "Download interrupted"
                  }
                  Text(statusText, style = MaterialTheme.typography.bodySmall, color = MoTextSecondary)
                  if (dl.status == DownloadStatus.DOWNLOADING || dl.status == DownloadStatus.QUEUED) {
                    LinearProgressIndicator(
                      progress = { (dl.progressPercent / 100f).coerceIn(0f, 1f) },
                      color = MoOrangePrimary,
                      trackColor = MoSurfaceSecondary,
                      modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                    )
                  }
                }
                if (dl.status == DownloadStatus.COMPLETED) {
                  MovieOrbitPrimaryButton(
                    text = "Play",
                    onClick = { onResumeClick(dl.movieId) },
                    modifier = Modifier.height(40.dp),
                  )
                }
                androidx.compose.material3.IconButton(onClick = { onCancelDownload(dl.movieId) }) {
                  Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove download", tint = MoTextSecondary)
                }
              }
            }
          }
        }
        if (inProgress != null) {
          item {
            Text("Continue watching", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = MoSurfaceRaised,
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                OrbitPosterArtwork(
                  title = inProgress.movie.title,
                  imageUrl = inProgress.movie.posterUrl,
                  modifier = Modifier
                    .size(width = 76.dp, height = 108.dp)
                    .clip(RoundedCornerShape(12.dp)),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                  Text(inProgress.movie.title, style = MaterialTheme.typography.titleLarge, color = MoTextPrimary)
                  val progress = if (inProgress.totalDurationMs > 0) {
                    (inProgress.watchedPositionMs.toFloat() / inProgress.totalDurationMs.toFloat()).coerceIn(0f, 1f)
                  } else 0f
                  LinearProgressIndicator(
                    progress = { progress },
                    color = MoOrangePrimary,
                    trackColor = MoSurfaceSecondary,
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),
                  )
                  MovieOrbitPrimaryButton(
                    text = "Resume",
                    onClick = { onResumeClick(inProgress.movie.id) },
                    leadingIcon = {
                      Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MoBackground, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.height(42.dp),
                  )
                }
              }
            }
          }
        }

        item {
          Text("Recently watched", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
        }

        items(recentList, key = { it.movie.id }) { entry ->
          Surface(
            onClick = { onMovieClick(entry.movie.id) },
            shape = RoundedCornerShape(18.dp),
            color = MoSurfaceRaised,
            border = BorderStroke(1.dp, MoBorderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
              OrbitPosterArtwork(
                title = entry.movie.title,
                imageUrl = entry.movie.posterUrl,
                modifier = Modifier
                  .size(width = 58.dp, height = 82.dp)
                  .clip(RoundedCornerShape(10.dp)),
                showCaptionOverlay = false,
              )
              Spacer(modifier = Modifier.width(14.dp))
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(entry.movie.title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                Text(entry.lastWatchedLabel, style = MaterialTheme.typography.bodySmall, color = MoTextSecondary)
                if (entry.isFinished) {
                  Box(
                    modifier = Modifier
                      .clip(CircleShape)
                      .background(MoSuccess.copy(alpha = 0.16f))
                      .padding(horizontal = 10.dp, vertical = 3.dp),
                  ) {
                    Text("Finished", style = MaterialTheme.typography.labelSmall, color = MoSuccess)
                  }
                }
              }
              Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MoTextSecondary)
            }
          }
        }
      }
    }
  }

  if (showClearDialog) {
    MovieOrbitConfirmationDialog(
      icon = Icons.Filled.DeleteOutline,
      title = "Clear watch history?",
      message = "This removes your watch progress and recent viewing entries from this device.",
      confirmLabel = "Clear history",
      onConfirm = {
        showClearDialog = false
        onClearHistory()
      },
      onDismiss = { showClearDialog = false },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyPreferencesScreen(
  initialPreferences: UserPreferences,
  onBackClick: () -> Unit,
  onSavePreferences: (UserPreferences) -> Unit,
) {
  var genres by remember(initialPreferences) { mutableStateOf(initialPreferences.favoriteGenres) }
  var languages by remember(initialPreferences) { mutableStateOf(initialPreferences.preferredLanguages) }

  val genreOptions = listOf("Sci-Fi", "Action", "Adventure", "Comedy", "Drama", "Thriller", "Animation", "Mystery")
  val languageOptions = listOf("English", "Japanese", "Korean", "French", "Spanish")

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding(),
  ) {
    SubScreenTopBar(
      title = "My preferences",
      onBackClick = onBackClick,
      trailingActionLabel = "Reset",
      onTrailingActionClick = {
        genres = emptySet()
        languages = emptySet()
      },
    )

    Column(
      modifier = Modifier
        .weight(1f)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
      Text(
        text = "Pick genres and languages you enjoy so MovieOrbit can highlight better recommendations on Home.",
        style = MaterialTheme.typography.bodyLarge,
        color = MoTextSecondary,
      )

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Favourite genres", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
        Text("Select as many as you like", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          genreOptions.forEach { genre ->
            val selected = genres.contains(genre)
            MovieOrbitFilterChip(
              label = genre,
              selected = selected,
              onClick = { genres = if (selected) genres - genre else genres + genre },
            )
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Preferred movie languages", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
        Text("Optional · Used for discovery rows", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          languageOptions.forEach { lang ->
            val selected = languages.contains(lang)
            MovieOrbitFilterChip(
              label = lang,
              selected = selected,
              onClick = { languages = if (selected) languages - lang else languages + lang },
            )
          }
        }
      }
    }

    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
      MovieOrbitPrimaryButton(
        text = "Save preferences",
        onClick = {
          onSavePreferences(
            initialPreferences.copy(
              favoriteGenres = genres,
              preferredLanguages = languages,
            )
          )
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("save_preferences_button"),
      )
    }
  }
}
