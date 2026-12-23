package io.github.askairt.cineratv.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * Resolves actor portrait thumbnails via Wikipedia's public REST summary API
 * when metadata providers (such as Cinemeta) return cast names without photo URLs.
 *
 * Results (including misses) are cached in memory so repeated visits to the same
 * cast member incur zero network calls.
 */
object CastPortraitResolver {
  private const val MAX_CACHE_ENTRIES = 200
  private const val TIMEOUT_MS = 3_500L

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(3, TimeUnit.SECONDS)
      .readTimeout(3, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }

  private val cache: MutableMap<String, String> = Collections.synchronizedMap(
    object : LinkedHashMap<String, String>(64, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
        return size > MAX_CACHE_ENTRIES
      }
    }
  )

  suspend fun resolvePortraitUrl(actorName: String): String? {
    val clean = actorName.trim()
    if (clean.isBlank()) return null

    cache[clean]?.let { cached ->
      return cached.takeIf { it.isNotEmpty() }
    }

    val resolved = withTimeoutOrNull(TIMEOUT_MS) {
      withContext(Dispatchers.IO) {
        fetchWikipediaThumbnail(clean)
      }
    }

    cache[clean] = resolved.orEmpty()
    return resolved
  }

  private fun fetchWikipediaThumbnail(actorName: String): String? {
    return runCatching {
      val slug = URLEncoder.encode(actorName.replace(' ', '_'), "UTF-8")
      val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
      val request = Request.Builder()
        .url(url)
        .header("User-Agent", "CineraTV/1.8 (Android; editorial media client)")
        .header("Accept", "application/json")
        .build()

      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return@use null
        val body = response.body?.string().orEmpty()
        if (body.isBlank()) return@use null
        val json = JSONObject(body)
        if (json.optString("type") == "disambiguation") return@use null
        json.optJSONObject("thumbnail")?.optString("source")?.takeIf { it.isNotBlank() }
          ?: json.optJSONObject("originalimage")?.optString("source")?.takeIf { it.isNotBlank() }
      }
    }.getOrNull()
  }
}
