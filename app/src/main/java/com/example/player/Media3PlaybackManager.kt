package com.example.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.telegram.TdlibClientHost

data class SelectableTrackInfo(
  val groupIndex: Int,
  val label: String,
  val languageCode: String,
  val isSelected: Boolean,
)

/**
 * Factory and helper for MovieOrbit's AndroidX Media3 ExoPlayer instances:
 * - Routes tdlib://channel/.../msg/... URIs to TdlibStreamingDataSource for 2 GB user-side streaming.
 * - Attaches Authorization Bearer header for fallback HTTP Byte-Range streams.
 * - Supports verified local offline MP4 URIs transparently via DefaultDataSource.
 * - Exposes subtitle & audio track controls via DefaultTrackSelector.
 */
object Media3PlaybackManager {

  @OptIn(UnstableApi::class)
  private class SchemeDispatchDataSource(
    private val defaultDelegate: DataSource,
    private val tdlibDelegate: DataSource,
  ) : DataSource {
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
      defaultDelegate.addTransferListener(transferListener)
      tdlibDelegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
      val chosen = if (dataSpec.uri.scheme == TdlibStreamingDataSource.SCHEME) {
        tdlibDelegate
      } else {
        defaultDelegate
      }
      activeDelegate = chosen
      return chosen.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
      activeDelegate?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
      activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
      try {
        activeDelegate?.close()
      } finally {
        activeDelegate = null
      }
    }
  }

  @OptIn(UnstableApi::class)
  fun createMoviePlayer(
    context: Context,
    authHeaderValue: String?,
  ): Pair<ExoPlayer, DefaultTrackSelector> {
    val trackSelector = DefaultTrackSelector(context)
    val httpFactory = DefaultHttpDataSource.Factory()
      .setAllowCrossProtocolRedirects(true)
      .setConnectTimeoutMs(10_000)
      .setReadTimeoutMs(25_000)
    if (!authHeaderValue.isNullOrBlank()) {
      httpFactory.setDefaultRequestProperties(mapOf("Authorization" to authHeaderValue))
    }
    val defaultFactory = DefaultDataSource.Factory(context, httpFactory)
    val tdlibFactory = TdlibStreamingDataSource.Factory(TdlibClientHost.getInstance(context))
    val combinedFactory = DataSource.Factory {
      SchemeDispatchDataSource(
        defaultDelegate = defaultFactory.createDataSource(),
        tdlibDelegate = tdlibFactory.createDataSource(),
      )
    }
    val mediaSourceFactory = DefaultMediaSourceFactory(combinedFactory)

    val player = ExoPlayer.Builder(context)
      .setTrackSelector(trackSelector)
      .setMediaSourceFactory(mediaSourceFactory)
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(C.USAGE_MEDIA)
          .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
          .build(),
        true,
      )
      .setHandleAudioBecomingNoisy(true)
      .build()

    return player to trackSelector
  }

  @OptIn(UnstableApi::class)
  fun createAdPlayer(context: Context): ExoPlayer {
    val httpFactory = DefaultHttpDataSource.Factory()
      .setAllowCrossProtocolRedirects(true)
      .setConnectTimeoutMs(8_000)
      .setReadTimeoutMs(15_000)
    val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
    return ExoPlayer.Builder(context)
      .setMediaSourceFactory(mediaSourceFactory)
      .build()
  }

  fun prepareUri(player: ExoPlayer, uri: Uri, resumePositionMs: Long) {
    player.setMediaItem(MediaItem.fromUri(uri))
    if (resumePositionMs > 0L) {
      player.seekTo(resumePositionMs)
    }
    player.prepare()
  }

  fun setSubtitlesEnabled(trackSelector: DefaultTrackSelector, enabled: Boolean) {
    trackSelector.parameters = trackSelector.buildUponParameters()
      .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !enabled)
      .build()
  }

  fun extractAudioTracks(tracks: Tracks): List<SelectableTrackInfo> {
    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    return audioGroups.mapIndexed { idx, group ->
      val fmt = if (group.length > 0) group.getTrackFormat(0) else null
      val lang = fmt?.language ?: "und"
      val label = fmt?.label?.takeIf { it.isNotBlank() }
        ?: lang.uppercase().takeIf { it != "UND" }
        ?: "Audio Track ${idx + 1}"
      SelectableTrackInfo(
        groupIndex = idx,
        label = label,
        languageCode = lang,
        isSelected = group.isSelected,
      )
    }
  }

  fun selectAudioTrack(player: ExoPlayer, tracks: Tracks, groupIndex: Int) {
    val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val target = audioGroups.getOrNull(groupIndex) ?: return
    val params = player.trackSelectionParameters.buildUpon()
      .setOverrideForType(TrackSelectionOverride(target.mediaTrackGroup, 0))
      .build()
    player.trackSelectionParameters = params
  }
}
