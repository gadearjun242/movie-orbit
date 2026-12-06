package com.example.telegram

import android.content.Context
import android.util.Log
import io.github.tdlibandroid.ktx.TdClient
import io.github.tdlibandroid.ktx.TdException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
 * Application-wide TDLib MTProto engine modeled after SkyVault's Zero-RAM chunked streaming pipeline.
 *
 * - Runs libtdjson.so natively on the device inside filesDir/tdlib (with partial buffer cache in filesDir/tdlib/files/).
 * - Resolves channel video messages (up to Telegram's 2 GB free limit) via GetMessage / GetFile.
 * - Executes synchronized byte-window fetches via TdApi.DownloadFile(fileId, priority, offset, limit, synchronous = true)
 *   so ExoPlayer streams 2 GB files smoothly without downloading the entire file into RAM or upfront storage.
 * - Runtime apiId & apiHash are injected dynamically after authentication (or user setup) — never hardcoded in APK.
 */
class TdlibClientHost(private val appContext: Context) {

  companion object {
    private const val TAG = "TdlibClientHost"
    private const val PREFETCH_WINDOW_BYTES = 512L * 1024L // 512 KB prefetch window per TDLib range call
    private const val STREAM_PRIORITY = 32

    @Volatile
    private var instance: TdlibClientHost? = null

    fun getInstance(context: Context): TdlibClientHost =
      instance ?: synchronized(this) {
        instance ?: TdlibClientHost(context.applicationContext).also { instance = it }
      }
  }

  private data class FetchedWindow(
    val startOffset: Long,
    val endOffsetExclusive: Long,
    val localPath: String,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val initMutex = Mutex()
  private val downloadMutex = Mutex()

  private val _authStage = MutableStateFlow<TdlibAuthStage>(TdlibAuthStage.Uninitialized)
  val authStage: StateFlow<TdlibAuthStage> = _authStage.asStateFlow()

  private val fileUpdates = MutableSharedFlow<TdApi.File>(extraBufferCapacity = 256)
  private val resolvedFileCache = ConcurrentHashMap<String, TdlibChannelVideoFile>()
  private val fetchedWindowCache = ConcurrentHashMap<Int, FetchedWindow>()

  @Volatile
  private var client: TdClient? = null

  @Volatile
  private var initializedApiId: Int = 0

  @Volatile
  private var initializedApiHash: String = ""

  fun isReady(): Boolean = _authStage.value is TdlibAuthStage.Ready

  suspend fun initialize(apiId: Int, apiHash: String): Boolean {
    val cleanHash = apiHash.trim()
    if (apiId <= 0 || cleanHash.isEmpty()) {
      _authStage.value = TdlibAuthStage.Error("Valid Telegram app credentials are required for direct playback.")
      return false
    }

    return initMutex.withLock {
      if (client != null && initializedApiId == apiId && initializedApiHash == cleanHash) {
        return@withLock true
      }

      runCatching { client?.close() }
      client = null
      resolvedFileCache.clear()
      fetchedWindowCache.clear()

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
              is TdApi.UpdateFile -> fileUpdates.tryEmit(update.file)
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

        td.init()
        td.awaitInit()
        true
      } catch (t: Throwable) {
        Log.e(TAG, "Unable to initialize TDLib: ${t.message}", t)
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
      val me = td.send(TdApi.GetMe())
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
    } catch (t: Throwable) {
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

  /**
   * Sends `/start <startArgument>` to the MovieOrbit bot from the signed-in TDLib session so
   * the backend receives a verified Telegram-originated Bot API update without spoofing user IDs.
   */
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

  /**
   * Creates the user's private MovieOrbit channel natively via TDLib and grants post-only
   * administrator rights to the configured MovieOrbit bot.
   */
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

  /**
   * Resolves a movie delivered into the user's personal channel into its live TDLib File handle
   * (supporting Video and Document messages up to 2 GB).
   */
  suspend fun resolveChannelVideoFile(
    telegramChannelId: Long,
    botServerMessageId: Long,
  ): TdlibChannelVideoFile {
    val cacheKey = "$telegramChannelId:$botServerMessageId"
    resolvedFileCache[cacheKey]?.let { cached ->
      val fresh = runCatching { getFreshFileInfo(cached.fileId) }.getOrNull()
      if (fresh != null) {
        val updated = cached.copy(
          totalSize = maxOf(fresh.expectedSize, fresh.size),
          localPath = fresh.local.path ?: cached.localPath,
        )
        resolvedFileCache[cacheKey] = updated
        return updated
      }
    }

    val td = client ?: throw IOException("TDLib session is not active on this device.")
    // Open chat metadata first so TDLib populates local chat reference cleanly.
    runCatching { td.send(TdApi.GetChat(telegramChannelId)) }

    val expectedTdMessageId = botServerMessageId shl 20
    val message: TdApi.Message = try {
      td.send(TdApi.GetMessage(telegramChannelId, expectedTdMessageId))
    } catch (_: TdException) {
      val history = td.send(TdApi.GetChatHistory(telegramChannelId, 0L, 0, 50, false))
      history.messages.firstOrNull { (it.id shr 20) == botServerMessageId }
        ?: throw IOException("Message #$botServerMessageId not found in personal Telegram channel.")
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

    val freshFile = getFreshFileInfo(tdFile.id)
    val resolved = TdlibChannelVideoFile(
      channelId = telegramChannelId,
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
    return td.send(TdApi.GetFile(fileId))
  }

  /**
   * Zero-RAM chunked byte slicing:
   * Fetches only the requested [offset, offset + length) window via TDLib's synchronous range downloader
   * into filesDir/tdlib/files/ (with 512 KB prefetch window) and reads only the requested bytes.
   */
  suspend fun downloadByteSlice(
    fileId: Int,
    offset: Long,
    length: Int,
    totalSize: Long,
    priority: Int = STREAM_PRIORITY,
  ): ByteArray {
    if (length <= 0) return ByteArray(0)
    val clampedLen = if (totalSize > 0L) {
      minOf(length.toLong(), (totalSize - offset).coerceAtLeast(0L)).toInt()
    } else {
      length
    }
    if (clampedLen <= 0) return ByteArray(0)

    // Fast path: reuse bytes already inside the last prefetched window on disk without an extra JNI call.
    val cachedWindow = fetchedWindowCache[fileId]
    if (cachedWindow != null &&
      offset >= cachedWindow.startOffset &&
      offset + clampedLen <= cachedWindow.endOffsetExclusive
    ) {
      val fastFile = File(cachedWindow.localPath)
      if (fastFile.exists() && fastFile.length() >= offset + clampedLen) {
        return readSliceFromDisk(fastFile, offset, clampedLen)
      }
    }

    val td = client ?: throw IOException("TDLib not initialized.")
    return downloadMutex.withLock {
      val fetchLimit = maxOf(clampedLen.toLong(), PREFETCH_WINDOW_BYTES).let { desired ->
        if (totalSize > 0L) minOf(desired, (totalSize - offset).coerceAtLeast(clampedLen.toLong())) else desired
      }

      val updatedFile = try {
        td.send(TdApi.DownloadFile(fileId, priority, offset, fetchLimit, true))
      } catch (e: TdException) {
        throw IOException("TDLib DownloadFile failed (${e.code}): ${e.message}", e)
      }

      var localPath = updatedFile.local.path
      if (localPath.isNullOrBlank()) {
        val awaited = withTimeoutOrNull(10_000L) {
          fileUpdates.first { it.id == fileId && !it.local.path.isNullOrBlank() }
        }
        localPath = awaited?.local?.path
      }

      if (localPath.isNullOrBlank()) {
        throw IOException("TDLib did not provide a local partial buffer path for file $fileId.")
      }

      val diskFile = File(localPath)
      if (!diskFile.exists()) {
        throw IOException("TDLib partial cache file not created at $localPath")
      }

      fetchedWindowCache[fileId] = FetchedWindow(
        startOffset = offset,
        endOffsetExclusive = offset + fetchLimit,
        localPath = localPath,
      )

      readSliceFromDisk(diskFile, offset, clampedLen)
    }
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
    fetchedWindowCache.remove(fileId)
    val td = client ?: return
    runCatching { td.send(TdApi.CancelDownloadFile(fileId, false)) }
  }

  suspend fun logOutAndReset() {
    resolvedFileCache.clear()
    fetchedWindowCache.clear()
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
