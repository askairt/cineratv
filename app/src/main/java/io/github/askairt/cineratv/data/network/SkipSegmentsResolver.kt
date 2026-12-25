package io.github.askairt.cineratv.data.network

import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

enum class SkipSegmentType(val label: String) {
  INTRO("Skip Intro"),
  RECAP("Skip Recap"),
  OUTRO("Skip Outro")
}

data class SkipSegment(
  val type: SkipSegmentType,
  val startMs: Long,
  val endMs: Long
)

/**
 * Resolves crowdsourced Intro / Recap / Outro timestamps from keyless public APIs:
 * 1. IntroDB (`https://api.introdb.app/segments?imdb_id=...&season=...&episode=...`)
 * 2. AniSkip fallback for anime (`api.ani.zip` IMDb -> MAL ID mapping -> `api.aniskip.com/v2/skip-times`)
 *
 * Results are cached in memory and network errors fail silently to an empty list.
 */
object SkipSegmentsResolver {
  private const val MAX_CACHE_ENTRIES = 120
  private const val TIMEOUT_MS = 5_000L
  private const val MIN_SEGMENT_MS = 2_000L
  private const val USER_AGENT = "CineraTV/1.9 (Android; editorial media client)"
  private val IMDB_ID_REGEX = Regex("^tt\\d{5,12}$")

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(3, TimeUnit.SECONDS)
      .readTimeout(4, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }

  private val segmentCache: MutableMap<String, List<SkipSegment>> = Collections.synchronizedMap(
    object : LinkedHashMap<String, List<SkipSegment>>(32, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SkipSegment>>?): Boolean {
        return size > MAX_CACHE_ENTRIES
      }
    }
  )

  private val malIdCache: MutableMap<String, Int> = Collections.synchronizedMap(
    object : LinkedHashMap<String, Int>(32, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?): Boolean {
        return size > MAX_CACHE_ENTRIES
      }
    }
  )

  suspend fun fetchSegments(
    imdbId: String,
    season: Int,
    episode: Int,
    episodeLengthSec: Int = 0
  ): List<SkipSegment> {
    val cleanId = imdbId.trim()
    if (!IMDB_ID_REGEX.matches(cleanId) || season <= 0 || episode <= 0) return emptyList()
    val cacheKey = "$cleanId:$season:$episode"
    synchronized(segmentCache) {
      segmentCache[cacheKey]?.let { return it }
    }

    val resolved = withTimeoutOrNull(TIMEOUT_MS) {
      withContext(Dispatchers.IO) {
        val introDb = fetchIntroDb(cleanId, season, episode)
        if (introDb.isNotEmpty()) return@withContext introDb
        fetchAniSkipFallback(cleanId, episode, episodeLengthSec)
      }
    }.orEmpty()

    if (resolved.isNotEmpty()) {
      synchronized(segmentCache) { segmentCache[cacheKey] = resolved }
    }
    return resolved
  }

  private fun executeGet(url: String): String? = runCatching {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", USER_AGENT)
      .header("Accept", "application/json")
      .build()
    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return@use null
      resp.body.string().takeIf { it.isNotBlank() }
    }
  }.getOrNull()

  private fun fetchIntroDb(imdbId: String, season: Int, episode: Int): List<SkipSegment> {
    val url = "https://api.introdb.app/segments?imdb_id=$imdbId&season=$season&episode=$episode"
    val body = executeGet(url) ?: return emptyList()
    return parseIntroDbJson(body)
  }

  private fun fetchAniSkipFallback(
    imdbId: String,
    episode: Int,
    episodeLengthSec: Int
  ): List<SkipSegment> {
    val malId = resolveMalId(imdbId) ?: return emptyList()
    val url = "https://api.aniskip.com/v2/skip-times/$malId/$episode" +
      "?types[]=op&types[]=ed&types[]=recap&episodeLength=${episodeLengthSec.coerceAtLeast(0)}"
    val body = executeGet(url) ?: return emptyList()
    return parseAniSkipJson(body)
  }

  private fun resolveMalId(imdbId: String): Int? {
    synchronized(malIdCache) {
      malIdCache[imdbId]?.let { return it.takeIf { id -> id > 0 } }
    }
    val body = executeGet("https://api.ani.zip/mappings?imdb_id=$imdbId") ?: return null
    val malId = runCatching {
      JSONObject(body).optJSONObject("mappings")?.optInt("mal_id", -1) ?: -1
    }.getOrDefault(-1)
    if (malId > 0) {
      synchronized(malIdCache) { malIdCache[imdbId] = malId }
      return malId
    }
    return null
  }

  internal fun parseIntroDbJson(rawJson: String): List<SkipSegment> = runCatching {
    val root = JSONObject(rawJson)
    val out = mutableListOf<SkipSegment>()

    fun readSegment(key: String, type: SkipSegmentType) {
      val obj = root.optJSONObject(key) ?: return
      val startMs = when {
        obj.has("start_ms") && !obj.isNull("start_ms") -> obj.optLong("start_ms")
        obj.has("start_sec") && !obj.isNull("start_sec") -> (obj.optDouble("start_sec") * 1000.0).toLong()
        else -> return
      }
      val endMs = when {
        obj.has("end_ms") && !obj.isNull("end_ms") -> obj.optLong("end_ms")
        obj.has("end_sec") && !obj.isNull("end_sec") -> (obj.optDouble("end_sec") * 1000.0).toLong()
        else -> return
      }
      if (startMs >= 0L && endMs - startMs >= MIN_SEGMENT_MS) {
        out.add(SkipSegment(type = type, startMs = startMs, endMs = endMs))
      }
    }

    readSegment("recap", SkipSegmentType.RECAP)
    readSegment("intro", SkipSegmentType.INTRO)
    readSegment("outro", SkipSegmentType.OUTRO)
    if (out.none { it.type == SkipSegmentType.OUTRO }) {
      readSegment("credits", SkipSegmentType.OUTRO)
    }
    out.sortedBy { it.startMs }
  }.getOrDefault(emptyList())

  internal fun parseAniSkipJson(rawJson: String): List<SkipSegment> = runCatching {
    val root = JSONObject(rawJson)
    if (!root.optBoolean("found", false)) return emptyList()
    val results = root.optJSONArray("results") ?: return emptyList()
    val out = mutableListOf<SkipSegment>()
    for (i in 0 until results.length()) {
      val item = results.optJSONObject(i) ?: continue
      val skipType = when (item.optString("skipType").lowercase()) {
        "op", "mixed-op" -> SkipSegmentType.INTRO
        "ed", "mixed-ed" -> SkipSegmentType.OUTRO
        "recap" -> SkipSegmentType.RECAP
        else -> continue
      }
      val interval = item.optJSONObject("interval") ?: continue
      val startSec = interval.optDouble("startTime", Double.NaN)
      val endSec = interval.optDouble("endTime", Double.NaN)
      if (startSec.isNaN() || endSec.isNaN()) continue
      val startMs = (startSec * 1000.0).toLong()
      val endMs = (endSec * 1000.0).toLong()
      if (startMs >= 0L && endMs - startMs >= MIN_SEGMENT_MS) {
        out.add(SkipSegment(type = skipType, startMs = startMs, endMs = endMs))
      }
    }
    out.distinctBy { it.type }.sortedBy { it.startMs }
  }.getOrDefault(emptyList())
}
