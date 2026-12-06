package com.example.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.OrientationEventListener
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.ui.AspectRatioFrameLayout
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
import kotlin.math.abs
import kotlinx.coroutines.delay

enum class GestureHudType {
  NONE,
  BRIGHTNESS,
  VOLUME,
  SEEK,
  DOUBLE_TAP_SEEK,
}

private fun Context.findActivity(): Activity? {
  var ctx = this
  while (ctx is ContextWrapper) {
    if (ctx is Activity) return ctx
    ctx = ctx.baseContext
  }
  return null
}

/**
 * VLC-style Advanced Movie Player Screen:
 * - Landscape / Portrait orientation auto-detection via device sensors & explicit rotation toggle.
 * - Full-bleed immersive edge-to-edge layout in landscape (hides system bars).
 * - VLC gestures: vertical swipe left (Brightness), vertical swipe right (Volume), horizontal swipe (Live Seek Scrub).
 * - Full seeking & scrubbing preview even when video is paused (user can move back and forward smoothly).
 * - Double-tap left/right (-10s / +10s) with animated HUD feedback.
 * - Screen lock toggle (prevents accidental touch).
 * - Aspect ratio modes (Fit, Crop/Zoom, Stretch 16:9).
 * - Playback speeds (0.5x, 0.75x, 1.0x, 1.25x, 1.5x, 2.0x).
 * - 5-minute RAM buffer & 256MB local storage cache.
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
  val activity = remember(context) { context.findActivity() }
  val audioManager = remember(context) {
    context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  }
  val sessionId = remember(movie?.id) { "sess_${UUID.randomUUID()}" }

  var playbackSource by remember(movie?.id) { mutableStateOf<MovieOrbitRepository.PlaybackSourceInfo?>(null) }
  var adState by remember(movie?.id) { mutableStateOf<AdSessionState?>(null) }
  var activeAdBreak by remember { mutableStateOf<AdBreakDecision?>(null) }
  var adRemainingSec by remember { mutableIntStateOf(0) }
  var adElapsedSec by remember { mutableIntStateOf(0) }

  // Landscape, Fullscreen, and Screen Lock state
  var isLandscape by remember { mutableStateOf(false) }
  var isControlsLocked by remember { mutableStateOf(false) }
  var hideControls by remember { mutableStateOf(false) }

  // Player configurations (VLC Style)
  var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

  // Gesture HUD states
  var gestureHudType by remember { mutableStateOf(GestureHudType.NONE) }
  var gestureHudValue by remember { mutableStateOf("") }
  var gestureHudSubText by remember { mutableStateOf("") }
  var gestureHudProgress by remember { mutableFloatStateOf(0f) }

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

  var playerMode by remember(movie?.id) {
    mutableStateOf(if (movie == null) PlayerPreviewMode.UNAVAILABLE else PlayerPreviewMode.BUFFERING)
  }

  // Handle Back press: exit lock -> exit landscape -> exit player
  BackHandler(enabled = isControlsLocked || isLandscape || activeAdBreak != null) {
    when {
      isControlsLocked -> isControlsLocked = false
      isLandscape -> isLandscape = false
      activeAdBreak != null -> Unit
    }
  }

  // Synchronize Orientation and Immersive System Bars
  LaunchedEffect(isLandscape) {
    val window = activity?.window ?: return@LaunchedEffect
    val controller = WindowCompat.getInsetsController(window, window.decorView)
    if (isLandscape) {
      activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      controller.hide(WindowInsetsCompat.Type.systemBars())
      controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    } else {
      activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
      controller.show(WindowInsetsCompat.Type.systemBars())
    }
  }

  // Clean up orientation and system bars on exit
  DisposableEffect(activity) {
    onDispose {
      activity?.let { act ->
        act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val win = act.window
        val ctrl = WindowCompat.getInsetsController(win, win.decorView)
        ctrl.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }

  // Device orientation sensor auto-detection (detects when user tilts phone horizontally or vertically)
  DisposableEffect(context) {
    val listener = object : OrientationEventListener(context) {
      override fun onOrientationChanged(orientation: Int) {
        if (orientation == ORIENTATION_UNKNOWN || isControlsLocked) return
        // Auto-switch to landscape when turned sideways (70°..110° or 250°..290°)
        if ((orientation in 70..110 || orientation in 250..290) && !isLandscape) {
          isLandscape = true
        } else if ((orientation in 345..360 || orientation in 0..15 || orientation in 165..195) && isLandscape) {
          // Auto-switch to portrait when turned vertical
          isLandscape = false
        }
      }
    }
    if (listener.canDetectOrientation()) {
      listener.enable()
    }
    onDispose {
      listener.disable()
    }
  }

  // Load source, resume position, ad state
  LaunchedEffect(movie?.id) {
    if (movie == null) return@LaunchedEffect
    val src = resolveSource(movie.id)
    playbackSource = src
    val savedMs = loadInitialProgressMs(movie.id)
    currentPositionMs = savedMs
    val loadedAd = loadAdSessionState(movie.id, sessionId)
    adState = loadedAd
  }

  val playerPair = remember(playbackSource?.authHeaderValue) {
    Media3PlaybackManager.createMoviePlayer(context, playbackSource?.authHeaderValue)
  }
  val exoPlayer = playerPair.first
  val trackSelector = playerPair.second
  val adPlayer = remember { Media3PlaybackManager.createAdPlayer(context) }

  // ExoPlayer state listener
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
          onAnalyticsEvent("WATCH_PAUSE", m.id, sessionId, pos, pct)
        }
      }
      exoPlayer.removeListener(listener)
      exoPlayer.stop()
      exoPlayer.release()
      adPlayer.stop()
      adPlayer.release()
    }
  }

  // Prepare movie URI once resolved
  LaunchedEffect(playbackSource?.uri) {
    val src = playbackSource ?: return@LaunchedEffect
    Media3PlaybackManager.prepareUri(exoPlayer, src.uri, currentPositionMs)
    val preDecision = adState?.let {
      AdPlaybackScheduler.nextBreakToShow(
        contentPositionMs = 0L,
        movieDurationMs = maxOf(totalDurationMs, exoPlayer.duration, 1L),
        campaigns = activeAds,
        state = it,
      )
    }
    if (preDecision != null) {
      val updated = AdPlaybackScheduler.markBreakShown(adState!!, preDecision, 0L, totalDurationMs)
      adState = updated
      saveAdSessionState(updated)
      activeAdBreak = preDecision
      adRemainingSec = preDecision.campaign.durationSeconds.coerceAtLeast(5)
      adElapsedSec = 0
      onAdEvent(preDecision.campaign.id, "IMPRESSION", movie?.id ?: "", sessionId, preDecision.slotIndex)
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

  // Periodic playback ticker (updates timeline, checks mid-roll breaks)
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

  // Auto-dismiss HUD feedback
  LaunchedEffect(gestureHudType, gestureHudValue) {
    if (gestureHudType != GestureHudType.NONE) {
      delay(1_200L)
      gestureHudType = GestureHudType.NONE
    }
  }

  // Auto-hide controls after 4 seconds of playback
  LaunchedEffect(hideControls, exoPlayer.isPlaying, isControlsLocked) {
    if (!hideControls && exoPlayer.isPlaying && !isControlsLocked) {
      delay(4_000L)
      hideControls = true
    }
  }

  val title = movie?.title ?: "Movie Player"
  val subtitle = when {
    playbackSource?.isOfflineFile == true -> "${movie?.releaseYear ?: ""} · Downloaded for Offline"
    playbackSource?.isTdlibDirect == true -> "${movie?.releaseYear ?: ""} · Direct Channel Stream"
    movie != null -> "${movie.releaseYear} · Personal Channel Stream"
    else -> "No video source loaded"
  }

  // Safe seek function that works while playing AND while paused
  fun seekSmoothly(targetMs: Long) {
    val safeDur = maxOf(totalDurationMs, exoPlayer.duration, 1L)
    val clamped = targetMs.coerceIn(0L, safeDur)
    currentPositionMs = clamped
    exoPlayer.seekTo(clamped)
    movie?.let { m ->
      if (!exoPlayer.isPlaying) {
        onSaveProgress(m.id, clamped, safeDur, false)
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color.Black)
      .then(if (!isLandscape) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
  ) {
    // 1. VIDEO SURFACE & GESTURE LAYER
    Box(
      modifier = Modifier
        .fillMaxSize()
        .then(
          if (!isLandscape) {
            Modifier
              .padding(horizontal = 16.dp, vertical = 68.dp)
              .clip(RoundedCornerShape(22.dp))
              .border(1.dp, MoBorderSubtle, RoundedCornerShape(22.dp))
          } else {
            Modifier
          }
        )
        .pointerInput(isControlsLocked) {
          if (isControlsLocked) {
            detectTapGestures(onTap = { hideControls = false })
            return@pointerInput
          }
          detectTapGestures(
            onTap = {
              hideControls = !hideControls
            },
            onDoubleTap = { offset ->
              val w = size.width
              if (offset.x < w * 0.35f) {
                // Rewind 10 seconds
                seekSmoothly(exoPlayer.currentPosition - 10_000L)
                gestureHudType = GestureHudType.DOUBLE_TAP_SEEK
                gestureHudValue = "-10s"
              } else if (offset.x > w * 0.65f) {
                // Fast forward 10 seconds
                seekSmoothly(exoPlayer.currentPosition + 10_000L)
                gestureHudType = GestureHudType.DOUBLE_TAP_SEEK
                gestureHudValue = "+10s"
              } else {
                // Center double tap toggles play/pause
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
              }
            },
          )
        }
        .pointerInput(isControlsLocked) {
          if (isControlsLocked) return@pointerInput
          var totalDrag = Offset.Zero
          var dragDirection = 0 // 0 = none, 1 = horizontal seek, 2 = vertical brightness/vol
          var isLeftSide = false
          var startSeekMs = 0L

          detectDragGestures(
            onDragStart = { offset ->
              totalDrag = Offset.Zero
              dragDirection = 0
              isLeftSide = offset.x < size.width / 2f
              startSeekMs = exoPlayer.currentPosition
            },
            onDrag = { change, dragAmount ->
              change.consume()
              totalDrag += dragAmount
              if (dragDirection == 0) {
                if (abs(totalDrag.x) > abs(totalDrag.y) && abs(totalDrag.x) > 22f) {
                  dragDirection = 1
                } else if (abs(totalDrag.y) > abs(totalDrag.x) && abs(totalDrag.y) > 22f) {
                  dragDirection = 2
                }
              }

              if (dragDirection == 1) {
                // VLC Horizontal Seek Scrubbing
                val screenW = size.width.coerceAtLeast(1)
                val dur = maxOf(totalDurationMs, exoPlayer.duration, 1L)
                val deltaSec = (totalDrag.x / screenW * 90f).toLong()
                val target = (startSeekMs + deltaSec * 1_000L).coerceIn(0L, dur)
                seekSmoothly(target)
                gestureHudType = GestureHudType.SEEK
                gestureHudValue = formatMillis(target)
                gestureHudSubText = if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"
              } else if (dragDirection == 2) {
                val screenH = size.height.coerceAtLeast(1)
                val delta = -dragAmount.y / screenH
                if (isLeftSide) {
                  // VLC Left Vertical: Screen Brightness
                  val win = activity?.window
                  val currentB = win?.attributes?.screenBrightness ?: 0.5f
                  val curSafe = if (currentB < 0f) 0.5f else currentB
                  val nextB = (curSafe + delta).coerceIn(0.01f, 1.0f)
                  win?.attributes = win?.attributes?.apply { screenBrightness = nextB }
                  gestureHudType = GestureHudType.BRIGHTNESS
                  gestureHudProgress = nextB
                  gestureHudValue = "${(nextB * 100).toInt()}%"
                } else {
                  // VLC Right Vertical: Volume
                  val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                  val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                  val step = if (delta > 0) 1 else -1
                  if (abs(totalDrag.y) > 25f) {
                    val nextVol = (curVol + step).coerceIn(0, maxVol)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                    totalDrag = Offset(totalDrag.x, 0f)
                    gestureHudType = GestureHudType.VOLUME
                    gestureHudProgress = nextVol.toFloat() / maxVol.toFloat()
                    gestureHudValue = "${(nextVol * 100 / maxVol)}%"
                  }
                }
              }
            },
            onDragEnd = {
              dragDirection = 0
            },
            onDragCancel = {
              dragDirection = 0
            },
          )
        },
      contentAlignment = Alignment.Center,
    ) {
      val currentAd = activeAdBreak
      if (currentAd != null) {
        AndroidView(
          factory = { ctx ->
            PlayerView(ctx).apply {
              player = adPlayer
              useController = false
              setKeepContentOnPlayerReset(true)
            }
          },
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        AndroidView(
          factory = { ctx ->
            PlayerView(ctx).apply {
              player = exoPlayer
              useController = false
              setKeepContentOnPlayerReset(true)
              this.resizeMode = resizeMode
            }
          },
          update = { pv ->
            if (pv.player !== exoPlayer) pv.player = exoPlayer
            pv.resizeMode = resizeMode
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
      }

      // 2. VLC HUD OVERLAYS (Brightness, Volume, Seek, Double-Tap)
      AnimatedVisibility(
        visible = gestureHudType != GestureHudType.NONE,
        enter = fadeIn() + scaleIn(initialScale = 0.85f),
        exit = fadeOut() + scaleOut(targetScale = 0.85f),
      ) {
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = Color(0xDD111822),
          border = BorderStroke(1.dp, MoBorderSubtle),
          modifier = Modifier.padding(24.dp),
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
          ) {
            when (gestureHudType) {
              GestureHudType.BRIGHTNESS -> {
                Icon(
                  imageVector = Icons.Filled.Brightness6,
                  contentDescription = null,
                  tint = MoOrangePrimary,
                  modifier = Modifier.size(36.dp),
                )
                Text("Brightness $gestureHudValue", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                LinearProgressIndicator(
                  progress = { gestureHudProgress },
                  modifier = Modifier.width(130.dp).height(6.dp).clip(CircleShape),
                  color = MoOrangePrimary,
                  trackColor = MoSurfaceSecondary,
                )
              }
              GestureHudType.VOLUME -> {
                Icon(
                  imageVector = if (gestureHudProgress <= 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                  contentDescription = null,
                  tint = MoOrangePrimary,
                  modifier = Modifier.size(36.dp),
                )
                Text("Volume $gestureHudValue", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
                LinearProgressIndicator(
                  progress = { gestureHudProgress },
                  modifier = Modifier.width(130.dp).height(6.dp).clip(CircleShape),
                  color = MoOrangePrimary,
                  trackColor = MoSurfaceSecondary,
                )
              }
              GestureHudType.SEEK -> {
                Text(gestureHudValue, style = MaterialTheme.typography.headlineSmall, color = MoTextPrimary, fontWeight = FontWeight.Bold)
                Text(gestureHudSubText, style = MaterialTheme.typography.titleMedium, color = MoOrangePrimary)
              }
              GestureHudType.DOUBLE_TAP_SEEK -> {
                Icon(
                  imageVector = if (gestureHudValue.startsWith("-")) Icons.Filled.Replay10 else Icons.Filled.FastForward,
                  contentDescription = null,
                  tint = MoOrangePrimary,
                  modifier = Modifier.size(38.dp),
                )
                Text(gestureHudValue, style = MaterialTheme.typography.titleLarge, color = MoTextPrimary, fontWeight = FontWeight.Bold)
              }
              GestureHudType.NONE -> Unit
            }
          }
        }
      }

      // Buffering or Error Overlays
      if (playerMode == PlayerPreviewMode.BUFFERING && activeAdBreak == null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
          CircularProgressIndicator(color = MoOrangePrimary, modifier = Modifier.size(36.dp), strokeWidth = 3.dp)
          Spacer(modifier = Modifier.height(14.dp))
          Text("Buffering stream...", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
        }
      } else if (playerMode == PlayerPreviewMode.ERROR && activeAdBreak == null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp)) {
          Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MoError, modifier = Modifier.size(44.dp))
          Spacer(modifier = Modifier.height(10.dp))
          Text(errorMessage ?: "Playback interrupted", style = MaterialTheme.typography.titleMedium, color = MoTextPrimary)
          Spacer(modifier = Modifier.height(14.dp))
          MovieOrbitPrimaryButton(
            text = "Retry",
            onClick = {
              errorMessage = null
              playerMode = PlayerPreviewMode.BUFFERING
              exoPlayer.prepare()
              exoPlayer.play()
            },
            leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, tint = MoBackground, modifier = Modifier.size(16.dp)) },
          )
        }
      }
    }

    // 3. SCREEN LOCK PILL (When screen is locked, VLC style)
    if (isControlsLocked) {
      Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopStart) {
        Surface(
          onClick = { isControlsLocked = false },
          shape = CircleShape,
          color = Color(0xDD111822),
          border = BorderStroke(1.dp, MoOrangePrimary),
          modifier = Modifier.padding(top = 16.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Lock, contentDescription = "Unlock controls", tint = MoOrangePrimary, modifier = Modifier.size(18.dp))
            Text("Controls Locked (Tap to Unlock)", style = MaterialTheme.typography.labelMedium, color = MoTextPrimary)
          }
        }
      }
    }

    // 4. FLOATING TOP CONTROLS (Title, Subtitle, Lock, Aspect, Speed, Rotate, Close)
    if (!hideControls && !isControlsLocked && activeAdBreak == null) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.TopCenter)
          .background(
            Brush.verticalGradient(
              colors = listOf(Color(0xE60A0E14), Color(0x990A0E14), Color.Transparent),
            )
          )
          .padding(horizontal = 16.dp, vertical = 12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Back button
          Surface(
            onClick = {
              if (isLandscape) {
                isLandscape = false
              } else {
                onClose()
              }
            },
            shape = CircleShape,
            color = Color(0xAA171D26),
            border = BorderStroke(1.dp, MoBorderSubtle),
            modifier = Modifier.size(42.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = if (isLandscape) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Filled.Close,
                contentDescription = "Back",
                tint = MoTextPrimary,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          // Movie Title
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
          ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MoTextPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MoTextSecondary, maxLines = 1)
          }

          // VLC Top Action Buttons: Lock, Aspect Ratio, Speed, Rotate, Settings
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // Lock
            Surface(
              onClick = { isControlsLocked = true },
              shape = CircleShape,
              color = Color(0xAA171D26),
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.LockOpen, contentDescription = "Lock controls", tint = MoTextSecondary, modifier = Modifier.size(18.dp))
              }
            }

            // Aspect Ratio toggle
            Surface(
              onClick = {
                resizeMode = when (resizeMode) {
                  AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                  AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                  else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                val label = when (resizeMode) {
                  AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit"
                  AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Crop / Fill"
                  else -> "Stretch 16:9"
                }
                gestureHudType = GestureHudType.NONE
              },
              shape = CircleShape,
              color = Color(0xAA171D26),
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.AspectRatio, contentDescription = "Aspect Ratio", tint = MoTextPrimary, modifier = Modifier.size(18.dp))
              }
            }

            // Playback Speed cycle (0.5x, 0.75x, 1x, 1.25x, 1.5x, 2x)
            Surface(
              onClick = {
                playbackSpeed = when (playbackSpeed) {
                  1.0f -> 1.25f
                  1.25f -> 1.5f
                  1.5f -> 2.0f
                  2.0f -> 0.5f
                  0.5f -> 0.75f
                  else -> 1.0f
                }
                exoPlayer.setPlaybackSpeed(playbackSpeed)
              },
              shape = CircleShape,
              color = Color(0xAA171D26),
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text("${playbackSpeed}x", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MoOrangePrimary, fontWeight = FontWeight.Bold)
              }
            }

            // Explicit Rotation / Landscape Toggle
            Surface(
              onClick = { isLandscape = !isLandscape },
              shape = CircleShape,
              color = if (isLandscape) MoOrangePrimary.copy(alpha = 0.25f) else Color(0xAA171D26),
              border = BorderStroke(1.dp, if (isLandscape) MoOrangePrimary else MoBorderSubtle),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isLandscape) Icons.Filled.FullscreenExit else Icons.Filled.ScreenRotation,
                  contentDescription = "Rotate orientation",
                  tint = if (isLandscape) MoOrangePrimary else MoTextPrimary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }

            // Subtitle & Audio tracks
            Surface(
              onClick = { showTrackDialog = true },
              shape = CircleShape,
              color = Color(0xAA171D26),
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Settings, contentDescription = "Tracks", tint = MoTextPrimary, modifier = Modifier.size(18.dp))
              }
            }
          }
        }
      }
    }

    // 5. FLOATING BOTTOM CONTROLS (Play/Pause, Live Seek Slider while Paused, -10s/+10s, Sound, Fullscreen)
    if (!hideControls && !isControlsLocked && activeAdBreak == null) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .align(Alignment.BottomCenter)
          .background(
            Brush.verticalGradient(
              colors = listOf(Color.Transparent, Color(0x990A0E14), Color(0xF20A0E14)),
            )
          )
          .padding(horizontal = 18.dp, vertical = 14.dp),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          // Seekbar that allows moving forward and back even when video is paused
          val safeDur = totalDurationMs.coerceAtLeast(1L)
          val fraction = (currentPositionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

          Slider(
            value = fraction,
            onValueChange = { nextFraction ->
              val targetMs = (safeDur * nextFraction).toLong()
              seekSmoothly(targetMs)
            },
            colors = SliderDefaults.colors(
              thumbColor = MoOrangePrimary,
              activeTrackColor = MoOrangePrimary,
              inactiveTrackColor = MoSurfaceSecondary,
            ),
            modifier = Modifier.fillMaxWidth().height(28.dp),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(formatMillis(currentPositionMs), style = MaterialTheme.typography.bodySmall, color = MoTextPrimary)
            Text(formatMillis(totalDurationMs), style = MaterialTheme.typography.bodySmall, color = MoTextMuted)
          }

          Spacer(modifier = Modifier.height(10.dp))

          // Controls Row: Rewind 10s, Play/Pause, Forward 10s, Sound, Subtitles, Orientation
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            // Left options (Mute, Subtitles)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
              Surface(
                onClick = {
                  isMuted = !isMuted
                  exoPlayer.volume = if (isMuted) 0f else 1f
                },
                shape = CircleShape,
                color = Color(0xAA171D26),
                border = BorderStroke(1.dp, MoBorderSubtle),
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Sound",
                    tint = if (isMuted) MoError else MoTextPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }

              Surface(
                onClick = {
                  subtitlesEnabled = !subtitlesEnabled
                  Media3PlaybackManager.setSubtitlesEnabled(trackSelector, subtitlesEnabled)
                },
                shape = CircleShape,
                color = if (subtitlesEnabled) MoOrangePrimary.copy(alpha = 0.22f) else Color(0xAA171D26),
                border = BorderStroke(1.dp, if (subtitlesEnabled) MoOrangePrimary else MoBorderSubtle),
                modifier = Modifier.size(40.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.Filled.ClosedCaption,
                    contentDescription = "Subtitles",
                    tint = if (subtitlesEnabled) MoOrangePrimary else MoTextSecondary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }

            // Center: Rewind 10s, Play/Pause, Forward 10s (works while paused & playing)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
              Surface(
                onClick = {
                  seekSmoothly(exoPlayer.currentPosition - 10_000L)
                },
                shape = CircleShape,
                color = Color(0xAA171D26),
                border = BorderStroke(1.dp, MoBorderSubtle),
                modifier = Modifier.size(46.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Filled.Replay10, contentDescription = "Rewind 10s", tint = MoTextPrimary, modifier = Modifier.size(22.dp))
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
                modifier = Modifier.size(56.dp).testTag("player_play_pause_button"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (playerMode == PlayerPreviewMode.PLAYING) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = "Play or Pause",
                    tint = MoBackground,
                    modifier = Modifier.size(30.dp),
                  )
                }
              }

              Surface(
                onClick = {
                  seekSmoothly(exoPlayer.currentPosition + 10_000L)
                },
                shape = CircleShape,
                color = Color(0xAA171D26),
                border = BorderStroke(1.dp, MoBorderSubtle),
                modifier = Modifier.size(46.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.Filled.FastForward, contentDescription = "Forward 10s", tint = MoTextPrimary, modifier = Modifier.size(22.dp))
                }
              }
            }

            // Right: Orientation Toggle
            Surface(
              onClick = { isLandscape = !isLandscape },
              shape = CircleShape,
              color = Color(0xAA171D26),
              border = BorderStroke(1.dp, MoBorderSubtle),
              modifier = Modifier.size(40.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = if (isLandscape) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                  contentDescription = "Fullscreen",
                  tint = MoTextPrimary,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
          }
        }
      }
    }
  }

  // 6. AUDIO & SUBTITLE TRACK SELECTION DIALOG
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
