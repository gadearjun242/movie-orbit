package com.example.telegram

import android.content.Context
import android.util.Log
import io.github.tdlibandroid.ktx.TdClient
import io.github.tdlibandroid.ktx.TdException
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi

sealed interface TdlibAuthStage {
  data object Uninitialized : TdlibAuthStage
  data object Initializing : TdlibAuthStage
  data object WaitPhoneNumber : TdlibAuthStage
  data class WaitQrConfirmation(val qrLink: String) : TdlibAuthStage
  data class WaitCode(val deliveryHint: String = "") : TdlibAuthStage
  data class WaitPassword(val passwordHint: String = "") : TdlibAuthStage
  data class Ready(
    val userId: Long,
    val displayName: String,
    val username: String,
  ) : TdlibAuthStage
  data class Error(val message: String) : TdlibAuthStage
}

data class TdlibChannelVideoFile(
  val channelId: Long,
  val serverMessageId: Long,
  val tdMessageId: Long,
  val fileId: Int,
  val remoteUniqueId: String,
  val totalSize: Long,
  val mimeType: String,
  val fileName: String,
  val localPath: String,
)

/**
 * Application-wide TDLib MTProto engine modeled for high-throughput pipelined streaming & downloads:
 * - Runs libtdjson.so natively inside filesDir/tdlib (partial stream cache in filesDir/tdlib/files/).
 * - Tracks contiguous downloaded byte intervals per fileId from UpdateFile events for 0ms local reads.
 * - Uses 8 MB asynchronous lookahead windows with 4 MB sliding trigger so Telegram MTProto connections
 *   stay saturated continuously without stop-and-wait round-trip stalls.
 * - Supports instant cancellation when the user seeks or pauses, preventing stale request pile-ups.
 * - Supports full-speed parallel offline downloads (limit = 0) with live byte/speed callbacks.
 */
class TdlibClientHost(private val appContext: Context) {

  companion object {
    private const val TAG = "TdlibClientHost"
    private const val STREAM_WINDOW_BYTES = 8L * 1024L * 1024L // 8 MB lookahead window
    private const val LOOKAHEAD_TRIGGER_BYTES = 4L * 1024L * 1024L // Slide window when < 4 MB ahead remains
    private const val INITIAL_READY_MIN_BYTES = 64 * 1024 // Start playback as soon as 64 KB arrives
    private const val STREAM_PRIORITY = 32
    private const val DOWNLOAD_PRIORITY = 16
    private const val MAX_TDLIB_TEMP_CACHE_BYTES = 512L * 1024L * 1024L

    @Volatile
    private var instance: TdlibClientHost? = null

    fun getInstance(context: Context): TdlibClientHost =
      instance ?: synchronized(this) {
        instance ?: TdlibClientHost(context.applicationContext).also { instance = it }
      }
  }

  private data class ByteInterval(val start: Long, val endExclusive: Long)

  private class FileRangeTracker {
    @Volatile
    var localPath: String = ""

    @Volatile
    var isCompleted: Boolean = false

    @Volatile
    var activeCursorStart: Long = -1L

    @Volatile
    var activeCursorEnd: Long = -1L

    private val lock = Any()
    private val intervals = mutableListOf<ByteInterval>()

    fun recordFileState(file: TdApi.File) {
      val path = file.local.path.orEmpty()
      if (path.isNotBlank()) {
        localPath = path
      }
      val total = maxOf(file.expectedSize, file.size)
      if (file.local.isDownloadingCompleted && total > 0L) {
        isCompleted = true
        addInterval(0L, total)
        return
      }
      val dlOffset = file.local.downloadOffset
      val dlPrefix = file.local.downloadedPrefixSize
      if (dlPrefix > 0L && dlOffset >= 0L) {
        addInterval(dlOffset, dlOffset + dlPrefix)
      }
    }

    private fun addInterval(start: Long, endExclusive: Long) {
      if (endExclusive <= start) return
      synchronized(lock) {
        intervals.add(ByteInterval(start, endExclusive))
        intervals.sortBy { it.start }
        val merged = mutableListOf<ByteInterval>()
        for (item in intervals) {
          val last = merged.lastOrNull()
          if (last == null || item.start > last.endExclusive) {
            merged.add(item)
          } else {
            merged[merged.lastIndex] = ByteInterval(last.start, maxOf(last.endExclusive, item.endExclusive))
          }
        }
        intervals.clear()
        intervals.addAll(merged)
      }
    }

    /**
     * Returns how many contiguous bytes starting at [offset] are already cached in intervals,
     * capped at [maxBytes].
     */
    fun availableContiguousBytes(offset: Long, maxBytes: Int): Int {
      if (maxBytes <= 0) return 0
      synchronized(lock) {
        for (iv in intervals) {
          if (offset >= iv.start && offset < iv.endExclusive) {
            val avail = (iv.endExclusive - offset).coerceAtMost(maxBytes.toLong()).toInt()
            return avail
          }
        }
        return 0
      }
    }

    /**
     * Returns total contiguous cached bytes available starting at [offset] (unbounded Long).
     */
    fun availableContiguousLength(offset: Long): Long {
      synchronized(lock) {
        for (iv in intervals) {
          if (offset >= iv.start && offset < iv.endExclusive) {
            return (iv.endExclusive - offset).coerceAtLeast(0L)
          }
        }
        return 0L
      }
    }

    fun clear() {
      synchronized(lock) {
        intervals.clear()
        isCompleted = false
        activeCursorStart = -1L
        activeCursorEnd = -1L
      }
    }
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val initMutex = Mutex()
  private val perFileMutexes = ConcurrentHashMap<Int, Mutex>()
  private val rangeTrackers = ConcurrentHashMap<Int, FileRangeTracker>()
  private val activeStreamFileIds = ConcurrentHashMap.newKeySet<Int>()
  private val activeOfflineDownloadFileIds = ConcurrentHashMap.newKeySet<Int>()

  private val _authStage = MutableStateFlow<TdlibAuthStage>(TdlibAuthStage.Uninitialized)
  val authStage: StateFlow<TdlibAuthStage> = _authStage.asStateFlow()

  private val fileUpdates = MutableSharedFlow<TdApi.File>(
    replay = 0,
    extraBufferCapacity = 512,
    onBufferOverflow = BufferOverflow.DROP_OLDEST,
  )
  private val latestFiles = ConcurrentHashMap<Int, TdApi.File>()
  private val resolvedFileCache = ConcurrentHashMap<String, TdlibChannelVideoFile>()

  @Volatile
  private var client: TdClient? = null

  @Volatile
  private var initializedApiId: Int = 0

  @Volatile
  private var initializedApiHash: String = ""

  private fun mutexFor(fileId: Int): Mutex =
    perFileMutexes.computeIfAbsent(fileId) { Mutex() }

  private fun trackerFor(fileId: Int): FileRangeTracker =
    rangeTrackers.computeIfAbsent(fileId) { FileRangeTracker() }

  fun isReady(): Boolean = _authStage.value is TdlibAuthStage.Ready

  suspend fun initialize(apiId: Int, apiHash: String): Boolean {
    val cleanHash = apiHash.trim()
    if (apiId <= 0 || cleanHash.isEmpty()) {
      _authStage.value = TdlibAuthStage.Error("Valid Telegram app credentials are required for direct playback.")
      return false
    }

    return initMutex.withLock {
      val currentStage = _authStage.value
      val canReuseExisting = client != null &&
        initializedApiId == apiId &&
        initializedApiHash == cleanHash &&
        currentStage !is TdlibAuthStage.Uninitialized &&
        currentStage !is TdlibAuthStage.Error
      if (canReuseExisting) {
        return@withLock true
      }

      runCatching { client?.close() }
      client = null
      resolvedFileCache.clear()
      rangeTrackers.clear()
      latestFiles.clear()

      _authStage.value = TdlibAuthStage.Initializing
      val tdDir = File(appContext.filesDir, "tdlib").apply { mkdirs() }
      File(tdDir, "files").mkdirs()

      try {
        val td = TdClient(
          filesDir = tdDir.absolutePath,
          verbosityLevel = 1,
          apiId = apiId,
          apiHash = cleanHash,
        )
        client = td
        initializedApiId = apiId
        initializedApiHash = cleanHash

        scope.launch {
          td.updates.collect { update ->
            when (update) {
              is TdApi.UpdateAuthorizationState -> handleAuthorizationState(update.authorizationState)
              is TdApi.UpdateFile -> {
                val f = update.file
                latestFiles[f.id] = f
                trackerFor(f.id).recordFileState(f)
                fileUpdates.tryEmit(f)
              }
              else -> Unit
            }
          }
        }
        scope.launch {
          td.errors.collect { err ->
            Log.e(TAG, "TDLib init error: ${err.message}", err)
            _authStage.value = TdlibAuthStage.Error(err.message ?: "Could not start direct playback.")
          }
        }

        withTimeout(15_000L) {
          td.init()
          td.awaitInit()
        }
        true
      } catch (t: Throwable) {
        Log.e(TAG, "Unable to initialize TDLib: ${t.message}", t)
        runCatching { client?.close() }
        client = null
        _authStage.value = TdlibAuthStage.Error(t.message ?: "Direct playback could not start on this device.")
        false
      }
    }
  }

  private fun handleAuthorizationState(state: TdApi.AuthorizationState) {
    when (state) {
      is TdApi.AuthorizationStateWaitPhoneNumber -> {
        _authStage.value = TdlibAuthStage.WaitPhoneNumber
      }
      is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
        _authStage.value = TdlibAuthStage.WaitQrConfirmation(state.link)
      }
      is TdApi.AuthorizationStateWaitCode -> {
        _authStage.value = TdlibAuthStage.WaitCode()
      }
      is TdApi.AuthorizationStateWaitPassword -> {
        _authStage.value = TdlibAuthStage.WaitPassword(state.passwordHint ?: "")
      }
      is TdApi.AuthorizationStateReady -> {
        scope.launch {
          refreshCurrentUserIdentity()
        }
      }
      is TdApi.AuthorizationStateClosed -> {
        _authStage.value = TdlibAuthStage.Uninitialized
      }
      else -> Unit
    }
  }

  private suspend fun refreshCurrentUserIdentity() {
    val td = client ?: return
    try {
      val me = withTimeout(6_000L) { td.send(TdApi.GetMe()) }
      val fullName = listOfNotNull(
        me.firstName.takeIf { it.isNotBlank() },
        me.lastName.takeIf { it.isNotBlank() },
      ).joinToString(" ").ifBlank { "Telegram User" }
      val handle = me.usernames?.editableUsername?.takeIf { it.isNotBlank() }?.let { "@$it" }
        ?: me.phoneNumber.takeIf { it.isNotBlank() }
        ?: "id:${me.id}"
      _authStage.value = TdlibAuthStage.Ready(
        userId = me.id,
        displayName = fullName,
        username = handle,
      )
    } catch (_: Throwable) {
      _authStage.value = TdlibAuthStage.Ready(0L, "Telegram Connected", "")
    }
  }

  suspend fun requestQrAuthentication(): Result<Unit> = runCatching {
    val td = client ?: error("Direct playback is not initialized yet.")
    td.send(TdApi.RequestQrCodeAuthentication(longArrayOf()))
    Unit
  }

  suspend fun submitPhoneNumber(phoneNumber: String): Result<Unit> = runCatching {
    val td = client ?: error("Direct playback is not initialized yet.")
    td.send(TdApi.SetAuthenticationPhoneNumber(phoneNumber.trim(), TdApi.PhoneNumberAuthenticationSettings()))
    Unit
  }

  suspend fun submitAuthCode(code: String): Result<Unit> = runCatching {
    val td = client ?: error("Direct playback is not initialized yet.")
    td.send(TdApi.CheckAuthenticationCode(code.trim()))
    Unit
  }

  suspend fun submitPassword(password: String): Result<Unit> = runCatching {
    val td = client ?: error("Direct playback is not initialized yet.")
    td.send(TdApi.CheckAuthenticationPassword(password))
    Unit
  }

  suspend fun sendBotStartMessage(botUsername: String, startArgument: String): Result<Unit> = runCatching {
    val td = client ?: error("Telegram device session is not ready.")
    val cleanHandle = botUsername.trim().removePrefix("@")
    require(cleanHandle.isNotBlank()) { "Bot username is missing." }
    require(startArgument.isNotBlank()) { "Start parameter is missing." }

    val botChat = td.send(TdApi.SearchPublicChat(cleanHandle))
    runCatching { td.send(TdApi.OpenChat(botChat.id)) }
    val formatted = TdApi.FormattedText().apply {
      text = "/start ${startArgument.trim()}"
    }
    val content = TdApi.InputMessageText().apply {
      this.text = formatted
      this.clearDraft = true
    }
    val req = TdApi.SendMessage().apply {
      this.chatId = botChat.id
      this.inputMessageContent = content
    }
    td.send(req)
    Unit
  }

  suspend fun createPersonalMovieChannel(
    channelTitle: String = "MovieOrbit — My Movies",
    botUsername: String,
  ): Result<Long> = runCatching {
    val td = client ?: error("TDLib not initialized.")
    val chat = td.send(
      TdApi.CreateNewSupergroupChat(
        channelTitle,
        false,
        true,
        "Personal MovieOrbit channel for streaming authorized movies up to 2 GB.",
        null,
        0,
        false,
      )
    )
    val cleanBotHandle = botUsername.trim().removePrefix("@")
    if (cleanBotHandle.isNotBlank()) {
      val botChat = td.send(TdApi.SearchPublicChat(cleanBotHandle))
      val botUserId = (botChat.type as? TdApi.ChatTypePrivate)?.userId ?: botChat.id
      val postOnlyRights = TdApi.ChatAdministratorRights().apply {
        canPostMessages = true
        canEditMessages = true
      }
      td.send(
        TdApi.SetChatMemberStatus(
          chat.id,
          TdApi.MessageSenderUser(botUserId),
          TdApi.ChatMemberStatusAdministrator(false, postOnlyRights),
        )
      )
    }
    chat.id
  }

  private suspend fun ensureChatLoaded(td: TdClient, rawChannelId: Long): Long {
    // 1. Direct lookup if already in TDLib local database
    if (runCatching { td.send(TdApi.GetChat(rawChannelId)) }.isSuccess) {
      return rawChannelId
    }

    // 2. Populate main chat list so TDLib indexes recent channels/supergroups
    runCatching { td.send(TdApi.LoadChats(TdApi.ChatListMain(), 100)) }
    if (runCatching { td.send(TdApi.GetChat(rawChannelId)) }.isSuccess) {
      return rawChannelId
    }

    // 3. Construct supergroup chat directly from -100<supergroupId> or raw positive supergroupId
    val candidateSupergroupId = when {
      rawChannelId <= -1_000_000_000_000L -> (-rawChannelId) - 1_000_000_000_000L
      rawChannelId > 0L -> rawChannelId
      else -> null
    }
    if (candidateSupergroupId != null && candidateSupergroupId > 0L) {
      runCatching { td.send(TdApi.GetSupergroup(candidateSupergroupId)) }
      val chat = runCatching { td.send(TdApi.CreateSupergroupChat(candidateSupergroupId, false)) }.getOrNull()
      if (chat != null) {
        return chat.id
      }
    }

    // 4. Fallback for legacy basic groups (-groupId)
    if (rawChannelId < 0L && rawChannelId > -1_000_000_000_000L) {
      val chat = runCatching { td.send(TdApi.CreateBasicGroupChat(-rawChannelId, false)) }.getOrNull()
      if (chat != null) {
        return chat.id
      }
    }

    // 5. Fallback for user private chat ID if positive
    if (rawChannelId > 0L) {
      val chat = runCatching { td.send(TdApi.CreatePrivateChat(rawChannelId, false)) }.getOrNull()
      if (chat != null) {
        return chat.id
      }
    }

    throw IOException("Telegram channel $rawChannelId was not found in this Telegram session.")
  }

  suspend fun resolveChannelVideoFile(
    telegramChannelId: Long,
    botServerMessageId: Long,
  ): TdlibChannelVideoFile {
    val cacheKey = "$telegramChannelId:$botServerMessageId"
    resolvedFileCache[cacheKey]?.let { cached ->
      val fresh = runCatching { getFreshFileInfo(cached.fileId) }.getOrNull()
      if (fresh != null) {
        trackerFor(fresh.id).recordFileState(fresh)
        val updated = cached.copy(
          totalSize = maxOf(fresh.expectedSize, fresh.size),
          localPath = fresh.local.path ?: cached.localPath,
        )
        resolvedFileCache[cacheKey] = updated
        return updated
      }
    }

    val td = client ?: throw IOException("TDLib session is not active on this device.")
    val resolvedChatId = ensureChatLoaded(td, telegramChannelId)
    runCatching { td.send(TdApi.OpenChat(resolvedChatId)) }

    val expectedTdMessageId = botServerMessageId shl 20
    val message: TdApi.Message = try {
      td.send(TdApi.GetMessage(resolvedChatId, expectedTdMessageId))
    } catch (e: TdException) {
      val recentHistory = try {
        td.send(TdApi.GetChatHistory(resolvedChatId, 0L, 0, 50, false))
      } catch (histErr: TdException) {
        throw IOException("Unable to read Telegram channel history (${histErr.code}): ${histErr.message}", histErr)
      }
      val fromRecent = recentHistory.messages.firstOrNull { (it.id shr 20) == botServerMessageId }
      if (fromRecent != null) {
        fromRecent
      } else {
        val targetedHistory = runCatching {
          td.send(TdApi.GetChatHistory(resolvedChatId, expectedTdMessageId, -5, 20, false))
        }.getOrNull()
        targetedHistory?.messages?.firstOrNull { (it.id shr 20) == botServerMessageId }
          ?: throw IOException("Message #$botServerMessageId not found in personal Telegram channel.", e)
      }
    }

    val (tdFile, mimeType, fileName) = when (val content = message.content) {
      is TdApi.MessageVideo -> Triple(
        content.video.video,
        content.video.mimeType.ifBlank { "video/mp4" },
        content.video.fileName.ifBlank { "movie_$botServerMessageId.mp4" },
      )
      is TdApi.MessageDocument -> Triple(
        content.document.document,
        content.document.mimeType.ifBlank { "video/mp4" },
        content.document.fileName.ifBlank { "movie_$botServerMessageId.mp4" },
      )
      else -> throw IOException("Telegram message #$botServerMessageId does not contain a video or document.")
    }

    val freshFile = try {
      getFreshFileInfo(tdFile.id)
    } catch (e: TdException) {
      throw IOException("Unable to fetch Telegram file info (${e.code}): ${e.message}", e)
    }
    trackerFor(freshFile.id).recordFileState(freshFile)
    val resolved = TdlibChannelVideoFile(
      channelId = resolvedChatId,
      serverMessageId = botServerMessageId,
      tdMessageId = message.id,
      fileId = freshFile.id,
      remoteUniqueId = freshFile.remote.uniqueId,
      totalSize = maxOf(freshFile.expectedSize, freshFile.size),
      mimeType = mimeType,
      fileName = fileName,
      localPath = freshFile.local.path.orEmpty(),
    )
    resolvedFileCache[cacheKey] = resolved
    return resolved
  }

  suspend fun getFreshFileInfo(fileId: Int): TdApi.File {
    val td = client ?: throw IOException("TDLib not initialized.")
    return td.send(TdApi.GetFile(fileId)).also {
      latestFiles[fileId] = it
      trackerFor(fileId).recordFileState(it)
    }
  }

  /**
   * High-throughput pipelined byte-slice streaming:
   * 1. Zero-JNI fast path if [offset] is already cached in the local TDLib sparse file.
   * 2. Automatically triggers an 8 MB asynchronous lookahead cursor ahead of playback so MTProto DC
   *    connections remain continuously saturated without stop-and-wait pauses.
   * 3. Interruptible wait via [isCancelled] so rapid seeking or pause/resume aborts stale waits in <60ms.
   */
  suspend fun downloadStreamSlice(
    fileId: Int,
    offset: Long,
    length: Int,
    totalSize: Long,
    priority: Int = STREAM_PRIORITY,
    isCancelled: () -> Boolean = { false },
  ): ByteArray {
    if (length <= 0) return ByteArray(0)
    if (isCancelled()) throw IOException("TDLib stream cancelled.")

    val clampedLen = if (totalSize > 0L) {
      minOf(length.toLong(), (totalSize - offset).coerceAtLeast(0L)).toInt()
    } else {
      length
    }
    if (clampedLen <= 0) return ByteArray(0)

    activeStreamFileIds.add(fileId)
    val tracker = trackerFor(fileId)

    // Fast path: bytes already downloaded into TDLib sparse file on disk
    val fastAvail = tracker.availableContiguousBytes(offset, clampedLen)
    val fastPath = tracker.localPath
    if (fastAvail > 0 && fastPath.isNotBlank()) {
      val fastFile = File(fastPath)
      if (fastFile.exists() && fastFile.length() >= offset + fastAvail) {
        val bytes = readSliceFromDisk(fastFile, offset, fastAvail)
        if (bytes.isNotEmpty()) {
          maybeAdvanceLookahead(fileId, offset + bytes.size, totalSize, priority)
          return bytes
        }
      }
    }

    val td = client ?: throw IOException("TDLib not initialized.")
    val fileMutex = mutexFor(fileId)

    return fileMutex.withLock {
      if (isCancelled()) throw IOException("TDLib stream cancelled.")

      // Re-check inside lock
      val recheckAvail = tracker.availableContiguousBytes(offset, clampedLen)
      val recheckPath = tracker.localPath
      if (recheckAvail > 0 && recheckPath.isNotBlank()) {
        val diskFile = File(recheckPath)
        if (diskFile.exists() && diskFile.length() >= offset + recheckAvail) {
          val bytes = readSliceFromDisk(diskFile, offset, recheckAvail)
          if (bytes.isNotEmpty()) {
            maybeAdvanceLookahead(fileId, offset + bytes.size, totalSize, priority)
            return@withLock bytes
          }
        }
      }

      // Issue non-blocking 8 MB window from [offset]
      val windowLimit = if (totalSize > 0L) {
        minOf(STREAM_WINDOW_BYTES, (totalSize - offset).coerceAtLeast(clampedLen.toLong()))
      } else {
        STREAM_WINDOW_BYTES
      }

      val initialFile = try {
        td.send(TdApi.DownloadFile(fileId, priority, offset, windowLimit, false))
      } catch (e: TdException) {
        throw IOException("TDLib DownloadFile failed (${e.code}): ${e.message}", e)
      }
      latestFiles[fileId] = initialFile
      tracker.recordFileState(initialFile)
      if (!initialFile.local.canBeDownloaded && !initialFile.local.isDownloadingCompleted) {
        throw IOException("Telegram file cannot be downloaded right now.")
      }
      tracker.activeCursorStart = offset
      tracker.activeCursorEnd = offset + windowLimit

      val minNeeded = minOf(clampedLen, INITIAL_READY_MIN_BYTES)
      val deadlineMs = System.currentTimeMillis() + 45_000L
      val startedAtMs = System.currentTimeMillis()
      var lastPollMs = 0L
      var lastKickMs = startedAtMs

      while (System.currentTimeMillis() < deadlineMs) {
        if (isCancelled()) {
          throw IOException("TDLib stream cancelled during seek/close.")
        }

        val avail = tracker.availableContiguousBytes(offset, clampedLen)
        val path = tracker.localPath
        if ((avail >= minNeeded || (totalSize > 0L && offset + avail >= totalSize)) && path.isNotBlank()) {
          val diskFile = File(path)
          if (diskFile.exists() && diskFile.length() >= offset + avail) {
            val bytes = readSliceFromDisk(diskFile, offset, avail)
            if (bytes.isNotEmpty()) {
              maybeAdvanceLookahead(fileId, offset + bytes.size, totalSize, priority)
              return@withLock bytes
            }
          }
        }

        val now = System.currentTimeMillis()
        if (now - lastPollMs >= 450L) {
          lastPollMs = now
          runCatching { td.send(TdApi.GetFile(fileId)) }.getOrNull()?.let { f ->
            latestFiles[fileId] = f
            tracker.recordFileState(f)
            val cursorDisplaced = f.local.downloadOffset != offset && avail < minNeeded
            val downloadStopped = !f.local.isDownloadingActive && !f.local.isDownloadingCompleted
            if (!f.local.canBeDownloaded && !f.local.isDownloadingCompleted) {
              resolvedFileCache.entries.removeIf { it.value.fileId == fileId }
              throw IOException("Telegram file is no longer downloadable.")
            }
            if ((downloadStopped || (cursorDisplaced && now - lastKickMs >= 1_200L)) && avail < minNeeded) {
              lastKickMs = now
              runCatching {
                td.send(TdApi.DownloadFile(fileId, priority, offset, windowLimit, false))
              }.getOrNull()?.let { kicked ->
                latestFiles[fileId] = kicked
                tracker.recordFileState(kicked)
                tracker.activeCursorStart = offset
                tracker.activeCursorEnd = offset + windowLimit
              }
            }
          }
        }
        delay(50L)
      }

      throw IOException("Timed out waiting for Telegram stream bytes at offset $offset.")
    }
  }

  private fun maybeAdvanceLookahead(
    fileId: Int,
    readCursorEnd: Long,
    totalSize: Long,
    priority: Int,
  ) {
    if (totalSize > 0L && readCursorEnd >= totalSize) return
    val tracker = trackerFor(fileId)
    if (tracker.isCompleted) return

    // Keep the TDLib download window anchored at readCursorEnd (never skip over un-downloaded gaps),
    // extending the window forward once < 4 MB of contiguous buffered bytes remain ahead.
    val contiguousAhead = tracker.availableContiguousLength(readCursorEnd)
    if (contiguousAhead >= LOOKAHEAD_TRIGGER_BYTES) {
      return
    }
    val desiredWindowEnd = if (totalSize > 0L) {
      minOf(totalSize, readCursorEnd + STREAM_WINDOW_BYTES)
    } else {
      readCursorEnd + STREAM_WINDOW_BYTES
    }
    val isActivelyDownloading = latestFiles[fileId]?.local?.isDownloadingActive == true
    if (isActivelyDownloading &&
      tracker.activeCursorStart <= readCursorEnd &&
      tracker.activeCursorEnd >= desiredWindowEnd - (1024L * 1024L)
    ) {
      return
    }
    val td = client ?: return
    val nextLimit = (desiredWindowEnd - readCursorEnd).coerceAtLeast(0L)
    if (nextLimit <= 0L) return
    tracker.activeCursorStart = readCursorEnd
    tracker.activeCursorEnd = readCursorEnd + nextLimit
    scope.launch {
      runCatching {
        td.send(TdApi.DownloadFile(fileId, priority, readCursorEnd, nextLimit, false))
      }.getOrNull()?.let { started ->
        latestFiles[fileId] = started
        tracker.recordFileState(started)
      }
    }
  }

  /**
   * Legacy helper kept compatible for callers needing synchronous byte slicing.
   */
  suspend fun downloadByteSlice(
    fileId: Int,
    offset: Long,
    length: Int,
    totalSize: Long,
    priority: Int = STREAM_PRIORITY,
  ): ByteArray = downloadStreamSlice(fileId, offset, length, totalSize, priority)

  /**
   * Full-speed TDLib offline downloader:
   * Uses limit = 0 (unbounded continuous parallel DC pipeline) starting from [existingBytes]
   * and copies newly arrived contiguous chunks into [partFile] in 256 KB buffered writes.
   */
  suspend fun downloadFileToPartFile(
    fileId: Int,
    totalSize: Long,
    partFile: File,
    existingBytes: Long,
    isStopped: () -> Boolean,
    onProgress: suspend (downloadedBytes: Long, totalBytes: Long, speedBytesPerSec: Long) -> Unit,
  ): Long {
    val td = client ?: throw IOException("TDLib not initialized.")
    activeOfflineDownloadFileIds.add(fileId)
    val tracker = trackerFor(fileId)

    try {
      // Request full remaining file asynchronously so TDLib maximizes concurrent DC connections
      val startFile = try {
        td.send(TdApi.DownloadFile(fileId, DOWNLOAD_PRIORITY, existingBytes, 0L, false))
      } catch (e: TdException) {
        throw IOException("TDLib DownloadFile failed (${e.code}): ${e.message}", e)
      }
      latestFiles[fileId] = startFile
      tracker.recordFileState(startFile)

      var copiedBytes = existingBytes
      val expectedTotal = maxOf(totalSize, startFile.expectedSize, startFile.size)
      var lastProgressEmitMs = 0L
      var speedWindowStartMs = System.currentTimeMillis()
      var speedWindowStartBytes = copiedBytes
      var currentSpeedBps = 0L
      val copyBuf = ByteArray(256 * 1024)

      BufferedOutputStream(FileOutputStream(partFile, existingBytes > 0L), 256 * 1024).use { output ->
        while (expectedTotal <= 0L || copiedBytes < expectedTotal) {
          if (isStopped()) {
            output.flush()
            throw CancellationException("Download paused or cancelled")
          }

          val f = latestFiles[fileId] ?: runCatching { td.send(TdApi.GetFile(fileId)) }.getOrNull()
          if (f != null) {
            tracker.recordFileState(f)
          }

          val localPath = tracker.localPath
          val availableUpTo = if (f != null && f.local.isDownloadingCompleted && expectedTotal > 0L) {
            expectedTotal
          } else if (f != null && f.local.downloadedPrefixSize > 0L && f.local.downloadOffset <= copiedBytes) {
            f.local.downloadOffset + f.local.downloadedPrefixSize
          } else {
            copiedBytes + tracker.availableContiguousBytes(copiedBytes, 4 * 1024 * 1024)
          }

          if (localPath.isNotBlank() && availableUpTo > copiedBytes) {
            val srcFile = File(localPath)
            val readableEnd = minOf(availableUpTo, srcFile.length())
            if (srcFile.exists() && readableEnd > copiedBytes) {
              RandomAccessFile(srcFile, "r").use { raf ->
                raf.seek(copiedBytes)
                var remaining = readableEnd - copiedBytes
                while (remaining > 0L) {
                  if (isStopped()) {
                    output.flush()
                    throw CancellationException("Download paused or cancelled")
                  }
                  val toRead = minOf(remaining, copyBuf.size.toLong()).toInt()
                  val read = raf.read(copyBuf, 0, toRead)
                  if (read <= 0) break
                  output.write(copyBuf, 0, read)
                  copiedBytes += read
                  remaining -= read
                }
              }
            }
          } else {
            // Re-sync file state periodically in case an UpdateFile was missed
            delay(80L)
            val nowPoll = System.currentTimeMillis()
            if (nowPoll - lastProgressEmitMs >= 500L) {
              runCatching { td.send(TdApi.GetFile(fileId)) }.getOrNull()?.let { refreshed ->
                latestFiles[fileId] = refreshed
                tracker.recordFileState(refreshed)
              }
            }
          }

          val now = System.currentTimeMillis()
          val elapsedSpeedMs = (now - speedWindowStartMs).coerceAtLeast(1L)
          if (elapsedSpeedMs >= 1_000L) {
            currentSpeedBps = ((copiedBytes - speedWindowStartBytes) * 1_000L) / elapsedSpeedMs
            speedWindowStartMs = now
            speedWindowStartBytes = copiedBytes
          }
          if (now - lastProgressEmitMs >= 450L) {
            lastProgressEmitMs = now
            onProgress(copiedBytes, expectedTotal, currentSpeedBps.coerceAtLeast(0L))
          }

          if (f?.local?.isDownloadingCompleted == true && expectedTotal > 0L && copiedBytes >= expectedTotal) {
            break
          }
        }
        output.flush()
      }

      return copiedBytes
    } finally {
      activeOfflineDownloadFileIds.remove(fileId)
      if (isStopped()) {
        runCatching { td.send(TdApi.CancelDownloadFile(fileId, false)) }
      }
    }
  }

  suspend fun deleteTdlibCacheFile(fileId: Int) {
    rangeTrackers.remove(fileId)
    latestFiles.remove(fileId)
    val td = client ?: return
    runCatching { td.send(TdApi.CancelDownloadFile(fileId, false)) }
    runCatching { td.send(TdApi.DeleteFile(fileId)) }
  }

  private fun readSliceFromDisk(file: File, offset: Long, length: Int): ByteArray {
    val out = ByteArray(length)
    var totalRead = 0
    RandomAccessFile(file, "r").use { raf ->
      raf.seek(offset)
      while (totalRead < length) {
        val n = raf.read(out, totalRead, length - totalRead)
        if (n <= 0) break
        totalRead += n
      }
    }
    return if (totalRead == length) out else out.copyOf(totalRead)
  }

  suspend fun cancelFileStream(fileId: Int) {
    activeStreamFileIds.remove(fileId)
    if (activeOfflineDownloadFileIds.contains(fileId)) {
      return
    }
    val td = client ?: return
    runCatching { td.send(TdApi.CancelDownloadFile(fileId, false)) }
  }

  fun cancelActiveStreamsAndTrimCache() {
    val td = client
    val active = activeStreamFileIds.toList()
    activeStreamFileIds.clear()
    scope.launch {
      if (td != null) {
        active.forEach { fileId ->
          if (!activeOfflineDownloadFileIds.contains(fileId)) {
            runCatching { td.send(TdApi.CancelDownloadFile(fileId, false)) }
          }
        }
      }
      trimStaleTdlibTempFiles()
    }
  }

  private fun trimStaleTdlibTempFiles() {
    val filesDir = File(appContext.filesDir, "tdlib/files")
    if (!filesDir.exists()) return
    val allFiles = filesDir.walkTopDown().filter { it.isFile }.toList()
    var totalBytes = allFiles.sumOf { it.length() }
    if (totalBytes <= MAX_TDLIB_TEMP_CACHE_BYTES) return
    val sortedOldestFirst = allFiles.sortedBy { it.lastModified() }
    for (f in sortedOldestFirst) {
      if (totalBytes <= MAX_TDLIB_TEMP_CACHE_BYTES / 2) break
      val len = f.length()
      if (runCatching { f.delete() }.getOrDefault(false)) {
        totalBytes -= len
      }
    }
  }

  suspend fun logOutAndReset() {
    resolvedFileCache.clear()
    rangeTrackers.clear()
    latestFiles.clear()
    activeStreamFileIds.clear()
    activeOfflineDownloadFileIds.clear()
    val td = client
    client = null
    initializedApiId = 0
    initializedApiHash = ""
    if (td != null) {
      runCatching { td.send(TdApi.LogOut()) }
      runCatching { td.close() }
    }
    _authStage.value = TdlibAuthStage.Uninitialized
  }
}
