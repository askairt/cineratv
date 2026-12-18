package io.github.askairt.cineratv.player

import android.content.Context
import android.os.Build
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo

sealed interface TorrentStreamState {
  data object Idle : TorrentStreamState

  data class FetchingMetadata(
    val label: String
  ) : TorrentStreamState

  data class Buffering(
    val fileName: String,
    val progressPercent: Int,
    val peers: Int,
    val downloadRateBps: Long,
    val totalSizeBytes: Long
  ) : TorrentStreamState

  data class Ready(
    val localStreamUrl: String,
    val fileName: String,
    val peers: Int,
    val downloadRateBps: Long,
    val totalSizeBytes: Long,
    val downloadedBytes: Long
  ) : TorrentStreamState

  data class Error(
    val message: String
  ) : TorrentStreamState
}

/**
 * In-app BitTorrent sequential streaming engine backed by libtorrent4j.
 * Downloads pieces into app-private cacheDir (requiring zero external storage permissions)
 * and exposes the selected video via LocalHttpRangeServer for Media3 ExoPlayer playback.
 */
class TorrentStreamEngine(
  context: Context,
  private val cacheRoot: File = File(context.applicationContext.cacheDir, "torrent_cache")
) {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow<TorrentStreamState>(TorrentStreamState.Idle)
  val state: StateFlow<TorrentStreamState> = _state.asStateFlow()

  private var sessionManager: SessionManager? = null
  private var activeHandle: TorrentHandle? = null
  private var httpServer: LocalHttpRangeServer? = null
  private var monitorJob: Job? = null
  private val sessionStarted = AtomicBoolean(false)

  private val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "ts")

  @Synchronized
  private fun ensureSession(): SessionManager {
    val existing = sessionManager
    if (existing != null && sessionStarted.get()) return existing
    val sm = SessionManager()
    sm.start()
    sessionManager = sm
    sessionStarted.set(true)
    return sm
  }

  fun startMagnetStream(magnetUri: String, preferredFileIdx: Int? = null, label: String = "Magnet Stream") {
    stopStream()
    if (!cacheRoot.exists()) cacheRoot.mkdirs()

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
      _state.value = TorrentStreamState.Error(TORRENT_UNSUPPORTED_MESSAGE)
      return
    }

    monitorJob = scope.launch {
      try {
        _state.value = TorrentStreamState.FetchingMetadata(label)
        val sm = ensureSession()
        val tempMetaDir = File(cacheRoot, "meta").apply { mkdirs() }

        val metadataBytes = sm.fetchMagnet(magnetUri, 45, tempMetaDir)
        if (!isActive) return@launch
        if (metadataBytes == null || metadataBytes.isEmpty()) {
          _state.value = TorrentStreamState.Error(
            "Timed out fetching magnet metadata. Check network connectivity or swarm availability."
          )
          return@launch
        }

        val torrentInfo = TorrentInfo.bdecode(metadataBytes)
        val targetFileIndex = selectVideoFileIndex(torrentInfo, preferredFileIdx)
        val files = torrentInfo.files()
        val filePath = files.filePath(targetFileIndex)
        val fileName = File(filePath).name
        val fileOffset = files.fileOffset(targetFileIndex)
        val fileSize = files.fileSize(targetFileIndex)
        val pieceLength = torrentInfo.pieceLength().toLong().coerceAtLeast(16_384L)
        val totalPieces = torrentInfo.numPieces()

        val firstPiece = (fileOffset / pieceLength).toInt().coerceIn(0, (totalPieces - 1).coerceAtLeast(0))
        val lastPiece = ((fileOffset + fileSize - 1L) / pieceLength).toInt()
          .coerceIn(firstPiece, (totalPieces - 1).coerceAtLeast(0))

        val priorities = Array(torrentInfo.numFiles()) { idx ->
          if (idx == targetFileIndex) Priority.TOP_PRIORITY else Priority.IGNORE
        }

        val saveDir = File(cacheRoot, torrentInfo.infoHash().toHex()).apply { mkdirs() }
        sm.download(torrentInfo, saveDir, null, priorities, null, TorrentFlags.AUTO_MANAGED)

        var handle: TorrentHandle? = null
        repeat(20) {
          if (!isActive) return@launch
          val found = sm.find(torrentInfo.infoHash())
          if (found != null && found.isValid) {
            handle = found
            return@repeat
          }
          delay(150)
        }
        val th = handle
        if (th == null || !th.isValid) {
          _state.value = TorrentStreamState.Error("Unable to initialize torrent handle.")
          return@launch
        }
        activeHandle = th

        // Prioritize opening pieces + tail pieces (critical for MP4 moov atom)
        prioritizeWindow(th, firstPiece, firstPiece, lastPiece)
        if (lastPiece > firstPiece) {
          th.setPieceDeadline(lastPiece, 1_500)
          if (lastPiece - 1 > firstPiece) {
            th.setPieceDeadline(lastPiece - 1, 2_000)
          }
        }

        val targetFile = File(saveDir, filePath)
        val requiredHeaderPieces = ((lastPiece - firstPiece) + 1).coerceAtMost(4)
        var serverStarted = false

        while (isActive && th.isValid) {
          val status = th.status()
          val peers = status.numPeers()
          val rate = status.downloadPayloadRate().toLong()
          val downloaded = status.totalWantedDone()

          var readyHeaderCount = 0
          for (p in firstPiece until (firstPiece + requiredHeaderPieces).coerceAtMost(lastPiece + 1)) {
            if (th.havePiece(p)) readyHeaderCount++
          }
          val tailReady = (lastPiece <= firstPiece + 1) || th.havePiece(lastPiece)

          val bufferPct = (
            ((readyHeaderCount.toFloat() / requiredHeaderPieces.coerceAtLeast(1)) * 80f) +
              (if (tailReady) 20f else 0f)
            ).toInt().coerceIn(0, 100)

          if (!serverStarted) {
            _state.value = TorrentStreamState.Buffering(
              fileName = fileName,
              progressPercent = bufferPct,
              peers = peers,
              downloadRateBps = rate,
              totalSizeBytes = fileSize
            )

            if (readyHeaderCount >= requiredHeaderPieces && targetFile.exists()) {
              val server = LocalHttpRangeServer(
                file = targetFile,
                totalLength = fileSize,
                mimeType = LocalHttpRangeServer.inferMimeType(fileName),
                isByteRangeAvailable = { offset, len ->
                  isRangeDownloaded(th, fileOffset + offset, len, pieceLength, totalPieces)
                },
                prioritizeByteOffset = { offset ->
                  val piece = ((fileOffset + offset) / pieceLength).toInt()
                    .coerceIn(firstPiece, lastPiece)
                  prioritizeWindow(th, piece, firstPiece, lastPiece)
                }
              )
              val url = server.start()
              httpServer = server
              serverStarted = true
              _state.value = TorrentStreamState.Ready(
                localStreamUrl = url,
                fileName = fileName,
                peers = peers,
                downloadRateBps = rate,
                totalSizeBytes = fileSize,
                downloadedBytes = downloaded
              )
            }
          } else {
            val currentUrl = httpServer?.streamUrl ?: break
            _state.value = TorrentStreamState.Ready(
              localStreamUrl = currentUrl,
              fileName = fileName,
              peers = peers,
              downloadRateBps = rate,
              totalSizeBytes = fileSize,
              downloadedBytes = downloaded
            )
          }

          delay(750)
        }
      } catch (t: Throwable) {
        if (isActive) {
          _state.value = TorrentStreamState.Error(describeTorrentFailure(t))
        }
      }
    }
  }

  private fun describeTorrentFailure(t: Throwable): String {
    val raw = t.message.orEmpty()
    val linkFailure = t is UnsatisfiedLinkError ||
      raw.contains("dlopen failed", ignoreCase = true) ||
      raw.contains("cannot locate symbol", ignoreCase = true) ||
      raw.contains("libtorrent4j", ignoreCase = true)
    return if (linkFailure) TORRENT_UNSUPPORTED_MESSAGE
    else raw.ifBlank { "Torrent streaming engine encountered an error." }
  }

  companion object {
    // libtorrent4j 2.1.x native libraries import getifaddrs/freeifaddrs (API 24)
    // and aligned_alloc (API 28); dlopen rejects them on older Android.
    internal const val TORRENT_UNSUPPORTED_MESSAGE =
      "Torrent streaming is not supported on this device: the torrent engine needs Android 9 " +
        "(API 28) or newer. Go back and pick a direct stream instead."
  }

  private fun selectVideoFileIndex(ti: TorrentInfo, preferredIdx: Int?): Int {
    val files = ti.files()
    val count = ti.numFiles()
    if (preferredIdx != null && preferredIdx in 0 until count) {
      return preferredIdx
    }
    var bestVideoIdx = -1
    var bestVideoSize = -1L
    var largestIdx = 0
    var largestSize = -1L

    for (i in 0 until count) {
      val size = files.fileSize(i)
      if (size > largestSize) {
        largestSize = size
        largestIdx = i
      }
      val ext = files.filePath(i).substringAfterLast('.', "").lowercase()
      if (ext in videoExtensions && size > bestVideoSize) {
        bestVideoSize = size
        bestVideoIdx = i
      }
    }
    return if (bestVideoIdx >= 0) bestVideoIdx else largestIdx
  }

  private fun prioritizeWindow(
    th: TorrentHandle,
    currentPiece: Int,
    firstPiece: Int,
    lastPiece: Int
  ) {
    val windowEnd = (currentPiece + 10).coerceAtMost(lastPiece)
    for (p in currentPiece.coerceAtLeast(firstPiece)..windowEnd) {
      if (!th.havePiece(p)) {
        val deadline = 1_000 + ((p - currentPiece) * 600)
        try {
          th.setPieceDeadline(p, deadline)
        } catch (_: Throwable) {
        }
      }
    }
  }

  private fun isRangeDownloaded(
    th: TorrentHandle,
    absoluteOffset: Long,
    length: Int,
    pieceLength: Long,
    totalPieces: Int
  ): Boolean {
    if (!th.isValid) return false
    val startPiece = (absoluteOffset / pieceLength).toInt().coerceIn(0, (totalPieces - 1).coerceAtLeast(0))
    val endPiece = ((absoluteOffset + length - 1L) / pieceLength).toInt()
      .coerceIn(startPiece, (totalPieces - 1).coerceAtLeast(0))
    for (p in startPiece..endPiece) {
      if (!th.havePiece(p)) return false
    }
    return true
  }

  fun stopStream() {
    monitorJob?.cancel()
    monitorJob = null

    httpServer?.stop()
    httpServer = null

    val handle = activeHandle
    activeHandle = null
    if (handle != null && handle.isValid) {
      try {
        sessionManager?.remove(handle)
      } catch (_: Throwable) {
      }
    }
    _state.value = TorrentStreamState.Idle
  }

  fun getCacheSizeBytes(): Long = computeDirSize(cacheRoot)

  fun clearCache(): Long {
    stopStream()
    if (cacheRoot.exists()) {
      cacheRoot.deleteRecursively()
      cacheRoot.mkdirs()
    }
    return 0L
  }

  private fun computeDirSize(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return dir.listFiles()?.sumOf { computeDirSize(it) } ?: 0L
  }

  fun shutdown() {
    stopStream()
    if (sessionStarted.getAndSet(false)) {
      try {
        sessionManager?.stop()
      } catch (_: Throwable) {
      }
      sessionManager = null
    }
  }
}
