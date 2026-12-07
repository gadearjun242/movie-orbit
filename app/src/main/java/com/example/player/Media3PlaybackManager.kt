package com.example.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.example.network.MovieOrbitNetworkClient
import com.example.security.DeviceCryptoVault
import com.example.telegram.TdlibClientHost
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

data class SelectableTrackInfo(
  val groupIndex: Int,
  val label: String,
  val languageCode: String,
  val isSelected: Boolean,
)

/**
 * Factory and helper for MovieOrbit's AndroidX Media3 ExoPlayer instances:
 * - Capped 48 MB RAM buffer (prevents OOM & GC stutters on long streams) paired with a
 *   512 MB LRU disk SimpleCache covering 5+ minutes of smooth forward/backward scrubbing.
 * - Routes BOTH HTTP Byte-Range streams and tdlib:// streams through CacheDataSource so
 *   paused/repeated playback and backward seeks read instantaneously from local disk cache.
 * - Uses OkHttp with connection pooling & automatic JWT refresh for HTTP fallback streams.
 */
@OptIn(UnstableApi::class)
object Media3PlaybackManager {

  private const val VIDEO_DISK_CACHE_BYTES = 512L * 1024L * 1024L // 512 MB (~5+ min 1080p scrubbing cache)
  private const val RAM_TARGET_BUFFER_BYTES = 48 * 1024 * 1024 // 48 MB RAM cap to prevent GC stalls
  private const val HTTP_CHUNK_BYTES = 2L * 1024L * 1024L // 2 MB per HTTP range request (fits Vercel serverless limits)

  internal fun parseContentRangeTotal(contentRange: String?): Long? {
    if (contentRange.isNullOrBlank()) return null
    val slashIdx = contentRange.lastIndexOf('/')
    if (slashIdx < 0 || slashIdx >= contentRange.length - 1) return null
    val totalPart = contentRange.substring(slashIdx + 1).trim()
    if (totalPart == "*") return null
    return totalPart.toLongOrNull()?.takeIf { it > 0L }
  }

  @Volatile
  private var videoCache: SimpleCache? = null
  private val cacheLock = Any()

  @Volatile
  private var sharedStreamHttpClient: OkHttpClient? = null

  private fun getOrCreateStreamOkHttp(context: Context): OkHttpClient {
    sharedStreamHttpClient?.let { return it }
    return synchronized(cacheLock) {
      sharedStreamHttpClient ?: MovieOrbitNetworkClient(DeviceCryptoVault(context.applicationContext))
        .okHttpClient
        .newBuilder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .build()
        .also { sharedStreamHttpClient = it }
    }
  }

  @OptIn(UnstableApi::class)
  fun getOrCreateVideoCache(context: Context): SimpleCache {
    val existing = videoCache
    if (existing != null) return existing
    return synchronized(cacheLock) {
      videoCache ?: run {
        val cacheFolder = File(context.cacheDir, "movieorbit_video_cache").apply { mkdirs() }
        val evictor = LeastRecentlyUsedCacheEvictor(VIDEO_DISK_CACHE_BYTES)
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
          cache.keys.toList().forEach { key ->
            runCatching { cache.removeResource(key) }
          }
        } else {
          File(context.cacheDir, "movieorbit_video_cache").deleteRecursively()
        }
      }
    }
  }

  /**
   * Trims stale stream cache entries when the user is no longer watching, keeping recent replay
   * snappy while freeing storage after inactivity.
   */
  @OptIn(UnstableApi::class)
  fun trimStaleVideoCache(context: Context, maxKeepBytes: Long = 256L * 1024L * 1024L) {
    runCatching {
      val cache = videoCache ?: return
      if (cache.cacheSpace <= maxKeepBytes) return
      val keys = cache.keys.toList()
      for (key in keys) {
        if (cache.cacheSpace <= maxKeepBytes) break
        runCatching { cache.removeResource(key) }
      }
    }
  }

  /**
   * OkHttp-backed Media3 DataSource supporting bounded 2 MB Byte-Range chunking, HTTP/2 connection
   * pooling, and automatic JWT refresh via [MovieOrbitNetworkClient] without recreating ExoPlayer.
   */
  @OptIn(UnstableApi::class)
  private class OkHttpRangeDataSource(
    private val okHttpClient: OkHttpClient,
    private val defaultAuthHeader: String? = null,
  ) : BaseDataSource(/* isNetwork = */ true) {

    private var activeCall: Call? = null
    private var response: Response? = null
    private var responseStream: InputStream? = null
    private var activeUri: Uri? = null
    private var currentPosition: Long = 0L
    private var requestedEndExclusive: Long = C.LENGTH_UNSET.toLong()
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var lastResponseWasPartial: Boolean = false
    private var lastResponseHeaders: Map<String, List<String>> = emptyMap()
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
      transferInitializing(dataSpec)
      activeUri = dataSpec.uri
      currentPosition = dataSpec.position
      requestedEndExclusive = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
        dataSpec.position + dataSpec.length
      } else {
        C.LENGTH_UNSET.toLong()
      }

      val totalFromHeader = openChunkAt(currentPosition)
      bytesRemaining = when {
        dataSpec.length != C.LENGTH_UNSET.toLong() && totalFromHeader != null ->
          minOf(dataSpec.length, (totalFromHeader - currentPosition).coerceAtLeast(0L))
        dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
        totalFromHeader != null -> (totalFromHeader - currentPosition).coerceAtLeast(0L)
        else -> {
          val contentLen = response?.body?.contentLength() ?: -1L
          if (contentLen >= 0L && !lastResponseWasPartial) contentLen else C.LENGTH_UNSET.toLong()
        }
      }

      opened = true
      transferStarted(dataSpec)
      return bytesRemaining
    }

    private fun openChunkAt(start: Long): Long? {
      closeQuietly()
      val uri = activeUri ?: throw IOException("Missing stream URI")
      val reqBuilder = Request.Builder().url(uri.toString())
      if (!defaultAuthHeader.isNullOrBlank()) {
        reqBuilder.header("Authorization", defaultAuthHeader)
      }

      val maxChunkEnd = start + HTTP_CHUNK_BYTES - 1L
      val chunkEnd = if (requestedEndExclusive != C.LENGTH_UNSET.toLong()) {
        minOf(maxChunkEnd, requestedEndExclusive - 1L).coerceAtLeast(start)
      } else {
        maxChunkEnd
      }
      reqBuilder.header("Range", "bytes=$start-$chunkEnd")

      val call = okHttpClient.newCall(reqBuilder.build())
      activeCall = call
      val res = try {
        call.execute()
      } catch (e: IOException) {
        throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)
      }
      response = res
      lastResponseHeaders = res.headers.toMultimap()

      if (!res.isSuccessful && res.code != 206) {
        val code = res.code
        closeQuietly()
        when (code) {
          416 -> throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
          401, 403 -> throw DataSourceException(
            IOException("HTTP stream unauthorized ($code)"),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
          )
          404 -> throw DataSourceException(
            IOException("HTTP stream not found (404)"),
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
          )
          else -> throw DataSourceException(
            IOException("HTTP stream returned $code"),
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
          )
        }
      }

      lastResponseWasPartial = (res.code == 206)
      val body = res.body ?: run {
        closeQuietly()
        throw IOException("Empty HTTP stream body")
      }
      responseStream = body.byteStream()
      return parseContentRangeTotal(res.header("Content-Range"))
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
      if (length == 0) return 0
      if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
      var stream = responseStream ?: return C.RESULT_END_OF_INPUT

      val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
        minOf(length.toLong(), bytesRemaining).toInt()
      } else {
        length
      }
      var read = try {
        stream.read(buffer, offset, toRead)
      } catch (e: IOException) {
        throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
      }

      if (read == -1) {
        val canAdvanceChunk = lastResponseWasPartial &&
          (bytesRemaining == C.LENGTH_UNSET.toLong() || bytesRemaining > 0L)
        if (!canAdvanceChunk) {
          return C.RESULT_END_OF_INPUT
        }
        // Fetch next 2 MB range chunk seamlessly
        val total = openChunkAt(currentPosition)
        if (bytesRemaining == C.LENGTH_UNSET.toLong() && total != null) {
          bytesRemaining = (total - currentPosition).coerceAtLeast(0L)
          if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        }
        stream = responseStream ?: return C.RESULT_END_OF_INPUT
        val nextToRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
          minOf(length.toLong(), bytesRemaining).toInt()
        } else {
          length
        }
        read = try {
          stream.read(buffer, offset, nextToRead)
        } catch (e: IOException) {
          throw DataSourceException(e, PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
        }
        if (read == -1) {
          return C.RESULT_END_OF_INPUT
        }
      }

      currentPosition += read
      if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
        bytesRemaining -= read
      }
      bytesTransferred(read)
      return read
    }

    override fun getUri(): Uri? = activeUri

    override fun getResponseHeaders(): Map<String, List<String>> = lastResponseHeaders

    override fun close() {
      activeUri = null
      closeQuietly()
      if (opened) {
        opened = false
        transferEnded()
      }
    }

    private fun closeQuietly() {
      runCatching { responseStream?.close() }
      runCatching { response?.close() }
      runCatching { activeCall?.cancel() }
      responseStream = null
      response = null
      activeCall = null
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
    authHeaderValue: String? = null,
  ): Pair<ExoPlayer, DefaultTrackSelector> {
    val trackSelector = DefaultTrackSelector(context)
    val okHttp = getOrCreateStreamOkHttp(context)
    val httpFactory = DataSource.Factory { OkHttpRangeDataSource(okHttp, authHeaderValue) }
    val defaultFactory = DefaultDataSource.Factory(context, httpFactory)

    val tdlibFactory = TdlibStreamingDataSource.Factory(TdlibClientHost.getInstance(context))
    val upstreamDispatchFactory = DataSource.Factory {
      SchemeDispatchDataSource(
        defaultDelegate = defaultFactory.createDataSource(),
        tdlibDelegate = tdlibFactory.createDataSource(),
      )
    }

    // Wrap BOTH HTTP & TDLib streams in SimpleCache (512 MB disk LRU for 5+ min replay & seek),
    // bypassing SimpleCache only for local offline file:// URIs automatically via FileDataSource.
    val cache = getOrCreateVideoCache(context)
    val cachedUpstreamFactory = CacheDataSource.Factory()
      .setCache(cache)
      .setUpstreamDataSourceFactory(upstreamDispatchFactory)
      .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    val finalFactory = DataSource.Factory {
      val cachedDs = cachedUpstreamFactory.createDataSource()
      val fileDs = DefaultDataSource.Factory(context).createDataSource()
      object : DataSource {
        private var active: DataSource? = null
        override fun addTransferListener(transferListener: TransferListener) {
          cachedDs.addTransferListener(transferListener)
          fileDs.addTransferListener(transferListener)
        }
        override fun open(dataSpec: DataSpec): Long {
          val ds = if (dataSpec.uri.scheme == "file" || dataSpec.uri.scheme == "content") fileDs else cachedDs
          active = ds
          return ds.open(dataSpec)
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
          active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
        override fun getUri(): Uri? = active?.uri
        override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()
        override fun close() {
          try {
            active?.close()
          } finally {
            active = null
          }
        }
      }
    }
    val mediaSourceFactory = DefaultMediaSourceFactory(finalFactory)

    // Balanced RAM buffer (capped at 48 MB so long movies never cause GC lag/OOM) + 512 MB disk SimpleCache
    val movieLoadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        30_000,
        120_000,
        1_200,
        2_500,
      )
      .setTargetBufferBytes(RAM_TARGET_BUFFER_BYTES)
      .setPrioritizeTimeOverSizeThresholds(false)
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
