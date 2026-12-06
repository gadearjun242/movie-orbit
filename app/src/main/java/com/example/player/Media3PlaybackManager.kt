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
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.telegram.TdlibClientHost
import java.io.File

data class SelectableTrackInfo(
  val groupIndex: Int,
  val label: String,
  val languageCode: String,
  val isSelected: Boolean,
)

/**
 * Factory and helper for MovieOrbit's AndroidX Media3 ExoPlayer instances:
 * - 5-minute playback buffer in RAM (up to 300_000 ms) with instant 1.5s startup.
 * - 256 MB LRU disk cache for seamless HTTP scrubbing and low-bandwidth replay.
 * - Routes tdlib://channel/.../msg/... URIs to TdlibStreamingDataSource for 2 GB user-side streaming.
 * - Attaches Authorization Bearer header for fallback HTTP Byte-Range streams.
 * - Exposes subtitle & audio track controls via DefaultTrackSelector.
 */
object Media3PlaybackManager {

  @Volatile
  private var videoCache: SimpleCache? = null
  private val cacheLock = Any()

  @OptIn(UnstableApi::class)
  fun getOrCreateVideoCache(context: Context): SimpleCache {
    val existing = videoCache
    if (existing != null) return existing
    return synchronized(cacheLock) {
      videoCache ?: run {
        val cacheFolder = File(context.cacheDir, "movieorbit_video_cache").apply { mkdirs() }
        val evictor = LeastRecentlyUsedCacheEvictor(256L * 1024 * 1024)
        val databaseProvider = StandaloneDatabaseProvider(context)
        SimpleCache(cacheFolder, evictor, databaseProvider).also { videoCache = it }
      }
    }
  }

  @OptIn(UnstableApi::class)
  fun clearVideoCache(context: Context) {
    runCatching {
      synchronized(cacheLock) {
        val cache = videoCache
        if (cache != null) {
          cache.keys.forEach { key ->
            runCatching { cache.removeResource(key) }
          }
        } else {
          File(context.cacheDir, "movieorbit_video_cache").deleteRecursively()
        }
      }
    }
  }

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

    val cache = getOrCreateVideoCache(context)
    val cachedDataSourceFactory = CacheDataSource.Factory()
      .setCache(cache)
      .setUpstreamDataSourceFactory(defaultFactory)
      .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    val tdlibFactory = TdlibStreamingDataSource.Factory(TdlibClientHost.getInstance(context))
    val combinedFactory = DataSource.Factory {
      SchemeDispatchDataSource(
        defaultDelegate = cachedDataSourceFactory.createDataSource(),
        tdlibDelegate = tdlibFactory.createDataSource(),
      )
    }
    val mediaSourceFactory = DefaultMediaSourceFactory(combinedFactory)

    // 5-minute RAM buffer: minBufferMs = 150_000 (2.5m), maxBufferMs = 300_000 (5m)
    val movieLoadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        150_000,
        300_000,
        1_500,
        3_000,
      )
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()

    val player = ExoPlayer.Builder(context)
      .setTrackSelector(trackSelector)
      .setMediaSourceFactory(mediaSourceFactory)
      .setLoadControl(movieLoadControl)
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
    val adLoadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        5_000,
        12_000,
        1_000,
        2_000,
      )
      .setPrioritizeTimeOverSizeThresholds(true)
      .build()

    return ExoPlayer.Builder(context)
      .setMediaSourceFactory(mediaSourceFactory)
      .setLoadControl(adLoadControl)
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
