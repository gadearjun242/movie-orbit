package com.example.ui.screens.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.Movie
import com.example.model.MovieAvailability
import com.example.network.AdCampaignDto
import com.example.ui.components.MovieOrbitAdBannerCard
import com.example.ui.components.MovieOrbitEmptyState
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitSecondaryButton
import com.example.ui.components.MoviePosterCard
import com.example.ui.components.OrbitPosterArtwork
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary
import com.example.ui.theme.MoWarning
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieDetailsScreen(
  movie: Movie?,
  relatedMovies: List<Movie>,
  downloadRecord: DownloadRecord? = null,
  bannerAd: AdCampaignDto? = null,
  onAdImpression: (AdCampaignDto) -> Unit = {},
  onAdClick: (AdCampaignDto) -> Unit = {},
  onBackClick: () -> Unit,
  onPlayClick: (String) -> Unit,
  onDownloadClick: (String) -> Unit,
  onCancelDownloadClick: (String) -> Unit = {},
  onFavoriteToggle: (String) -> Unit,
  onRemindMeClick: (String) -> Unit,
  onRelatedMovieClick: (String) -> Unit,
) {
  if (movie == null) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .background(MoBackground)
        .navigationBarsPadding(),
    ) {
      SubScreenTopBar(title = "Movie details", onBackClick = onBackClick)
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MovieOrbitEmptyState(
          icon = Icons.Filled.Schedule,
          title = "Movie not found",
          subtitle = "This title is not in your local MovieOrbit catalogue or is no longer available.",
          primaryCtaLabel = "Go back",
          onPrimaryCtaClick = onBackClick,
        )
      }
    }
    return
  }

  var expandedOverview by remember { mutableStateOf(false) }
  var reminded by remember { mutableStateOf(false) }
  val isPlayable = movie.availability == MovieAvailability.AVAILABLE_IN_CHANNEL

  Column(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .navigationBarsPadding()
      .verticalScroll(rememberScrollState()),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(250.dp),
    ) {
      OrbitPosterArtwork(
        title = movie.title,
        imageUrl = movie.backdropUrl ?: movie.posterUrl,
        modifier = Modifier.fillMaxSize(),
        showCaptionOverlay = false,
      )
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(
            Brush.verticalGradient(
              colors = listOf(Color(0x550D1117), Color(0x990D1117), MoBackground),
            )
          ),
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          onClick = onBackClick,
          shape = CircleShape,
          color = Color(0xCC171D26),
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier
            .size(44.dp)
            .minimumInteractiveComponentSize(),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MoTextPrimary)
          }
        }
        Surface(
          onClick = { onFavoriteToggle(movie.id) },
          shape = CircleShape,
          color = Color(0xCC171D26),
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier
            .size(44.dp)
            .minimumInteractiveComponentSize(),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (movie.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = "Favorite",
              tint = if (movie.isFavorite) MoOrangePrimary else MoTextPrimary,
            )
          }
        }
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OrbitPosterArtwork(
          title = movie.title,
          imageUrl = movie.posterUrl,
          modifier = Modifier
            .width(108.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MoBorderSubtle, RoundedCornerShape(16.dp)),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(
              modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (isPlayable) MoSurfaceSecondary else MoWarning.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
              Text(
                text = if (isPlayable) movie.ageRating else "Catalogue only",
                style = MaterialTheme.typography.labelSmall,
                color = if (isPlayable) MoTextPrimary else MoWarning,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = String.format(Locale.US, "%.1f", movie.ratingOutOfFive),
                style = MaterialTheme.typography.bodySmall,
                color = MoTextPrimary,
              )
              Spacer(modifier = Modifier.width(3.dp))
              Icon(Icons.Filled.Star, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(13.dp))
              Text(" / 5 (${movie.ratingSource})", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
            }
          }
          Text(movie.title, style = MaterialTheme.typography.headlineMedium, color = MoTextPrimary)
          Text(
            text = "${movie.releaseYear} · ${movie.runtimeMinutes / 60}h ${movie.runtimeMinutes % 60}m · ${movie.language}",
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextSecondary,
          )
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        movie.genres.forEach { genre ->
          Box(
            modifier = Modifier
              .clip(CircleShape)
              .background(MoSurfaceRaised)
              .border(1.dp, MoBorderSubtle, CircleShape)
              .padding(horizontal = 14.dp, vertical = 7.dp),
          ) {
            Text(genre, style = MaterialTheme.typography.labelMedium, color = MoTextPrimary)
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

      if (!isPlayable) {
        // Screen 31 — Movie Unavailable / Catalogue-only card
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoWarning.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(Icons.Filled.Schedule, contentDescription = null, tint = MoWarning, modifier = Modifier.size(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text("Not available right now", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
              Text(
                text = "This title is in movie discovery, but the video has not been delivered to your personal MovieOrbit channel yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MoTextSecondary,
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
        MovieOrbitPrimaryButton(
          text = if (reminded) "Reminder saved" else "Remind me when available",
          onClick = {
            reminded = true
            onRemindMeClick(movie.id)
          },
          leadingIcon = {
            Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = MoBackground, modifier = Modifier.size(18.dp))
          },
          modifier = Modifier.fillMaxWidth(),
        )
      } else {
        MovieOrbitPrimaryButton(
          text = if (downloadRecord?.status == DownloadStatus.COMPLETED) "Play offline" else "Play movie",
          onClick = { onPlayClick(movie.id) },
          leadingIcon = {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = MoBackground, modifier = Modifier.size(20.dp))
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("play_movie_button"),
        )
        Spacer(modifier = Modifier.height(10.dp))
        when (downloadRecord?.status) {
          DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
            MovieOrbitSecondaryButton(
              text = "Downloading ${downloadRecord.progressPercent}% · Tap to cancel",
              onClick = { onCancelDownloadClick(movie.id) },
              leadingIcon = {
                Icon(Icons.Filled.Download, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(18.dp))
              },
              modifier = Modifier.fillMaxWidth(),
            )
          }
          DownloadStatus.COMPLETED -> {
            MovieOrbitSecondaryButton(
              text = "Downloaded offline · Remove",
              onClick = { onCancelDownloadClick(movie.id) },
              leadingIcon = {
                Icon(Icons.Filled.Download, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(18.dp))
              },
              modifier = Modifier.fillMaxWidth(),
            )
          }
          else -> {
            MovieOrbitSecondaryButton(
              text = if (downloadRecord?.status == DownloadStatus.FAILED || downloadRecord?.status == DownloadStatus.PAUSED) {
                "Resume download"
              } else {
                "Download for offline"
              },
              onClick = { onDownloadClick(movie.id) },
              leadingIcon = {
                Icon(Icons.Filled.Download, contentDescription = null, tint = MoTextPrimary, modifier = Modifier.size(18.dp))
              },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))
      MovieOrbitSecondaryButton(
        text = if (movie.isFavorite) "Remove from favorites" else "Add to favorites",
        onClick = { onFavoriteToggle(movie.id) },
        leadingIcon = {
          Icon(
            imageVector = if (movie.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = null,
            tint = if (movie.isFavorite) MoOrangePrimary else MoTextSecondary,
            modifier = Modifier.size(18.dp),
          )
        },
        modifier = Modifier.fillMaxWidth(),
      )

      Spacer(modifier = Modifier.height(22.dp))
      Text("Overview", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = movie.synopsis,
        style = MaterialTheme.typography.bodyLarge,
        color = MoTextSecondary,
        maxLines = if (expandedOverview) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = if (expandedOverview) "Less" else "More",
        style = MaterialTheme.typography.labelLarge,
        color = MoOrangePrimary,
        modifier = Modifier
          .clickable { expandedOverview = !expandedOverview }
          .padding(vertical = 4.dp),
      )

      Spacer(modifier = Modifier.height(16.dp))

      Surface(
        shape = RoundedCornerShape(18.dp),
        color = MoSurfaceRaised,
        border = BorderStroke(1.dp, MoBorderSubtle),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Release date", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
              Spacer(modifier = Modifier.height(2.dp))
              Text(movie.releaseDateDisplay, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
              Text("Runtime", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
              Spacer(modifier = Modifier.height(2.dp))
              Text("${movie.runtimeMinutes / 60}h ${movie.runtimeMinutes % 60}m", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
            }
          }
          if (movie.cast.isNotEmpty() || movie.director.isNotBlank()) {
            HorizontalDivider(color = MoBorderSubtle)
            if (movie.director.isNotBlank()) {
              Text("Director", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
              Text(movie.director, style = MaterialTheme.typography.bodyMedium, color = MoTextPrimary)
            }
            if (movie.cast.isNotEmpty()) {
              Text("Cast", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
              Text(
                text = movie.cast.joinToString(", ") {
                  if (it.characterName.isNotBlank()) "${it.name} (${it.characterName})" else it.name
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MoTextPrimary,
              )
            }
          }
        }
      }

      if (bannerAd != null) {
        Spacer(modifier = Modifier.height(18.dp))
        MovieOrbitAdBannerCard(
          campaign = bannerAd,
          movieId = movie.id,
          onImpression = onAdImpression,
          onClickAd = onAdClick,
        )
      }

      if (relatedMovies.isNotEmpty()) {
        Spacer(modifier = Modifier.height(22.dp))
        Text("More like this", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
        Spacer(modifier = Modifier.height(12.dp))
        LazyRow(
          contentPadding = PaddingValues(bottom = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(relatedMovies, key = { it.id }) { related ->
            MoviePosterCard(
              movie = related,
              onClick = { onRelatedMovieClick(related.id) },
              onFavoriteToggle = { onFavoriteToggle(related.id) },
              cardWidth = 136.dp,
            )
          }
        }
      } else {
        Spacer(modifier = Modifier.height(28.dp))
      }
    }
  }
}
