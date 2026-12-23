package io.github.askairt.cineratv.data.network

import io.github.askairt.cineratv.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class SimklPinChallenge(
  val userCode: String,
  val verificationUrl: String,
  val expiresInSec: Long,
  val intervalSec: Long
)

sealed interface SimklPinPollResult {
  data object Pending : SimklPinPollResult
  data class Approved(val accessToken: String, val expiresInSec: Long? = null) : SimklPinPollResult
  data class Error(val message: String) : SimklPinPollResult
}

data class SimklAccountSettings(val accountName: String?)

data class SimklRemoteItem(
  val imdbId: String,
  val title: String,
  val year: Int?,
  /** "movie" or "series" */
  val mediaType: String,
  val status: String,
  val posterUrl: String? = null,
  val watchedAtMs: Long? = null
)

data class SimklAllItems(
  val movies: List<SimklRemoteItem>,
  val shows: List<SimklRemoteItem>,
  val anime: List<SimklRemoteItem>
) {
  val all: List<SimklRemoteItem> get() = movies + shows + anime
}

/**
 * Minimal Simkl API client for the Device / PIN flow and library/history sync.
 *
 * Uses only OkHttp + org.json (no new dependencies). The client_id is supplied
 * by the caller (user-pasted or build-time BuildConfig default) and is sent as
 * the required `simkl-api-key` header as well as the PIN query parameter.
 * Access tokens are never logged.
 */
class SimklClient(
  private val baseUrl: String = DEFAULT_BASE_URL,
  private val userAgent: String = "CineraTV/${BuildConfig.VERSION_NAME}",
  private val httpClient: OkHttpClient = defaultHttpClient()
) {

  fun requestPin(clientId: String): Result<SimklPinChallenge> = runCatching {
    val clean = requireClientId(clientId)
    val url = urlBuilder("oauth", "pin")
      .addQueryParameter("client_id", clean)
      .build()
    val request = Request.Builder()
      .url(url)
      .simklHeaders(clean)
      .get()
      .build()
    val json = JSONObject(execute(request))
    val result = json.optString("result")
    if (result.equals("KO", ignoreCase = true)) {
      error(json.optString("message").ifBlank { "Simkl rejected the PIN request" })
    }
    val userCode = json.optString("user_code").trim()
    if (userCode.isBlank()) error("Simkl did not return a user code")
    SimklPinChallenge(
      userCode = userCode,
      verificationUrl = json.optString("verification_url")
        .ifBlank { json.optString("verification_uri") }
        .trim()
        .ifBlank { "https://simkl.com/pin" },
      expiresInSec = json.optLong("expires_in", 900L).let { if (it > 0L) it else 900L },
      intervalSec = json.optLong("interval", 5L).let { if (it > 0L) it else 5L }
    )
  }

  fun pollPin(clientId: String, userCode: String): Result<SimklPinPollResult> = runCatching {
    val clean = requireClientId(clientId)
    val code = userCode.trim()
    require(code.isNotBlank()) { "Missing Simkl user code" }
    val url = urlBuilder("oauth", "pin", code)
      .addQueryParameter("client_id", clean)
      .build()
    val request = Request.Builder()
      .url(url)
      .simklHeaders(clean)
      .get()
      .build()
    val json = JSONObject(execute(request))
    val result = json.optString("result")
    val token = cleanJsonString(json, "access_token")
    if (result.equals("OK", ignoreCase = true) || token != null) {
      if (token == null) {
        SimklPinPollResult.Error(
          json.optString("message").ifBlank { "Simkl returned no access token" }
        )
      } else {
        SimklPinPollResult.Approved(
          accessToken = token,
          expiresInSec = json.optLong("expires_in", 0L).takeIf { it > 0L }
        )
      }
    } else {
      val message = json.optString("message").trim()
      if (
        message.isBlank() ||
        message.contains("pending", ignoreCase = true) ||
        message.contains("wait", ignoreCase = true)
      ) {
        SimklPinPollResult.Pending
      } else {
        SimklPinPollResult.Error(message)
      }
    }
  }

  fun fetchUserSettings(clientId: String, accessToken: String): Result<SimklAccountSettings> =
    runCatching {
      val clean = requireClientId(clientId)
      val token = requireToken(accessToken)
      val request = Request.Builder()
        .url(urlBuilder("users", "settings").build())
        .simklHeaders(clean, token)
        .get()
        .build()
      val json = JSONObject(execute(request))
      val user = json.optJSONObject("user")
      val account = json.optJSONObject("account")
      val name = listOfNotNull(
        user?.let { cleanJsonString(it, "name") },
        user?.let { cleanJsonString(it, "username") },
        cleanJsonString(json, "name"),
        cleanJsonString(json, "username"),
        account?.let { cleanJsonString(it, "name") },
        account?.let { cleanJsonString(it, "username") }
      ).firstOrNull { it.isNotBlank() }
      SimklAccountSettings(name)
    }

  fun fetchAllItems(clientId: String, accessToken: String): Result<SimklAllItems> = runCatching {
    val clean = requireClientId(clientId)
    val token = requireToken(accessToken)
    val request = Request.Builder()
      .url(urlBuilder("sync", "all-items").build())
      .simklHeaders(clean, token)
      .get()
      .build()
    val json = JSONObject(execute(request))
    SimklAllItems(
      movies = parseItems(json.optJSONArray("movies"), defaultMediaType = "movie"),
      shows = parseItems(json.optJSONArray("shows"), defaultMediaType = "series"),
      anime = parseItems(json.optJSONArray("anime"), defaultMediaType = "series", isAnime = true)
    )
  }

  fun pushHistory(
    clientId: String,
    accessToken: String,
    imdbMovieIds: List<String>,
    imdbShowIds: List<String>
  ): Result<Unit> = runCatching {
    val clean = requireClientId(clientId)
    val token = requireToken(accessToken)
    val body = JSONObject().apply {
      put("movies", idsPayload(imdbMovieIds))
      put("shows", idsPayload(imdbShowIds))
    }
    postJson(listOf("sync", "history"), clean, token, body)
    Unit
  }

  fun pushWatchlist(
    clientId: String,
    accessToken: String,
    imdbMovieIds: List<String>,
    imdbShowIds: List<String>
  ): Result<Unit> = runCatching {
    val clean = requireClientId(clientId)
    val token = requireToken(accessToken)
    val body = JSONObject().apply {
      put("to", "plantowatch")
      put("movies", idsPayload(imdbMovieIds))
      put("shows", idsPayload(imdbShowIds))
    }
    postJson(listOf("sync", "add-to-list"), clean, token, body)
    Unit
  }

  fun removeHistory(
    clientId: String,
    accessToken: String,
    imdbMovieIds: List<String>,
    imdbShowIds: List<String> = emptyList()
  ): Result<Unit> = runCatching {
    val clean = requireClientId(clientId)
    val token = requireToken(accessToken)
    val body = JSONObject().apply {
      put("movies", idsPayload(imdbMovieIds))
      put("shows", idsPayload(imdbShowIds))
    }
    postJson(listOf("sync", "history", "remove"), clean, token, body)
    Unit
  }

  private fun urlBuilder(vararg pathSegments: String): okhttp3.HttpUrl.Builder {
    val parsed = baseUrl.trimEnd('/').toHttpUrlOrNull()
      ?: error("Invalid Simkl base URL")
    return parsed.newBuilder().apply {
      pathSegments.forEach { addPathSegment(it) }
    }
  }

  private fun Request.Builder.simklHeaders(
    clientId: String,
    accessToken: String? = null
  ): Request.Builder {
    header("simkl-api-key", clientId)
    header("User-Agent", userAgent)
    header("Accept", "application/json")
    if (!accessToken.isNullOrBlank()) {
      header("Authorization", "Bearer $accessToken")
    }
    return this
  }

  private fun postJson(
    pathSegments: List<String>,
    clientId: String,
    accessToken: String,
    body: JSONObject
  ): String {
    val request = Request.Builder()
      .url(urlBuilder(*pathSegments.toTypedArray()).build())
      .simklHeaders(clientId, accessToken)
      .header("Content-Type", "application/json")
      .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
      .build()
    return execute(request)
  }

  private fun execute(request: Request): String {
    httpClient.newCall(request).execute().use { response ->
      val text = response.body?.string().orEmpty()
      if (!response.isSuccessful) {
        throw IOException(
          "Simkl HTTP ${response.code}" + if (text.isNotBlank()) ": ${text.take(180)}" else ""
        )
      }
      return text
    }
  }

  private fun parseItems(
    array: JSONArray?,
    defaultMediaType: String,
    isAnime: Boolean = false
  ): List<SimklRemoteItem> {
    if (array == null) return emptyList()
    val out = mutableListOf<SimklRemoteItem>()
    for (index in 0 until array.length()) {
      val entry = array.optJSONObject(index) ?: continue
      val media = entry.optJSONObject("movie")
        ?: entry.optJSONObject("show")
        ?: entry.optJSONObject("anime")
        ?: entry
      val ids = media.optJSONObject("ids") ?: entry.optJSONObject("ids")
      val imdb = ids?.let { cleanJsonString(it, "imdb") }
        ?.takeIf { it.startsWith("tt", ignoreCase = true) && it.length > 2 }
        ?: continue
      val title = cleanJsonString(media, "title")
        ?: cleanJsonString(entry, "title")
        ?: imdb
      val year = media.optInt("year", 0).takeIf { it > 0 }
        ?: entry.optInt("year", 0).takeIf { it > 0 }
      val poster = cleanJsonString(media, "poster")
        ?: cleanJsonString(entry, "poster")
        ?: cleanJsonString(media, "poster_url")
      val status = cleanJsonString(entry, "status")?.lowercase().orEmpty()
      val animeType = if (isAnime) cleanJsonString(media, "anime_type")?.lowercase() else null
      val mediaType = if (isAnime) {
        if (animeType == "movie") "movie" else "series"
      } else {
        defaultMediaType
      }
      val watchedAt = when {
        entry.has("last_watched_at") && !entry.isNull("last_watched_at") ->
          parseTimeMs(entry.opt("last_watched_at"))
        entry.has("watched_at") && !entry.isNull("watched_at") ->
          parseTimeMs(entry.opt("watched_at"))
        else -> null
      }
      out.add(
        SimklRemoteItem(
          imdbId = imdb,
          title = title,
          year = year,
          mediaType = mediaType,
          status = status,
          posterUrl = poster?.takeIf { it.startsWith("http", ignoreCase = true) },
          watchedAtMs = watchedAt
        )
      )
    }
    return out
  }

  private fun idsPayload(ids: List<String>): JSONArray {
    val array = JSONArray()
    ids.map { it.trim() }
      .filter { it.isNotBlank() }
      .distinct()
      .forEach { imdb ->
        array.put(JSONObject().put("ids", JSONObject().put("imdb", imdb)))
      }
    return array
  }

  private fun parseTimeMs(value: Any?): Long? = when (value) {
    is Number -> value.toLong().takeIf { it > 0L }
    is String -> value.trim().toLongOrNull()?.takeIf { it > 0L }
    else -> null
  }

  private fun cleanJsonString(obj: JSONObject, key: String): String? {
    if (!obj.has(key) || obj.isNull(key)) return null
    val value = obj.optString(key).trim()
    return value.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
  }

  private fun requireClientId(clientId: String): String {
    val clean = clientId.trim()
    require(clean.isNotBlank()) { "Enter a Simkl client_id first" }
    return clean
  }

  private fun requireToken(accessToken: String): String {
    val token = accessToken.trim()
    require(token.isNotBlank()) { "Not connected to Simkl" }
    return token
  }

  companion object {
    const val DEFAULT_BASE_URL = "https://api.simkl.com"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    fun defaultHttpClient(): OkHttpClient =
      TlsSupport.applyTo(
        OkHttpClient.Builder()
          .connectTimeout(10, TimeUnit.SECONDS)
          .readTimeout(15, TimeUnit.SECONDS)
          .writeTimeout(15, TimeUnit.SECONDS)
      ).build()
  }
}
