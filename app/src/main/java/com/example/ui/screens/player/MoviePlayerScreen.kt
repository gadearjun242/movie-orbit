package com.example.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.model.Movie
import com.example.model.MovieAvailability
import com.example.model.PlayerPreviewMode
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.OrbitPosterArtwork
import com.example.ui.theme.MoBackground
import com.example.ui.theme.MoBorderSubtle
import com.example.ui.theme.MoError
import com.example.ui.theme.MoOrangePrimary
import com.example.ui.theme.MoSurfaceRaised
import com.example.ui.theme.MoSurfaceSecondary
import com.example.ui.theme.MoTextMuted
import com.example.ui.theme.MoTextPrimary
import com.example.ui.theme.MoTextSecondary

/**
 * Screens 14 (Movie Player), 32 (Buffering/Error states), and 33 (Fullscreen Player).
 * Hosts a genuine AndroidX Media3 ExoPlayer surface; Phase 6 attaches the Tdlib/Range DataSource.
 */
@Composable
fun MoviePlayerScreen(
  movie: Movie?,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val exoPlayer = remember { ExoPlayer.Builder(context).build() }
  DisposableEffect(Unit) {
    onDispose { exoPlayer.release() }
  }

  var isFullscreen by remember { mutableStateOf(false) }
  var hideControls by remember { mutableStateOf(false) }
  var isMuted by remember { mutableStateOf(false) }
  var subtitlesEnabled by remember { mutableStateOf(true) }
  var progressFraction by remember { mutableFloatStateOf(0f) }

  val initialMode = if (movie == null || movie.availability != MovieAvailability.AVAILABLE_IN_CHANNEL) {
    PlayerPreviewMode.UNAVAILABLE
  } else {
    PlayerPreviewMode.PAUSED
  }
  var playerMode by remember(movie?.id) { mutableStateOf(initialMode) }

  val title = movie?.title ?: "Movie Player"
  val subtitle = if (movie != null) {
    "${movie.releaseYear} · Personal Collection"
  } else {
    "No video source loaded"
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(MoBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .clickable(enabled = isFullscreen && hideControls) { hideControls = false },
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = if (isFullscreen) 12.dp else 20.dp, vertical = 12.dp),
    ) {
      if (!hideControls) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            onClick = { if (isFullscreen) isFullscreen = false else onClose() },
            shape = CircleShape,
            color = MoSurfaceRaised,
            border = BorderStroke(1.dp, MoBorderSubtle),
            modifier = Modifier
              .size(44.dp)
              .minimumInteractiveComponentSize()
              .testTag("player_close_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isFullscreen) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Filled.Close,
                contentDescription = "Close player",
                tint = MoTextPrimary,
              )
            }
          }

          Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MoTextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MoTextSecondary)
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isFullscreen) {
              Surface(
                onClick = { hideControls = true },
                shape = CircleShape,
                color = MoSurfaceRaised,
                border = BorderStroke(1.dp, MoBorderSubtle),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(Icons.Filled.VisibilityOff, contentDescription = null, tint = MoTextPrimary, modifier = Modifier.size(16.dp))
                  Text("Hide controls", style = MaterialTheme.typography.labelSmall, color = MoTextPrimary)
                }
              }
            }
            Surface(
              onClick = { /* Playback settings sheet wired in Phase 6 */ },
              shape = CircleShape,
              color = MoSurfaceRaised,
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier
                .size(44.dp)
                .minimumInteractiveComponentSize(),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Settings, contentDescription = "Player settings", tint = MoTextPrimary)
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Media3 Surface + MovieOrbit custom overlay
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .clip(RoundedCornerShape(24.dp))
          .border(1.dp, MoBorderSubtle, RoundedCornerShape(24.dp))
          .background(MoSurfaceRaised),
        contentAlignment = Alignment.Center,
      ) {
        AndroidView(
          factory = { ctx ->
            PlayerView(ctx).apply {
              player = exoPlayer
              useController = false
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
        OrbitPosterArtwork(
          title = title,
          imageUrl = movie?.backdropUrl ?: movie?.posterUrl,
          modifier = Modifier.fillMaxSize(),
          showCaptionOverlay = false,
        )

        if (!hideControls) {
          when (playerMode) {
            PlayerPreviewMode.BUFFERING -> {
              Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Box(
                  modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(MoOrangePrimary.copy(alpha = 0.16f)),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(color = MoOrangePrimary, modifier = Modifier.size(30.dp), strokeWidth = 2.5.dp)
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text("Buffering video...", style = MaterialTheme.typography.titleLarge, color = MoTextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Resuming playback in a moment.", style = MaterialTheme.typography.bodyMedium, color = MoTextSecondary)
              }
            }
            PlayerPreviewMode.ERROR, PlayerPreviewMode.UNAVAILABLE -> {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(28.dp),
              ) {
                Icon(
                  imageVector = if (playerMode == PlayerPreviewMode.ERROR) Icons.Filled.ErrorOutline else Icons.Filled.HourglassBottom,
                  contentDescription = null,
                  tint = MoError,
                  modifier = Modifier.size(44.dp),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                  text = if (playerMode == PlayerPreviewMode.ERROR) "Playback interrupted" else "Media not ready in channel",
                  style = MaterialTheme.typography.titleLarge,
                  color = MoTextPrimary,
                  textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                  text = "Connect your personal Telegram channel and wait for authorized media delivery before starting playback.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MoTextSecondary,
                  textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(18.dp))
                MovieOrbitPrimaryButton(
                  text = "Go back",
                  onClick = onClose,
                )
              }
            }
            else -> {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
              ) {
                Surface(
                  onClick = { progressFraction = (progressFraction - 0.05f).coerceAtLeast(0f) },
                  shape = CircleShape,
                  color = Color(0xAA202833),
                  modifier = Modifier.size(54.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10 seconds", tint = MoTextPrimary)
                  }
                }
                Surface(
                  onClick = {
                    playerMode = if (playerMode == PlayerPreviewMode.PLAYING) {
                      exoPlayer.pause()
                      PlayerPreviewMode.PAUSED
                    } else {
                      exoPlayer.play()
                      PlayerPreviewMode.PLAYING
                    }
                  },
                  shape = CircleShape,
                  color = MoOrangePrimary,
                  modifier = Modifier
                    .size(72.dp)
                    .testTag("player_play_pause_button"),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = if (playerMode == PlayerPreviewMode.PLAYING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                      contentDescription = "Play or pause",
                      tint = MoBackground,
                      modifier = Modifier.size(34.dp),
                    )
                  }
                }
                Surface(
                  onClick = { progressFraction = (progressFraction + 0.05f).coerceAtMost(1f) },
                  shape = CircleShape,
                  color = Color(0xAA202833),
                  modifier = Modifier.size(54.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.FastForward, contentDescription = "Fast forward", tint = MoTextPrimary)
                  }
                }
              }
            }
          }
        }
      }

      if (!hideControls) {
        Spacer(modifier = Modifier.height(14.dp))
        Slider(
          value = progressFraction,
          onValueChange = { progressFraction = it },
          colors = SliderDefaults.colors(
            thumbColor = MoOrangePrimary,
            activeTrackColor = MoOrangePrimary,
            inactiveTrackColor = MoSurfaceSecondary,
          ),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          val totalMin = movie?.runtimeMinutes ?: 0
          val currentMin = (totalMin * progressFraction).toInt()
          Text(
            text = "${currentMin / 60}:${String.format("%02d", currentMin % 60)}:00",
            style = MaterialTheme.typography.bodySmall,
            color = MoTextPrimary,
          )
          Text(
            text = "${totalMin / 60}:${String.format("%02d", totalMin % 60)}:00",
            style = MaterialTheme.typography.bodySmall,
            color = MoTextMuted,
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            PlayerOptionItem(
              icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
              label = if (isMuted) "Muted" else "Sound",
              active = !isMuted,
              onClick = {
                isMuted = !isMuted
                exoPlayer.volume = if (isMuted) 0f else 1f
              },
            )
            PlayerOptionItem(
              icon = Icons.Filled.ClosedCaption,
              label = "Subtitles",
              active = subtitlesEnabled,
              onClick = { subtitlesEnabled = !subtitlesEnabled },
            )
            PlayerOptionItem(
              icon = Icons.Filled.Language,
              label = movie?.language ?: "English",
              active = false,
              onClick = {},
            )
            PlayerOptionItem(
              icon = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
              label = if (isFullscreen) "Exit" else "Full",
              active = isFullscreen,
              onClick = { isFullscreen = !isFullscreen },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PlayerOptionItem(
  icon: ImageVector,
  label: String,
  active: Boolean,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 10.dp, vertical = 4.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = if (active) MoOrangePrimary else MoTextSecondary,
      modifier = Modifier.size(20.dp),
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = if (active) MoOrangePrimary else MoTextSecondary,
    )
  }
}
