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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ads.UnityAdsManager
import com.example.model.CastMember
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.Movie
import com.example.network.AdCampaignDto
import com.example.ui.components.MovieOrbitEmptyState
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitSecondaryButton
import com.example.ui.components.MovieOrbitSmartBannerSlot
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
  onPauseDownloadClick: (String) -> Unit = {},
  onCancelDownloadClick: (String) -> Unit = {},
  onOpenDownloadsClick: () -> Unit = {},
  onFavoriteToggle: (String) -> Unit,
  onRemindMeClick: (String) -> Unit = {},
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

  var expandedOverview by remember(movie.id) { mutableStateOf(false) }
  val unityAdsInitialized by UnityAdsManager.isInitialized.collectAsState()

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
            .minimumInteractiveComponentSize()
            .testTag("details_back_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MoTextPrimary)
          }
        }
        Surface(
          onClick = { onFavoriteToggle(movie.id) },
          shape = CircleShape,
          color = Color(0xCC171D26),
          border = BorderStroke(1.dp, if (movie.isFavorite) MoOrangePrimary else MoBorderSubtle),
          modifier = Modifier
            .size(44.dp)
            .minimumInteractiveComponentSize()
            .testTag("details_top_favorite_button"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = if (movie.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
              contentDescription = if (movie.isFavorite) "Remove from favorites" else "Add to favorites",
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
                .background(MoSurfaceSecondary)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
              Text(
                text = movie.ageRating.ifBlank { "PG-13" },
                style = MaterialTheme.typography.labelSmall,
                color = MoTextPrimary,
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
          val hours = movie.runtimeMinutes / 60
          val mins = movie.runtimeMinutes % 60
          Text(
            text = "${movie.releaseYear} · ${if (hours > 0) "${hours}h ${mins}m" else "${mins}m"} · ${movie.language}",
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
        movie.videoQualities.forEach { q ->
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(MoOrangePrimary.copy(alpha = if (q.isDefault) 0.2f else 0.12f))
              .border(
                1.dp,
                MoOrangePrimary.copy(alpha = if (q.isDefault) 0.55f else 0.28f),
                RoundedCornerShape(8.dp),
              )
              .padding(horizontal = 10.dp, vertical = 6.dp),
          ) {
            Text(
              text = q.qualityLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MoOrangePrimary,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(18.dp))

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

      // Detailed Download Controls Card
      when (downloadRecord?.status) {
        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MoSurfaceRaised,
            border = BorderStroke(1.dp, MoOrangePrimary.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = if (downloadRecord.status == DownloadStatus.QUEUED) "Queued for download..."
                  else "Downloading ${downloadRecord.progressPercent}%",
                  style = MaterialTheme.typography.titleSmall,
                  color = MoOrangePrimary,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = formatDownloadStats(downloadRecord),
                  style = MaterialTheme.typography.bodySmall,
                  color = MoTextSecondary,
                )
              }
              LinearProgressIndicator(
                progress = { (downloadRecord.progressPercent / 100f).coerceIn(0f, 1f) },
                color = MoOrangePrimary,
                trackColor = MoSurfaceSecondary,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                MovieOrbitSecondaryButton(
                  text = "Pause",
                  onClick = { onPauseDownloadClick(movie.id) },
                  leadingIcon = {
                    Icon(Icons.Filled.Pause, contentDescription = null, tint = MoTextPrimary, modifier = Modifier.size(16.dp))
                  },
                  modifier = Modifier.weight(1f).testTag("details_pause_download_button"),
                )
                MovieOrbitSecondaryButton(
                  text = "Cancel",
                  onClick = { onCancelDownloadClick(movie.id) },
                  contentColor = MoError,
                  leadingIcon = {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = MoError, modifier = Modifier.size(16.dp))
                  },
                  modifier = Modifier.weight(1f).testTag("details_cancel_download_button"),
                )
              }
              Text(
                text = "View all downloads →",
                style = MaterialTheme.typography.labelMedium,
                color = MoOrangePrimary,
                modifier = Modifier
                  .align(Alignment.End)
                  .clickable(onClick = onOpenDownloadsClick)
                  .padding(vertical = 2.dp),
              )
            }
          }
        }
        DownloadStatus.PAUSED, DownloadStatus.FAILED -> {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = MoSurfaceRaised,
            border = BorderStroke(1.dp, MoBorderSubtle),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = if (downloadRecord.status == DownloadStatus.FAILED) "Download failed" else "Download paused · ${downloadRecord.progressPercent}%",
                  style = MaterialTheme.typography.titleSmall,
                  color = if (downloadRecord.status == DownloadStatus.FAILED) MoError else MoTextPrimary,
                )
                if (downloadRecord.totalBytes > 0L) {
                  Text(
                    text = "${formatMb(downloadRecord.downloadedBytes)} / ${formatMb(downloadRecord.totalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MoTextSecondary,
                  )
                }
              }
              if (downloadRecord.errorMessage.isNotBlank()) {
                Text(downloadRecord.errorMessage, style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                MovieOrbitSecondaryButton(
                  text = if (downloadRecord.status == DownloadStatus.FAILED) "Retry" else "Resume",
                  onClick = { onDownloadClick(movie.id) },
                  leadingIcon = {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(16.dp))
                  },
                  modifier = Modifier.weight(1f).testTag("details_resume_download_button"),
                )
                MovieOrbitSecondaryButton(
                  text = "Cancel",
                  onClick = { onCancelDownloadClick(movie.id) },
                  contentColor = MoError,
                  leadingIcon = {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = MoError, modifier = Modifier.size(16.dp))
                  },
                  modifier = Modifier.weight(1f).testTag("details_cancel_download_button"),
                )
              }
            }
          }
        }
        DownloadStatus.COMPLETED -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            MovieOrbitSecondaryButton(
              text = "Offline (${formatMb(downloadRecord.totalBytes)}) · Remove",
              onClick = { onCancelDownloadClick(movie.id) },
              leadingIcon = {
                Icon(Icons.Filled.DownloadDone, contentDescription = null, tint = MoSuccess, modifier = Modifier.size(18.dp))
              },
              modifier = Modifier.weight(1f).testTag("details_remove_download_button"),
            )
            Surface(
              onClick = onOpenDownloadsClick,
              shape = CircleShape,
              color = MoSurfaceSecondary,
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.height(52.dp).minimumInteractiveComponentSize(),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                Text("Downloads", style = MaterialTheme.typography.labelLarge, color = MoOrangePrimary)
              }
            }
          }
        }
        null -> {
          MovieOrbitSecondaryButton(
            text = "Download for offline",
            onClick = { onDownloadClick(movie.id) },
            leadingIcon = {
              Icon(Icons.Filled.Download, contentDescription = null, tint = MoTextPrimary, modifier = Modifier.size(18.dp))
            },
            modifier = Modifier.fillMaxWidth().testTag("details_download_button"),
          )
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
        modifier = Modifier
          .fillMaxWidth()
          .testTag("details_favorite_button"),
      )

      Spacer(modifier = Modifier.height(22.dp))
      Text("Overview", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = movie.synopsis.ifBlank { "No overview provided for this title yet." },
        style = MaterialTheme.typography.bodyLarge,
        color = MoTextSecondary,
        maxLines = if (expandedOverview) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis,
      )
      if (movie.synopsis.length > 140) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = if (expandedOverview) "Less" else "More",
          style = MaterialTheme.typography.labelLarge,
          color = MoOrangePrimary,
          modifier = Modifier
            .clickable { expandedOverview = !expandedOverview }
            .padding(vertical = 4.dp),
        )
      }

      Spacer(modifier = Modifier.height(18.dp))

      // Info Card (Release Date, Runtime, Director)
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
              Text(
                text = movie.releaseDateDisplay.ifBlank { movie.releaseYear.toString() },
                style = MaterialTheme.typography.titleMedium,
                color = MoTextPrimary,
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text("Runtime", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
              Spacer(modifier = Modifier.height(2.dp))
              val hrs = movie.runtimeMinutes / 60
              val mins = movie.runtimeMinutes % 60
              Text(
                text = if (hrs > 0) "${hrs}h ${mins}m" else "${mins}m",
                style = MaterialTheme.typography.titleMedium,
                color = MoTextPrimary,
              )
            }
          }
          if (movie.director.isNotBlank()) {
            HorizontalDivider(color = MoBorderSubtle)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Filled.Movie, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(18.dp))
              Column {
                Text("Director", style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
                Text(movie.director, style = MaterialTheme.typography.titleSmall, color = MoTextPrimary)
              }
            }
          }
        }
      }

      // Cast & Crew Horizontal Cards Section
      Spacer(modifier = Modifier.height(22.dp))
      Text("Cast & Crew", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
      Spacer(modifier = Modifier.height(12.dp))
      if (movie.cast.isNotEmpty()) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          contentPadding = PaddingValues(end = 8.dp),
        ) {
          items(movie.cast, key = { "${it.id}_${it.name}" }) { member ->
            CastMemberCard(member = member)
          }
        }
      } else {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = if (movie.director.isNotBlank()) {
              "Directed by ${movie.director}. Full cast list has not been added on the server for this title yet."
            } else {
              "Cast & crew details have not been added on the server for this title yet."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MoTextMuted,
            modifier = Modifier.padding(16.dp),
          )
        }
      }

      if (bannerAd != null || unityAdsInitialized) {
        Spacer(modifier = Modifier.height(18.dp))
        MovieOrbitSmartBannerSlot(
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

@Composable
private fun CastMemberCard(member: CastMember) {
  val context = LocalContext.current
  val initials = remember(member.name) {
    member.name.trim()
      .split(" ")
      .filter { it.isNotBlank() }
      .take(2)
      .joinToString("") { it.first().uppercase() }
      .ifBlank { "?" }
  }

  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MoSurfaceRaised,
    border = BorderStroke(1.dp, MoBorderSubtle),
    modifier = Modifier.width(116.dp),
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(MoSurfaceSecondary)
          .border(1.5.dp, MoOrangePrimary.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        if (!member.profileUrl.isNullOrBlank()) {
          val req = remember(member.profileUrl) {
            ImageRequest.Builder(context)
              .data(member.profileUrl)
              .crossfade(true)
              .build()
          }
          AsyncImage(
            model = req,
            contentDescription = member.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Text(
            text = initials,
            style = MaterialTheme.typography.titleMedium,
            color = MoOrangePrimary,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Text(
        text = member.name.ifBlank { "Cast member" },
        style = MaterialTheme.typography.labelLarge,
        color = MoTextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )

      val subRole = when {
        member.characterName.isNotBlank() -> member.characterName
        member.role.isNotBlank() -> member.role
        else -> "Actor"
      }
      Text(
        text = subRole,
        style = MaterialTheme.typography.bodySmall,
        color = MoTextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
    }
  }
}

private fun formatMb(bytes: Long): String {
  if (bytes <= 0L) return "0 MB"
  val mb = bytes.toDouble() / (1024.0 * 1024.0)
  return if (mb >= 1024.0) {
    String.format(Locale.US, "%.2f GB", mb / 1024.0)
  } else {
    String.format(Locale.US, "%.1f MB", mb)
  }
}

private fun formatDownloadStats(record: DownloadRecord): String {
  val sizeText = if (record.totalBytes > 0L) {
    "${formatMb(record.downloadedBytes)} / ${formatMb(record.totalBytes)}"
  } else {
    formatMb(record.downloadedBytes)
  }
  val speedText = if (record.speedBytesPerSec > 0L) {
    val mbps = record.speedBytesPerSec.toDouble() / (1024.0 * 1024.0)
    String.format(Locale.US, " · %.1f MB/s", mbps)
  } else {
    ""
  }
  return "$sizeText$speedText"
}
