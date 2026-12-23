package io.github.askairt.cineratv.data.network

import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.model.MediaType
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class EnrichedCredits(
  val castMembers: List<CastMember>,
  val directors: List<String>,
  val producers: List<String>
)

/**
 * Enriches metadata credits beyond Cinemeta's 3-actor cap using public,
 * keyless APIs:
 * - Series: TVMaze (`/lookup/shows?imdb=...` with embedded cast & crew), which
 *   preserves billed order, headshots, character roles, and producer/director
 *   credits; falls back to Wikidata if unavailable or empty.
 * - Movies: Wikidata SPARQL (`P345` IMDb id -> `P161` cast + `P453` role +
 *   `P18` portrait, `P57` director, `P162` producer).
 *
 * Results (including misses) are cached in memory so revisiting a title is
 * instant. Network errors resolve to null quietly.
 */
object CreditsEnricher {
  private const val MAX_CACHE_ENTRIES = 120
  private const val TIMEOUT_MS = 6_500L
  private const val USER_AGENT = "CineraTV/1.8 (Android; editorial media client)"
  private val IMDB_ID_REGEX = Regex("^tt\\d{5,12}$")
  private val WIKIDATA_QID_REGEX = Regex("^Q\\d+$")

  private val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(4, TimeUnit.SECONDS)
      .readTimeout(5, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()
  }

  private val cache: MutableMap<String, EnrichedCredits?> = Collections.synchronizedMap(
    object : LinkedHashMap<String, EnrichedCredits?>(32, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, EnrichedCredits?>?): Boolean {
        return size > MAX_CACHE_ENTRIES
      }
    }
  )

  suspend fun fetchCredits(imdbId: String, mediaType: MediaType): EnrichedCredits? {
    val cleanId = imdbId.trim()
    if (!IMDB_ID_REGEX.matches(cleanId)) return null
    val cacheKey = "${mediaType.apiValue}:$cleanId"
    synchronized(cache) {
      if (cache.containsKey(cacheKey)) return cache[cacheKey]
    }

    val resolved = withTimeoutOrNull(TIMEOUT_MS) {
      withContext(Dispatchers.IO) {
        if (mediaType == MediaType.SERIES) {
          fetchFromTvMaze(cleanId) ?: fetchFromWikidata(cleanId)
        } else {
          fetchFromWikidata(cleanId)
        }
      }
    }

    if (resolved != null) {
      synchronized(cache) { cache[cacheKey] = resolved }
    }
    return resolved
  }

  private fun executeGet(url: String): String? = runCatching {
    val request = Request.Builder()
      .url(url)
      .header("User-Agent", USER_AGENT)
      .header("Accept", "application/json")
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) return@use null
      response.body?.string()?.takeIf { it.isNotBlank() }
    }
  }.getOrNull()

  internal fun fetchFromTvMaze(imdbId: String): EnrichedCredits? {
    val lookupBody = executeGet("https://api.tvmaze.com/lookup/shows?imdb=$imdbId") ?: return null
    val showId = runCatching { JSONObject(lookupBody).optInt("id", -1) }.getOrDefault(-1)
    if (showId <= 0) return null
    val detailBody = executeGet("https://api.tvmaze.com/shows/$showId?embed[]=cast&embed[]=crew")
      ?: return null
    return parseTvMazeCredits(detailBody)
  }

  internal fun parseTvMazeCredits(rawJson: String): EnrichedCredits? = runCatching {
    val embedded = JSONObject(rawJson).optJSONObject("_embedded") ?: return null
    val castByName = LinkedHashMap<String, CastMember>()
    val castArr = embedded.optJSONArray("cast") ?: JSONArray()
    for (i in 0 until castArr.length()) {
      val row = castArr.optJSONObject(i) ?: continue
      val person = row.optJSONObject("person") ?: continue
      val name = person.optString("name").trim()
      if (name.isBlank()) continue
      val character = row.optJSONObject("character")?.optString("name")?.trim()
        ?.takeIf { it.isNotBlank() }
      val img = person.optJSONObject("image")?.let { imageObj ->
        imageObj.optString("medium").takeIf { it.isNotBlank() }
          ?: imageObj.optString("original").takeIf { it.isNotBlank() }
      }
      val key = name.lowercase()
      val existing = castByName[key]
      if (existing == null) {
        castByName[key] = CastMember(name = name, character = character, photoUrl = img)
      } else if (existing.photoUrl == null && img != null) {
        castByName[key] = existing.copy(photoUrl = img)
      }
    }

    val directors = linkedSetOf<String>()
    val producers = linkedSetOf<String>()
    val crewArr = embedded.optJSONArray("crew") ?: JSONArray()
    for (i in 0 until crewArr.length()) {
      val row = crewArr.optJSONObject(i) ?: continue
      val type = row.optString("type").trim()
      val name = row.optJSONObject("person")?.optString("name")?.trim().orEmpty()
      if (name.isBlank()) continue
      when {
        type.equals("Director", ignoreCase = true) -> directors.add(name)
        type.equals("Creator", ignoreCase = true) ||
          type.equals("Producer", ignoreCase = true) ||
          type.equals("Executive Producer", ignoreCase = true) -> producers.add(name)
      }
    }

    if (castByName.isEmpty() && directors.isEmpty() && producers.isEmpty()) {
      null
    } else {
      EnrichedCredits(
        castMembers = castByName.values.toList(),
        directors = directors.toList(),
        producers = producers.toList()
      )
    }
  }.getOrNull()

  private fun fetchFromWikidata(imdbId: String): EnrichedCredits? {
    if (!IMDB_ID_REGEX.matches(imdbId)) return null
    val sparql = """
      SELECT ?kind ?personLabel ?roleLabel ?image WHERE {
        ?item wdt:P345 "$imdbId".
        {
          ?item p:P161 ?stmt.
          ?stmt ps:P161 ?person.
          BIND("cast" AS ?kind)
          OPTIONAL { ?stmt pq:P453 ?role. }
          OPTIONAL { ?person wdt:P18 ?image. }
        } UNION {
          ?item wdt:P57 ?person.
          BIND("director" AS ?kind)
        } UNION {
          ?item wdt:P162 ?person.
          BIND("producer" AS ?kind)
        }
        SERVICE wikibase:label { bd:serviceParam wikibase:language "en". }
      }
    """.trimIndent()
    val encoded = URLEncoder.encode(sparql, "UTF-8")
    val body = executeGet("https://query.wikidata.org/sparql?format=json&query=$encoded")
      ?: return null
    return parseWikidataCredits(body)
  }

  internal fun parseWikidataCredits(rawJson: String): EnrichedCredits? = runCatching {
    val bindings = JSONObject(rawJson)
      .optJSONObject("results")
      ?.optJSONArray("bindings") ?: return null
    val castByName = LinkedHashMap<String, CastMember>()
    val directors = linkedSetOf<String>()
    val producers = linkedSetOf<String>()

    for (i in 0 until bindings.length()) {
      val row = bindings.optJSONObject(i) ?: continue
      val kind = row.optJSONObject("kind")?.optString("value")?.trim().orEmpty()
      val name = row.optJSONObject("personLabel")?.optString("value")?.trim().orEmpty()
      if (name.isBlank() || WIKIDATA_QID_REGEX.matches(name)) continue
      when (kind) {
        "cast" -> {
          val rawRole = row.optJSONObject("roleLabel")?.optString("value")?.trim().orEmpty()
          val role = rawRole.takeIf { it.isNotBlank() && !WIKIDATA_QID_REGEX.matches(it) }
          val rawImg = row.optJSONObject("image")?.optString("value")?.trim()
          val thumbUrl = normalizeCommonsImageUrl(rawImg)
          val key = name.lowercase()
          val existing = castByName[key]
          if (existing == null) {
            castByName[key] = CastMember(name = name, character = role, photoUrl = thumbUrl)
          } else {
            castByName[key] = existing.copy(
              character = existing.character ?: role,
              photoUrl = existing.photoUrl ?: thumbUrl
            )
          }
        }
        "director" -> directors.add(name)
        "producer" -> producers.add(name)
      }
    }

    if (castByName.isEmpty() && directors.isEmpty() && producers.isEmpty()) {
      null
    } else {
      EnrichedCredits(
        castMembers = castByName.values.toList(),
        directors = directors.toList(),
        producers = producers.toList()
      )
    }
  }.getOrNull()

  internal fun normalizeCommonsImageUrl(raw: String?): String? {
    val value = raw?.trim().orEmpty()
    if (value.isBlank()) return null
    val https = if (value.startsWith("http://", ignoreCase = true)) {
      "https://" + value.removePrefix("http://")
    } else {
      value
    }
    return if (
      https.contains("commons.wikimedia.org/wiki/Special:FilePath/", ignoreCase = true) &&
      !https.contains("width=", ignoreCase = true)
    ) {
      if (https.contains('?')) "$https&width=300" else "$https?width=300"
    } else {
      https
    }
  }
}
