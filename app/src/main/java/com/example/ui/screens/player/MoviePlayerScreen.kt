package com.example.ui.screens.player

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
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
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.window.Dialog
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.ui.PlayerView
import com.example.ads.AdBreakDecision
import com.example.ads.AdPlaybackScheduler
import com.example.ads.AdSessionState
import com.example.data.MovieOrbitRepository
import com.example.model.Movie
import com.example.model.MovieAvailability
import com.example.model.PlayerPreviewMode
import com.example.network.AdCampaignDto
import com.example.player.Media3PlaybackManager
import com.example.ui.components.MovieOrbitPrimaryButton
import com.example.ui.components.MovieOrbitSecondaryButton
import com.example.ui.components.OrbitPosterArtwork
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
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Screens 14 (Movie Player), 32 (Buffering/Error states), and 33 (Fullscreen Player).
 * Hosts AndroidX Media3 ExoPlayer with authenticated HTTP Byte-Range streaming OR verified
 * offline MP4 playback, periodic watch progress persistence, track selection, and custom
 * pre-roll/mid-roll AdPlaybackScheduler enforcement.
 */
@Composable
fun MoviePlayerScreen(
  movie: Movie?,
  activeAds: List<AdCampaignDto>,
  resolveSource: suspend (String) -> MovieOrbitRepository.PlaybackSourceInfo,
  loadInitialProgressMs: suspend (String) -> Long,
  loadAdSessionState: suspend (String, String) -> AdSessionState,
  saveAdSessionState: suspend (AdSessionState) -> Unit,
  onSaveProgress: (movieId: String, positionMs: Long, durationMs: Long, completed: Boolean) -> Unit,
  onAnalyticsEvent: (eventType: String, movieId: String, sessionId: String, watchedMs: Long, completionPct: Int) -> Unit,
  onAdEvent: (campaignId: String, eventType: String, movieId: String, sessionId: String, slotIndex: Int) -> Unit,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sessionId = remember(movie?.id) { "sess_${UUID.randomUUID()}" }

  var playbackSource by remember(movie?.id) { mutableStateOf<MovieOrbitRepository.PlaybackSourceInfo?>(null) }
  var adState by remember(movie?.id) { mutableStateOf<AdSessionState?>(null) }
  var activeAdBreak by remember { mutableStateOf<AdBreakDecision?>(null) }
  var adRemainingSec by remember { mutableIntStateOf(0) }
  var adElapsedSec by remember { mutableIntStateOf(0) }

  var isFullscreen by remember { mutableStateOf(false) }

  BackHandler(enabled = activeAdBreak != null || isFullscreen) {
    if (activeAdBreak == null && isFullscreen) {
      isFullscreen = false
    }
  }
  var hideControls by remember { mutableStateOf(false) }
  var isMuted by remember { mutableStateOf(false) }
  var subtitlesEnabled by remember { mutableStateOf(true) }
  var showTrackDialog by remember { mutableStateOf(false) }
  var currentPositionMs by remember(movie?.id) { mutableLongStateOf(0L) }
  var totalDurationMs by remember(movie?.id) {
    mutableLongStateOf((movie?.runtimeMinutes ?: 0).toLong() * 60_000L)
  }
  var hasVideoFramesReady by remember(movie?.id) { mutableStateOf(false) }
  var viewLogged by remember(movie?.id) { mutableStateOf(false) }
  var errorMessage by remember(movie?.id) { mutableStateOf<String?>(null) }

  val isWatchable = movie != null && (
    movie.availability == MovieAvailability.AVAILABLE_IN_CHANNEL ||
      playbackSource?.isOfflineFile == true
    )
  var playerMode by remember(movie?.id) {
    mutableStateOf(
      if (movie == null) PlayerPreviewMode.UNAVAILABLE else PlayerPreviewMode.BUFFERING
    )
  }

  // Load local offline path / stream URL + saved resume position + persisted ad session state
  LaunchedEffect(movie?.id) {
    if (movie == null) return@LaunchedEffect
    val src = resolveSource(movie.id)
    playbackSource = src
    val savedMs = loadInitialProgressMs(movie.id)
    currentPositionMs = savedMs
    val loadedAd = loadAdSessionState(movie.id, sessionId)
    adState = loadedAd

    if (movie.availability != MovieAvailability.AVAILABLE_IN_CHANNEL && !src.isOfflineFile) {
      playerMode = PlayerPreviewMode.UNAVAILABLE
    }
  }

  val playerPair = remember(playbackSource?.authHeaderValue) {
    Media3PlaybackManager.createMoviePlayer(context, playbackSource?.authHeaderValue)
  }
  val exoPlayer = playerPair.first
  val trackSelector = playerPair.second
  val adPlayer = remember { Media3PlaybackManager.createAdPlayer(context) }

  // Bind listener and release cleanly on dispose
  DisposableEffect(exoPlayer, movie?.id) {
    val listener = object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
          Player.STATE_BUFFERING -> {
            if (activeAdBreak == null) playerMode = PlayerPreviewMode.BUFFERING
          }
          Player.STATE_READY -> {
            hasVideoFramesReady = true
            if (exoPlayer.duration > 0) totalDurationMs = exoPlayer.duration
            playerMode = if (exoPlayer.isPlaying) PlayerPreviewMode.PLAYING else PlayerPreviewMode.PAUSED
          }
          Player.STATE_ENDED -> {
            playerMode = PlayerPreviewMode.FINISHED
            movie?.let {
              val dur = maxOf(totalDurationMs, exoPlayer.duration, 1L)
              onSaveProgress(it.id, dur, dur, true)
              onAnalyticsEvent("WATCH_COMPLETE", it.id, sessionId, dur, 100)
            }
          }
          Player.STATE_IDLE -> Unit
        }
      }

      override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (exoPlayer.playbackState == Player.STATE_READY) {
          playerMode = if (isPlaying) PlayerPreviewMode.PLAYING else PlayerPreviewMode.PAUSED
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        errorMessage = "Stream interrupted. Check your connection and try again."
        playerMode = PlayerPreviewMode.ERROR
      }
    }
    exoPlayer.addListener(listener)
    onDispose {
      movie?.let { m ->
        val pos = exoPlayer.currentPosition.coerceAtLeast(currentPositionMs)
        val dur = maxOf(totalDurationMs, exoPlayer.duration)
        if (pos > 0L) {
          val pct = if (dur > 0L) ((pos * 100L) / dur).toInt() else 0
          onSaveProgress(m.id, pos, dur, pct >= 95)
        }
      }
      exoPlayer.removeListener(listener)
      exoPlayer.release()
      adPlayer.release()
    }
  }

  // Prepare MediaItem + handle initial pre-roll ad check once source & state load
  LaunchedEffect(playbackSource, adState, isWatchable) {
    val src = playbackSource ?: return@LaunchedEffect
    val currentAdState = adState ?: return@LaunchedEffect
    if (!isWatchable || movie == null) return@LaunchedEffect

    Media3PlaybackManager.prepareUri(exoPlayer, src.uri, currentPositionMs)

    val preDecision = AdPlaybackScheduler.nextBreakToShow(
      contentPositionMs = currentPositionMs,
      movieDurationMs = totalDurationMs,
      campaigns = activeAds,
      state = currentAdState,
    )
    if (preDecision != null) {
      val updated = AdPlaybackScheduler.markBreakShown(currentAdState, preDecision, currentPositionMs, totalDurationMs)
      adState = updated
      saveAdSessionState(updated)
      activeAdBreak = preDecision
      adRemainingSec = preDecision.campaign.durationSeconds.coerceAtLeast(5)
      adElapsedSec = 0
      onAdEvent(preDecision.campaign.id, "IMPRESSION", movie.id, sessionId, preDecision.slotIndex)
      exoPlayer.pause()
      adPlayer.setMediaItem(androidx.media3.common.MediaItem.fromUri(Uri.parse(preDecision.campaign.mediaUrl)))
      adPlayer.prepare()
      adPlayer.play()
    } else {
      exoPlayer.playWhenReady = true
    }
  }

  // Active ad countdown & completion
  LaunchedEffect(activeAdBreak) {
    val currentBreak = activeAdBreak ?: return@LaunchedEffect
    val m = movie ?: return@LaunchedEffect
    while (adRemainingSec > 0 && activeAdBreak != null) {
      delay(1_000L)
      adRemainingSec -= 1
      adElapsedSec += 1
    }
    if (activeAdBreak?.campaign?.id == currentBreak.campaign.id) {
      onAdEvent(currentBreak.campaign.id, "COMPLETE", m.id, sessionId, currentBreak.slotIndex)
      adPlayer.stop()
      activeAdBreak = null
      exoPlayer.play()
    }
  }

  // Periodic playback ticker: updates timeline, checks mid-roll breaks, emits 30s/25% unique view & 10s sync checkpoints
  LaunchedEffect(movie?.id, activeAdBreak) {
    val m = movie ?: return@LaunchedEffect
    var heartbeatTicks = 0
    while (true) {
      delay(1_000L)
      if (activeAdBreak != null || !exoPlayer.isPlaying) continue

      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = maxOf(exoPlayer.duration, totalDurationMs, 1L)
      currentPositionMs = pos
      totalDurationMs = dur

      if (!viewLogged && (pos >= 30_000L || (dur > 0L && pos * 4L >= dur))) {
        viewLogged = true
        val pct = ((pos * 100L) / dur).toInt().coerceIn(0, 100)
        onAnalyticsEvent("MOVIE_VIEW", m.id, sessionId, pos, pct)
      }

      heartbeatTicks += 1
      if (heartbeatTicks >= 10) {
        heartbeatTicks = 0
        val pct = ((pos * 100L) / dur).toInt().coerceIn(0, 100)
        onSaveProgress(m.id, pos, dur, pct >= 95)
        onAnalyticsEvent("WATCH_HEARTBEAT", m.id, sessionId, pos, pct)
      }

      val stateSnapshot = adState
      if (stateSnapshot != null) {
        val midDecision = AdPlaybackScheduler.nextBreakToShow(
          contentPositionMs = pos,
          movieDurationMs = dur,
          campaigns = activeAds,
          state = stateSnapshot,
        )
        if (midDecision != null) {
          val updated = AdPlaybackScheduler.markBreakShown(stateSnapshot, midDecision, pos, dur)
          adState = updated
          saveAdSessionState(updated)
          activeAdBreak = midDecision
          adRemainingSec = midDecision.campaign.durationSeconds.coerceAtLeast(5)
          adElapsedSec = 0
          exoPlayer.pause()
          onAdEvent(midDecision.campaign.id, "IMPRESSION", m.id, sessionId, midDecision.slotIndex)
          adPlayer.setMediaItem(androidx.media3.common.MediaItem.fromUri(Uri.parse(midDecision.campaign.mediaUrl)))
          adPlayer.prepare()
          adPlayer.play()
        }
      }
    }
  }

  val title = movie?.title ?: "Movie Player"
  val subtitle = when {
    playbackSource?.isOfflineFile == true -> "${movie?.releaseYear ?: ""} · Downloaded for Offline"
    playbackSource?.isTdlibDirect == true -> "${movie?.releaseYear ?: ""} · Direct Channel Stream"
    movie != null -> "${movie.releaseYear} · Personal Channel Stream"
    else -> "No video source loaded"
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
        .padding(horizontal = if (isFullscreen) 10.dp else 20.dp, vertical = 12.dp),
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
            Text(title, style = MaterialTheme.typography.titleLarge, color = MoTextPrimary, maxLines = 1)
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              if (playbackSource?.isOfflineFile == true) {
                Icon(Icons.Filled.OfflinePin, contentDescription = null, tint = MoSuccess, modifier = Modifier.size(13.dp))
              }
              Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MoTextSecondary)
            }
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
                  Text("Hide", style = MaterialTheme.typography.labelSmall, color = MoTextPrimary)
                }
              }
            }
            Surface(
              onClick = { showTrackDialog = true },
              shape = CircleShape,
              color = MoSurfaceRaised,
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier
                .size(44.dp)
                .minimumInteractiveComponentSize(),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Settings, contentDescription = "Audio and subtitle tracks", tint = MoTextPrimary)
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Media3 Video Surface + Ad Break Overlay + MovieOrbit Controls
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .clip(RoundedCornerShape(24.dp))
          .border(1.dp, MoBorderSubtle, RoundedCornerShape(24.dp))
          .background(Color.Black),
        contentAlignment = Alignment.Center,
      ) {
        val currentAd = activeAdBreak
        if (currentAd != null) {
          AndroidView(
            factory = { ctx ->
              PlayerView(ctx).apply {
                player = adPlayer
                useController = false
              }
            },
            modifier = Modifier.fillMaxSize(),
          )
          // Ad overlay HUD
          Box(
            modifier = Modifier
              .fillMaxSize()
              .padding(16.dp),
          ) {
            Row(
              modifier = Modifier.align(Alignment.TopStart),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .clip(RoundedCornerShape(8.dp))
                  .background(MoOrangePrimary)
                  .padding(horizontal = 10.dp, vertical = 4.dp),
              ) {
                Text("Sponsored · ${adRemainingSec}s", style = MaterialTheme.typography.labelMedium, color = MoBackground)
              }
              Text(currentAd.campaign.advertiserName, style = MaterialTheme.typography.bodySmall, color = MoTextPrimary)
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (currentAd.campaign.clickThroughUrl.startsWith("https://")) {
                Surface(
                  onClick = {
                    movie?.let {
                      onAdEvent(currentAd.campaign.id, "CLICK", it.id, sessionId, currentAd.slotIndex)
                    }
                    runCatching {
                      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentAd.campaign.clickThroughUrl)))
                    }
                  },
                  shape = CircleShape,
                  color = Color(0xCC171D26),
                  border = BorderStroke(1.dp, MoBorderSubtle),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text("Learn more", style = MaterialTheme.typography.labelLarge, color = MoTextPrimary)
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = MoOrangePrimary, modifier = Modifier.size(16.dp))
                  }
                }
              } else {
                Spacer(modifier = Modifier.width(1.dp))
              }

              val canSkip = adElapsedSec >= currentAd.campaign.skipAfterSeconds
              Surface(
                onClick = {
                  if (canSkip) {
                    movie?.let {
                      onAdEvent(currentAd.campaign.id, "SKIP", it.id, sessionId, currentAd.slotIndex)
                    }
                    adPlayer.stop()
                    activeAdBreak = null
                    exoPlayer.play()
                  }
                },
                shape = CircleShape,
                color = if (canSkip) MoOrangePrimary else Color(0xAA202833),
                modifier = Modifier.testTag("skip_ad_button"),
              ) {
                val waitRemaining = (currentAd.campaign.skipAfterSeconds - adElapsedSec).coerceAtLeast(0)
                Text(
                  text = if (canSkip) "Skip ad" else "Skip in ${waitRemaining}s",
                  style = MaterialTheme.typography.labelLarge,
                  color = if (canSkip) MoBackground else MoTextSecondary,
                  modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
              }
            }
          }
        } else {
          AndroidView(
            factory = { ctx ->
              PlayerView(ctx).apply {
                player = exoPlayer
                useController = false
              }
            },
            update = { pv ->
              if (pv.player !== exoPlayer) pv.player = exoPlayer
            },
            modifier = Modifier.fillMaxSize(),
          )

          if (!hasVideoFramesReady) {
            OrbitPosterArtwork(
              title = title,
              imageUrl = movie?.backdropUrl ?: movie?.posterUrl,
              modifier = Modifier.fillMaxSize(),
              showCaptionOverlay = false,
            )
          }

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
                  Text("Buffering stream...", style = MaterialTheme.typography.titleLarge, color = MoTextPrimary)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text("Loading authorized MovieOrbit video.", style = MaterialTheme.typography.bodyMedium, color = MoTextSecondary)
                }
              }
              PlayerPreviewMode.ERROR -> {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(28.dp),
                ) {
                  Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MoError, modifier = Modifier.size(44.dp))
                  Spacer(modifier = Modifier.height(12.dp))
                  Text("Playback interrupted", style = MaterialTheme.typography.titleLarge, color = MoTextPrimary, textAlign = TextAlign.Center)
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = errorMessage ?: "Check your connection or personal channel status and retry.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MoTextSecondary,
                    textAlign = TextAlign.Center,
                  )
                  Spacer(modifier = Modifier.height(18.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MovieOrbitPrimaryButton(
                      text = "Retry",
                      onClick = {
                        errorMessage = null
                        playerMode = PlayerPreviewMode.BUFFERING
                        exoPlayer.prepare()
                        exoPlayer.play()
                      },
                      leadingIcon = {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = MoBackground, modifier = Modifier.size(18.dp))
                      },
                    )
                    MovieOrbitSecondaryButton(text = "Close", onClick = onClose)
                  }
                }
              }
              PlayerPreviewMode.UNAVAILABLE -> {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  modifier = Modifier.padding(28.dp),
                ) {
                  Icon(Icons.Filled.HourglassBottom, contentDescription = null, tint = MoError, modifier = Modifier.size(44.dp))
                  Spacer(modifier = Modifier.height(12.dp))
                  Text("Media not ready in channel", style = MaterialTheme.typography.titleLarge, color = MoTextPrimary, textAlign = TextAlign.Center)
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Connect your personal Telegram channel and wait for authorized delivery before streaming.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MoTextSecondary,
                    textAlign = TextAlign.Center,
                  )
                  Spacer(modifier = Modifier.height(18.dp))
                  MovieOrbitPrimaryButton(text = "Go back", onClick = onClose)
                }
              }
              else -> {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                  Surface(
                    onClick = {
                      val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                      exoPlayer.seekTo(target)
                      currentPositionMs = target
                    },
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
                      if (exoPlayer.isPlaying) {
                        exoPlayer.pause()
                        movie?.let { m ->
                          val pos = exoPlayer.currentPosition
                          val dur = maxOf(totalDurationMs, exoPlayer.duration)
                          onSaveProgress(m.id, pos, dur, false)
                        }
                      } else {
                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                          exoPlayer.seekTo(0L)
                        }
                        exoPlayer.play()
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
                    onClick = {
                      val dur = maxOf(totalDurationMs, exoPlayer.duration)
                      val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(dur.coerceAtLeast(0L))
                      exoPlayer.seekTo(target)
                      currentPositionMs = target
                    },
                    shape = CircleShape,
                    color = Color(0xAA202833),
                    modifier = Modifier.size(54.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(Icons.Filled.FastForward, contentDescription = "Fast forward 10 seconds", tint = MoTextPrimary)
                    }
                  }
                }
              }
            }
          }
        }
      }

      if (!hideControls && activeAdBreak == null) {
        Spacer(modifier = Modifier.height(10.dp))
        val safeDur = totalDurationMs.coerceAtLeast(1L)
        val fraction = (currentPositionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
        Slider(
          value = fraction,
          onValueChange = { nextFraction ->
            val targetMs = (safeDur * nextFraction).toLong()
            currentPositionMs = targetMs
            exoPlayer.seekTo(targetMs)
          },
          colors = SliderDefaults.colors(
            thumbColor = MoOrangePrimary,
            activeTrackColor = MoOrangePrimary,
            inactiveTrackColor = MoSurfaceSecondary,
          ),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(formatMillis(currentPositionMs), style = MaterialTheme.typography.bodySmall, color = MoTextPrimary)
          Text(formatMillis(totalDurationMs), style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MoSurfaceRaised,
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 10.dp, horizontal = 8.dp),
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
              onClick = {
                subtitlesEnabled = !subtitlesEnabled
                Media3PlaybackManager.setSubtitlesEnabled(trackSelector, subtitlesEnabled)
              },
            )
            PlayerOptionItem(
              icon = Icons.Filled.Language,
              label = movie?.language ?: "Audio",
              active = showTrackDialog,
              onClick = { showTrackDialog = true },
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

  if (showTrackDialog) {
    val tracks: Tracks = exoPlayer.currentTracks
    val audioTracks = Media3PlaybackManager.extractAudioTracks(tracks)
    Dialog(onDismissRequest = { showTrackDialog = false }) {
      Surface(shape = RoundedCornerShape(20.dp), color = MoSurfaceRaised, border = BorderStroke(1.dp, MoBorderSubtle)) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Text("Audio & Subtitles", style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary)
          MovieOrbitSecondaryButton(
            text = if (subtitlesEnabled) "Subtitles: On (Tap to turn off)" else "Subtitles: Off (Tap to turn on)",
            onClick = {
              subtitlesEnabled = !subtitlesEnabled
              Media3PlaybackManager.setSubtitlesEnabled(trackSelector, subtitlesEnabled)
            },
            modifier = Modifier.fillMaxWidth(),
          )
          if (audioTracks.isEmpty()) {
            Text(
              text = "Default audio track active (${movie?.language ?: "Original"}).",
              style = MaterialTheme.typography.bodySmall,
              color = MoTextSecondary,
            )
          } else {
            audioTracks.forEach { t ->
              Surface(
                onClick = {
                  Media3PlaybackManager.selectAudioTrack(exoPlayer, tracks, t.groupIndex)
                  showTrackDialog = false
                },
                shape = RoundedCornerShape(12.dp),
                color = if (t.isSelected) MoOrangePrimary.copy(alpha = 0.16f) else MoSurfaceSecondary,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = t.label + if (t.isSelected) " (Active)" else "",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MoTextPrimary,
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          }
          MovieOrbitPrimaryButton(text = "Done", onClick = { showTrackDialog = false }, modifier = Modifier.fillMaxWidth())
        }
      }
    }
  }
}

private fun formatMillis(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val hrs = totalSec / 3600L
  val mins = (totalSec % 3600L) / 60L
  val secs = totalSec % 60L
  return String.format("%d:%02d:%02d", hrs, mins, secs)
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
