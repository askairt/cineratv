package io.github.askairt.cineratv.cast

import io.github.askairt.cineratv.cast.protocol.CastFormat
import io.github.askairt.cineratv.cast.protocol.CastSubtitleOption
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response

/**
 * The phone's LAN edge. It never exposes an arbitrary proxy: every upstream URL
 * is registered by the cast session, and every request must carry the session
 * token in its path. The TV only ever receives phone-local URLs.
 */
class CastMediaServer(
  private val bindAddress: InetAddress,
  private val token: String,
  private val sourceUrl: String,
  private val sourceHeaders: Map<String, String>,
  private val format: CastFormat,
  private val subtitleSources: List<SubtitleSource> = emptyList(),
  private val subtitleHeaders: Map<String, String> = emptyMap(),
  private val httpClient: OkHttpClient = defaultClient()
) {
  private val running = AtomicBoolean(false)
  private val executor: ExecutorService = Executors.newCachedThreadPool()
  private val resources = HlsResourceStore()
  private val dashResources = DashResourceStore()

  @Volatile private var serverSocket: ServerSocket? = null
  @Volatile private var baseUrl: String = ""

  @Volatile var port: Int = 0
    private set

  val streamUrl: String
    get() = when (format) {
      CastFormat.HLS -> "$baseUrl/master.m3u8"
      CastFormat.DASH -> "$baseUrl/manifest.mpd"
      CastFormat.PROGRESSIVE -> "$baseUrl/media"
    }

  fun subtitleLocalUrl(upstreamUrl: String): String? {
    val index = subtitleSources.indexOfFirst { it.url == upstreamUrl }
    if (index < 0) return null
    return "$baseUrl/subtitle/$index"
  }

  fun subtitleOptions(): List<CastSubtitleOption> =
    subtitleSources.mapIndexed { index, source ->
      CastSubtitleOption(
        url = "$baseUrl/subtitle/$index",
        mime = source.mime,
        language = source.language,
        label = source.label
      )
    }

  @Synchronized
  fun start(): String {
    if (running.get()) return streamUrl
    val socket = ServerSocket(0, 32, bindAddress)
    serverSocket = socket
    port = socket.localPort
    val rawHost = bindAddress.hostAddress.orEmpty().substringBefore('%')
    val host = if (rawHost.contains(':')) {
      "[$rawHost]"
    } else {
      rawHost
    }
    baseUrl = "http://$host:$port/c/$token"
    running.set(true)
    executor.execute {
      while (running.get()) {
        try {
          val client = socket.accept()
          executor.execute { handle(client) }
        } catch (_: Throwable) {
          if (!running.get()) break
        }
      }
    }
    return streamUrl
  }

  fun stop() {
    if (!running.getAndSet(false)) return
    runCatching { serverSocket?.close() }
    serverSocket = null
    executor.shutdownNow()
    httpClient.dispatcher.cancelAll()
    httpClient.connectionPool.evictAll()
  }

  private fun handle(socket: Socket) {
    socket.use { client ->
      try {
        client.soTimeout = 30_000
        val input = BufferedInputStream(client.getInputStream())
        val out = BufferedOutputStream(client.getOutputStream())
        val request = readRequest(input) ?: return
        val prefix = "/c/$token/"
        if (!request.path.startsWith(prefix)) {
          writeError(out, 403, "Forbidden")
          return
        }
        val rest = request.path.removePrefix(prefix)
        when (format) {
          CastFormat.HLS -> routeHls(rest, request, out)
          CastFormat.PROGRESSIVE -> routeProgressive(rest, request, out)
          CastFormat.DASH -> routeDash(rest, request, out)
        }
        out.flush()
      } catch (_: Throwable) {
        // The TV closed a range request or a segment early. Expected while seeking.
      }
    }
  }

  private fun routeHls(rest: String, request: HttpRequest, out: OutputStream) {
    when {
      rest == "master.m3u8" -> servePlaylist(sourceUrl, sourceHeaders, request, out)
      rest.startsWith("hls/") -> {
        val resource = resources.get(rest.removePrefix("hls/").substringBefore('?'))
        if (resource == null) {
          writeError(out, 404, "Unknown HLS resource")
          return
        }
        if (resource.kind == HlsResourceKind.PLAYLIST) {
          servePlaylist(resource.url, sourceHeaders, request, out)
        } else {
          proxyStream(resource.url, sourceHeaders, request, out)
        }
      }
      else -> if (!serveSubtitle(rest, request, out)) writeError(out, 404, "Not Found")
    }
  }

  private fun routeProgressive(rest: String, request: HttpRequest, out: OutputStream) {
    when {
      rest == "media" -> proxyStream(sourceUrl, sourceHeaders, request, out)
      else -> if (!serveSubtitle(rest, request, out)) writeError(out, 404, "Not Found")
    }
  }

  private fun serveSubtitle(rest: String, request: HttpRequest, out: OutputStream): Boolean {
    if (!rest.startsWith("subtitle/")) return false
    val index = rest.removePrefix("subtitle/").substringBefore('?').toIntOrNull() ?: return false
    val source = subtitleSources.getOrNull(index) ?: return false
    proxyStream(source.url, subtitleHeaders, request, out)
    return true
  }

  private fun routeDash(rest: String, request: HttpRequest, out: OutputStream) {
    when {
      rest == "manifest.mpd" -> serveDashManifest(sourceUrl, sourceHeaders, request, out)
      rest.startsWith("dash-abs/") -> {
        val remainder = rest.removePrefix("dash-abs/")
        val id = remainder.substringBefore('/')
        val tail = remainder.substringAfter('/', "")
        val resource = dashResources.get(id)
        if (resource == null || resource.kind != DashResourceKind.DIRECTORY) {
          writeError(out, 404, "Unknown DASH directory")
          return
        }
        val target = resolveAgainst(resource.url, tail + querySuffix(request))
        if (target == null) {
          writeError(out, 404, "Invalid DASH path")
          return
        }
        proxyStream(target, sourceHeaders, request, out)
      }
      rest.startsWith("dash-file/") -> {
        val id = rest.removePrefix("dash-file/").substringBefore('/')
        val resource = dashResources.get(id)
        if (resource == null || resource.kind != DashResourceKind.FILE) {
          writeError(out, 404, "Unknown DASH file")
          return
        }
        proxyStream(resource.url, sourceHeaders, request, out)
      }
      rest.startsWith("dash-tpl/") -> {
        val remainder = rest.removePrefix("dash-tpl/")
        val id = remainder.substringBefore('/')
        val tail = remainder.substringAfter('/', "")
        val resource = dashResources.get(id)
        val target = if (resource != null && resource.kind == DashResourceKind.TEMPLATE) {
          DashManifestRewriter(baseUrl, dashResources)
            .resolveTemplate(resource.url, tail + querySuffix(request))
        } else {
          null
        }
        if (target == null) {
          writeError(out, 404, "Unknown DASH segment")
          return
        }
        proxyStream(target, sourceHeaders, request, out)
      }
      else -> {
        // Relative URL from the MPD, resolved against the upstream manifest.
        val target = resolveAgainst(sourceUrl, rest + querySuffix(request))
        if (target == null) {
          writeError(out, 404, "Invalid DASH path")
          return
        }
        proxyStream(target, sourceHeaders, request, out)
      }
    }
  }

  private fun serveDashManifest(
    url: String,
    headers: Map<String, String>,
    request: HttpRequest,
    out: OutputStream
  ) {
    val builder = Request.Builder().url(url)
    applyUpstreamHeaders(builder, headers)
    builder.header("Accept-Encoding", "identity")
    builder.get()
    val response = try {
      httpClient.newCall(builder.build()).execute()
    } catch (_: IOException) {
      writeError(out, 502, "Upstream unavailable")
      return
    }
    response.use {
      if (!it.isSuccessful) {
        writeError(out, it.code, it.message.ifBlank { reason(it.code) })
        return
      }
      val bytes = it.body?.bytes() ?: ByteArray(0)
      val text = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF")
      if (!text.contains("<MPD", ignoreCase = true)) {
        writeBytes(
          out,
          200,
          "OK",
          it.header("Content-Type") ?: "application/octet-stream",
          bytes,
          request.method == "HEAD"
        )
        return
      }
      val rewritten = DashManifestRewriter(baseUrl, dashResources)
        .rewrite(text)
        .toByteArray(Charsets.UTF_8)
      writeBytes(
        out,
        200,
        "OK",
        "application/dash+xml",
        rewritten,
        request.method == "HEAD",
        mapOf("Cache-Control" to "no-cache")
      )
    }
  }

  private fun resolveAgainst(base: String, relative: String): String? =
    base.toHttpUrlOrNull()?.resolve(relative)?.toString()

  private fun querySuffix(request: HttpRequest): String =
    request.query?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()

  private fun proxyStream(
    url: String,
    headers: Map<String, String>,
    request: HttpRequest,
    out: OutputStream
  ) {
    val builder = Request.Builder().url(url)
    applyUpstreamHeaders(builder, headers)
    request.headers["range"]?.takeIf { it.isNotBlank() }?.let { builder.header("Range", it) }
    builder.header("Accept-Encoding", "identity")
    if (request.method == "HEAD") builder.head() else builder.get()

    val response = try {
      httpClient.newCall(builder.build()).execute()
    } catch (_: IOException) {
      writeError(out, 502, "Upstream unavailable")
      return
    }
    response.use { serveResponse(it, request.method == "HEAD", out) }
  }

  private fun serveResponse(response: Response, head: Boolean, out: OutputStream) {
    val body = response.body
    val length = body?.contentLength()?.takeIf { it >= 0L }
      ?: response.header("Content-Length")?.toLongOrNull()
    val headers = buildString {
      append("HTTP/1.1 ${response.code} ${response.message.ifBlank { reason(response.code) }}\r\n")
      response.header("Content-Type")?.let { append("Content-Type: $it\r\n") }
      if (length != null) append("Content-Length: $length\r\n")
      response.header("Content-Range")?.let { append("Content-Range: $it\r\n") }
      response.header("Accept-Ranges")?.let { append("Accept-Ranges: $it\r\n") }
      response.header("Content-Encoding")?.let { append("Content-Encoding: $it\r\n") }
      response.header("Cache-Control")?.let { append("Cache-Control: $it\r\n") }
      response.header("ETag")?.let { append("ETag: $it\r\n") }
      response.header("Last-Modified")?.let { append("Last-Modified: $it\r\n") }
      append("Connection: close\r\n\r\n")
    }
    out.write(headers.toByteArray(Charsets.US_ASCII))
    if (head) return
    val stream = body?.byteStream() ?: return
    stream.use { copy(it, out) }
  }

  private fun servePlaylist(
    url: String,
    headers: Map<String, String>,
    request: HttpRequest,
    out: OutputStream
  ) {
    val builder = Request.Builder().url(url)
    applyUpstreamHeaders(builder, headers)
    builder.header("Accept-Encoding", "identity")
    builder.get()
    val response = try {
      httpClient.newCall(builder.build()).execute()
    } catch (_: IOException) {
      writeError(out, 502, "Upstream unavailable")
      return
    }
    response.use {
      if (!it.isSuccessful) {
        writeError(out, it.code, it.message.ifBlank { reason(it.code) })
        return
      }
      val text = it.body?.string().orEmpty().removePrefix("\uFEFF")
      if (!text.trimStart().startsWith("#EXTM3U")) {
        writeBytes(
          out,
          200,
          "OK",
          it.header("Content-Type") ?: "application/octet-stream",
          text.toByteArray(Charsets.UTF_8),
          request.method == "HEAD"
        )
        return
      }
      val rewritten = HlsPlaylistRewriter(baseUrl, resources)
        .rewrite(it.request.url.toString(), text)
        .toByteArray(Charsets.UTF_8)
      writeBytes(
        out,
        200,
        "OK",
        "application/vnd.apple.mpegurl",
        rewritten,
        request.method == "HEAD",
        mapOf("Cache-Control" to "no-cache")
      )
    }
  }

  private fun applyUpstreamHeaders(builder: Request.Builder, headers: Map<String, String>) {
    var hasUserAgent = false
    headers.forEach { (key, value) ->
      val lower = key.lowercase()
      if (lower in SKIPPED_UPSTREAM_HEADERS) return@forEach
      if (value.any { it == '\r' || it == '\n' }) return@forEach
      if (lower == "user-agent") hasUserAgent = true
      builder.header(key, value)
    }
    if (!hasUserAgent) {
      builder.header(
        "User-Agent",
        "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
      )
    }
  }

  private fun writeBytes(
    out: OutputStream,
    code: Int,
    message: String,
    contentType: String,
    bytes: ByteArray,
    head: Boolean,
    extraHeaders: Map<String, String> = emptyMap()
  ) {
    val headers = buildString {
      append("HTTP/1.1 $code $message\r\n")
      append("Content-Type: $contentType\r\n")
      append("Content-Length: ${bytes.size}\r\n")
      extraHeaders.forEach { (key, value) -> append("$key: $value\r\n") }
      append("Connection: close\r\n\r\n")
    }
    out.write(headers.toByteArray(Charsets.US_ASCII))
    if (!head) out.write(bytes)
    out.flush()
  }

  private fun writeError(out: OutputStream, code: Int, message: String) {
    val bytes = "$code $message\n".toByteArray(Charsets.UTF_8)
    writeBytes(out, code, message, "text/plain; charset=utf-8", bytes, head = false)
  }

  private fun copy(input: InputStream, out: OutputStream) {
    val buffer = ByteArray(64 * 1024)
    while (true) {
      val read = input.read(buffer)
      if (read <= 0) break
      out.write(buffer, 0, read)
    }
  }

  private fun readRequest(input: InputStream): HttpRequest? {
    val requestLine = readLine(input) ?: return null
    val parts = requestLine.split(' ')
    if (parts.size < 2) return null
    val method = parts[0].uppercase()
    val target = parts[1]
    val uri = runCatching { URI(target) }.getOrNull()
    val path = uri?.path ?: target.substringBefore('?')
    val query = uri?.rawQuery ?: target.substringAfter('?', "").takeIf { it.isNotEmpty() }
    val headers = mutableMapOf<String, String>()
    while (true) {
      val line = readLine(input) ?: break
      if (line.isEmpty()) break
      val separator = line.indexOf(':')
      if (separator > 0) {
        headers[line.substring(0, separator).trim().lowercase()] =
          line.substring(separator + 1).trim()
      }
    }
    return HttpRequest(method, path, headers, query)
  }

  private fun readLine(input: InputStream): String? {
    val out = ByteArrayOutputStream()
    while (true) {
      val value = input.read()
      if (value < 0) {
        return if (out.size() == 0) null else out.toString(Charsets.US_ASCII.name())
      }
      if (value == '\n'.code) {
        val line = out.toString(Charsets.US_ASCII.name())
        return line.removeSuffix("\r")
      }
      if (out.size() > 16 * 1024) return null
      out.write(value)
    }
  }

  private fun reason(code: Int): String = when (code) {
    200 -> "OK"
    206 -> "Partial Content"
    301 -> "Moved Permanently"
    302 -> "Found"
    304 -> "Not Modified"
    400 -> "Bad Request"
    403 -> "Forbidden"
    404 -> "Not Found"
    405 -> "Method Not Allowed"
    502 -> "Bad Gateway"
    else -> "Error"
  }

  private data class HttpRequest(
    val method: String,
    val path: String,
    val headers: Map<String, String>,
    val query: String? = null
  )

  data class SubtitleSource(
    val url: String,
    val mime: String,
    val language: String? = null,
    val label: String? = null
  )

  companion object {
    private val SKIPPED_UPSTREAM_HEADERS = setOf(
      "host",
      "connection",
      "content-length",
      "accept-encoding",
      "range",
      "if-range",
      "transfer-encoding"
    )

    fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .followRedirects(true)
      .retryOnConnectionFailure(true)
      .build()
  }
}
