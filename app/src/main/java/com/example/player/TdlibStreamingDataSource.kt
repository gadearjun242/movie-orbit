package com.example.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import com.example.telegram.TdlibChannelVideoFile
import com.example.telegram.TdlibClientHost
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

/**
 * Custom AndroidX Media3 DataSource bridging ExoPlayer seek/read byte offsets directly to
 * TDLib's native synchronous byte-range downloader (TdlibClientHost.downloadByteSlice).
 *
 * Enables instant start-up and scrubbing on movie files up to Telegram's 2 GB free limit
 * from the user's personal private channel with <2 MB peak streaming buffer memory.
 *
 * URI format: tdlib://channel/{telegramChannelId}/msg/{botServerMessageId}
 */
@OptIn(UnstableApi::class)
class TdlibStreamingDataSource(
  private val tdlibHost: TdlibClientHost,
) : BaseDataSource(/* isNetwork = */ true) {

  companion object {
    const val SCHEME = "tdlib"

    fun buildStreamUri(telegramChannelId: String, deliveredMessageId: Long): Uri =
      Uri.Builder()
        .scheme(SCHEME)
        .authority("channel")
        .appendPath(telegramChannelId.trim())
        .appendPath("msg")
        .appendPath(deliveredMessageId.toString())
        .build()

    fun parseChannelAndMessage(uri: Uri): Pair<Long, Long>? =
      parseChannelAndMessageString(uri.toString())

    fun parseChannelAndMessageString(uriString: String): Pair<Long, Long>? {
      val trimmed = uriString.trim()
      val prefix = "$SCHEME://channel/"
      if (!trimmed.startsWith(prefix)) return null
      val remainder = trimmed.removePrefix(prefix).substringBefore('?').substringBefore('#')
      val segments = remainder.split('/').filter { it.isNotEmpty() }
      // Expected segments: [channelId, "msg", messageId]
      if (segments.size < 3 || segments[1] != "msg") return null
      val channelId = segments[0].toLongOrNull() ?: return null
      val messageId = segments[2].toLongOrNull() ?: return null
      if (channelId == 0L || messageId <= 0L) return null
      return channelId to messageId
    }
  }

  class Factory(private val tdlibHost: TdlibClientHost) : DataSource.Factory {
    override fun createDataSource(): DataSource = TdlibStreamingDataSource(tdlibHost)
  }

  private var activeUri: Uri? = null
  private var activeFile: TdlibChannelVideoFile? = null
  private var position: Long = 0L
  private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
  private var opened: Boolean = false

  override fun open(dataSpec: DataSpec): Long {
    val uri = dataSpec.uri
    val (channelId, serverMsgId) = parseChannelAndMessage(uri)
      ?: throw IOException("Unsupported TDLib stream URI: $uri")

    transferInitializing(dataSpec)
    activeUri = uri

    val resolved = runBlocking(Dispatchers.IO) {
      tdlibHost.resolveChannelVideoFile(channelId, serverMsgId)
    }
    activeFile = resolved
    position = dataSpec.position

    val total = resolved.totalSize
    if (total > 0L && position > total) {
      throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
    }

    bytesRemaining = when {
      dataSpec.length != C.LENGTH_UNSET.toLong() && total > 0L ->
        minOf(dataSpec.length, (total - position).coerceAtLeast(0L))
      dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
      total > 0L -> (total - position).coerceAtLeast(0L)
      else -> C.LENGTH_UNSET.toLong()
    }

    opened = true
    transferStarted(dataSpec)
    return bytesRemaining
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
    if (length == 0) return 0
    if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
    val file = activeFile ?: throw IOException("TDLib file metadata unavailable.")

    val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
      minOf(length.toLong(), bytesRemaining).toInt()
    } else {
      length
    }
    if (toRead <= 0) return C.RESULT_END_OF_INPUT

    val slice = runBlocking(Dispatchers.IO) {
      tdlibHost.downloadByteSlice(
        fileId = file.fileId,
        offset = position,
        length = toRead,
        totalSize = file.totalSize,
      )
    }
    if (slice.isEmpty()) {
      return C.RESULT_END_OF_INPUT
    }

    System.arraycopy(slice, 0, buffer, offset, slice.size)
    position += slice.size
    if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
      bytesRemaining -= slice.size
    }
    bytesTransferred(slice.size)
    return slice.size
  }

  override fun getUri(): Uri? = activeUri

  override fun close() {
    activeUri = null
    activeFile = null
    if (opened) {
      opened = false
      transferEnded()
    }
  }
}
