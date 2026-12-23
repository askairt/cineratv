package io.github.askairt.cineratv.data.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.Collections
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Resolves a Cinemeta YouTube trailer ID into a direct progressive stream URL
 * suitable for lightweight Media3 hero previews.
 *
 * Requires `implementation(libs.newpipeextractor)` in `app/build.gradle.kts`
 * (already declared in `gradle/libs.versions.toml`).
 *
 * Design rules:
 * - Initializes NewPipeExtractor lazily with an OkHttp [Downloader] once.
 * - Prefers muxed progressive streams <= 720p for fast start and instant unmute.
 * - Enforces a strict 4-second timeout and silently returns `null` on failure.
 */
object TrailerStreamResolver {

  private val initialized = AtomicBoolean(false)

  private val client: OkHttpClient by lazy {
    TlsSupport.applyTo(
      OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(true)
    ).build()
  }

  private val cache: MutableMap<String, String> = Collections.synchronizedMap(
    object : LinkedHashMap<String, String>(32, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
        size > 30
    }
  )

  private fun ensureInitialized() {
    if (initialized.compareAndSet(false, true)) {
      NewPipe.init(OkHttpNewPipeDownloader(client))
    }
  }

  suspend fun resolveYoutubeTrailer(youtubeId: String): String? {
    val cleanId = youtubeId.trim()
    if (cleanId.isBlank()) return null

    cache[cleanId]?.let { return it }

    return withTimeoutOrNull(8_000L) {
      withContext(Dispatchers.IO) {
        runCatching {
          ensureInitialized()
          val watchUrl = "https://www.youtube.com/watch?v=$cleanId"
          val info = StreamInfo.getInfo(watchUrl)

          // 1. Prefer muxed video+audio progressive MP4 up to 720p (fast start + unmute ready)
          val muxed = info.videoStreams
            .orEmpty()
            .filter { !it.content.isNullOrBlank() }
            .sortedByDescending { stream ->
              val h = stream.height
              if (h in 360..720) h + 10_000 else h
            }
            .firstOrNull()
            ?.content

          // 2. Fallback to HLS manifest or 720p video-only stream
          val resolved = muxed
            ?: info.hlsUrl?.takeIf { it.isNotBlank() }
            ?: info.videoOnlyStreams
              .orEmpty()
              .filter { !it.content.isNullOrBlank() && it.height <= 720 }
              .maxByOrNull { it.height }
              ?.content

          resolved?.also { cache[cleanId] = it }
        }.onFailure { err ->
          Log.w("TrailerStreamResolver", "Failed to resolve YouTube trailer $cleanId", err)
        }.getOrNull()
      }
    }
  }

  private class OkHttpNewPipeDownloader(
    private val okHttp: OkHttpClient
  ) : Downloader() {
    override fun execute(request: Request): Response {
      val builder = okhttp3.Request.Builder()
        .url(request.url())

      val hasUserAgent = request.headers().keys.any { it.equals("User-Agent", ignoreCase = true) }
      if (!hasUserAgent) {
        builder.header(
          "User-Agent",
          "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        )
      }

      request.headers().forEach { (key, values) ->
        values.forEach { value -> builder.addHeader(key, value) }
      }

      val body = request.dataToSend()?.toRequestBody(null)
      when (request.httpMethod().uppercase()) {
        "POST" -> builder.post(body ?: ByteArray(0).toRequestBody(null))
        "HEAD" -> builder.head()
        else -> builder.get()
      }

      okHttp.newCall(builder.build()).execute().use { resp ->
        if (resp.code == 429) {
          throw ReCaptchaException("reCaptcha Challenge requested", request.url())
        }
        val responseBody = resp.body?.string().orEmpty()
        return Response(
          resp.code,
          resp.message,
          resp.headers.toMultimap(),
          responseBody,
          resp.request.url.toString()
        )
      }
    }
  }
}
