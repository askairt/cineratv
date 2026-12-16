package io.github.askairt.cineratv.player

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight loopback HTTP/1.1 byte-range server (127.0.0.1) that serves a progressively
 * downloading torrent file directly to Media3 ExoPlayer with full HTTP 206 seeking support.
 */
class LocalHttpRangeServer(
  private val file: File,
  private val totalLength: Long,
  private val mimeType: String,
  private val isByteRangeAvailable: (offset: Long, length: Int) -> Boolean,
  private val prioritizeByteOffset: (offset: Long) -> Unit
) {
  private var serverSocket: ServerSocket? = null
  private val running = AtomicBoolean(false)
  private val executor: ExecutorService = Executors.newCachedThreadPool()

  @Volatile
  var port: Int = 0
    private set

  val streamUrl: String
    get() = "http://127.0.0.1:$port/stream"

  fun start(): String {
    if (running.getAndSet(true)) return streamUrl
    val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
    serverSocket = socket
    port = socket.localPort

    executor.execute {
      while (running.get()) {
        try {
          val client = socket.accept()
          executor.execute { handleClient(client) }
        } catch (_: Throwable) {
          if (!running.get()) break
        }
      }
    }
    return streamUrl
  }

  fun stop() {
    if (!running.getAndSet(false)) return
    try {
      serverSocket?.close()
    } catch (_: Throwable) {
    }
    serverSocket = null
    executor.shutdownNow()
  }

  private fun handleClient(socket: Socket) {
    socket.use { client ->
      try {
        client.soTimeout = 30_000
        val reader = BufferedReader(InputStreamReader(client.getInputStream()))
        val requestLine = reader.readLine() ?: return
        val parts = requestLine.split(" ")
        if (parts.size < 2) return
        val method = parts[0].uppercase()

        var rangeHeader: String? = null
        while (true) {
          val line = reader.readLine() ?: break
          if (line.isBlank()) break
          if (line.startsWith("Range:", ignoreCase = true)) {
            rangeHeader = line.substringAfter(":").trim()
          }
        }

        val out = client.getOutputStream()
        if (totalLength <= 0L) {
          writeError(out, 404, "Not Found")
          return
        }

        var start = 0L
        var end = totalLength - 1L
        var isPartial = false

        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
          val spec = rangeHeader.removePrefix("bytes=").substringBefore(",").trim()
          val bounds = spec.split("-")
          if (bounds.size == 2) {
            val s = bounds[0].trim().toLongOrNull()
            val e = bounds[1].trim().toLongOrNull()
            when {
              s != null && e != null -> {
                start = s.coerceIn(0L, totalLength - 1L)
                end = e.coerceIn(start, totalLength - 1L)
                isPartial = true
              }
              s != null -> {
                start = s.coerceIn(0L, totalLength - 1L)
                end = totalLength - 1L
                isPartial = true
              }
              e != null -> {
                start = (totalLength - e).coerceAtLeast(0L)
                end = totalLength - 1L
                isPartial = true
              }
            }
          }
        }

        val contentLength = (end - start) + 1L
        val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        val headers = buildString {
          append("$statusLine\r\n")
          append("Content-Type: $mimeType\r\n")
          append("Accept-Ranges: bytes\r\n")
          append("Content-Length: $contentLength\r\n")
          if (isPartial) {
            append("Content-Range: bytes $start-$end/$totalLength\r\n")
          }
          append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.flush()

        if (method == "HEAD") return

        prioritizeByteOffset(start)
        streamFileRange(out, start, end)
      } catch (_: Throwable) {
        // Client disconnected or seeked to a new range — expected during ExoPlayer scrubbing
      }
    }
  }

  private fun streamFileRange(out: OutputStream, start: Long, end: Long) {
    val waitStartMs = System.currentTimeMillis()
    while (running.get() && !file.exists()) {
      if (System.currentTimeMillis() - waitStartMs > 25_000L) return
      Thread.sleep(150)
    }
    if (!running.get() || !file.exists()) return

    RandomAccessFile(file, "r").use { raf ->
      val buffer = ByteArray(64 * 1024)
      var currentOffset = start
      var lastPrioOffset = -1L

      while (running.get() && currentOffset <= end) {
        val remaining = (end - currentOffset + 1L).coerceAtMost(buffer.size.toLong()).toInt()
        if (lastPrioOffset < 0L || currentOffset - lastPrioOffset >= 512 * 1024L) {
          prioritizeByteOffset(currentOffset)
          lastPrioOffset = currentOffset
        }

        var waitedMs = 0L
        while (running.get() && !isByteRangeAvailable(currentOffset, remaining)) {
          if (waitedMs == 0L) prioritizeByteOffset(currentOffset)
          if (waitedMs >= 25_000L) return
          Thread.sleep(120)
          waitedMs += 120
        }
        if (!running.get()) return

        raf.seek(currentOffset)
        val read = raf.read(buffer, 0, remaining)
        if (read <= 0) {
          Thread.sleep(100)
          continue
        }
        out.write(buffer, 0, read)
        currentOffset += read
      }
      out.flush()
    }
  }

  private fun writeError(out: OutputStream, code: Int, reason: String) {
    val response = "HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    out.write(response.toByteArray(Charsets.US_ASCII))
    out.flush()
  }

  companion object {
    fun inferMimeType(fileName: String): String {
      val lower = fileName.lowercase()
      return when {
        lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
        lower.endsWith(".mkv") -> "video/x-matroska"
        lower.endsWith(".webm") -> "video/webm"
        lower.endsWith(".mov") -> "video/quicktime"
        lower.endsWith(".avi") -> "video/x-msvideo"
        lower.endsWith(".ts") -> "video/mp2t"
        else -> "video/mp4"
      }
    }
  }
}
