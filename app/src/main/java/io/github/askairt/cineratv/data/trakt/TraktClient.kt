package io.github.askairt.cineratv.data.trakt

import io.github.askairt.cineratv.data.network.TlsSupport
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class TraktTokens(
  val accessToken: String,
  val refreshToken: String,
  val expiresInSeconds: Long
)

data class TraktDeviceCode(
  val deviceCode: String,
  val userCode: String,
  val verificationUrl: String,
  val expiresInSeconds: Int,
  val intervalSeconds: Int
)

/** One watched entry from Trakt's /users/me/history. */
data class TraktHistoryItem(
  val id: Long,
  val type: String,
  val title: String,
  val subtitle: String,
  val watchedAt: String,
  val imdbId: String? = null,
  val season: Int? = null,
  val episode: Int? = null
)

/** Pure JSON parsing and request building, kept Android-free for unit tests. */
object TraktParser {

  fun parseDeviceCode(text: String): TraktDeviceCode? {
    val obj = objectOf(text) ?: return null
    val deviceCode = obj.str("device_code")
    val userCode = obj.str("user_code")
    val verificationUrl = obj.str("verification_url")
    if (deviceCode.isBlank() || userCode.isBlank() || verificationUrl.isBlank()) return null
    return TraktDeviceCode(
      deviceCode = deviceCode,
      userCode = userCode,
      verificationUrl = verificationUrl,
      expiresInSeconds = obj.int("expires_in") ?: 600,
      intervalSeconds = obj.int("interval") ?: 5
    )
  }

  fun parseTokens(text: String): TraktTokens? {
    val obj = objectOf(text) ?: return null
    val access = obj.str("access_token")
    val refresh = obj.str("refresh_token")
    if (access.isBlank()) return null
    return TraktTokens(
      accessToken = access,
      refreshToken = refresh,
      expiresInSeconds = obj.int("expires_in")?.toLong() ?: 7L * 24 * 3600
    )
  }

  fun parseUsername(text: String): String? {
    val obj = objectOf(text) ?: return null
    return obj.str("username").takeIf { it.isNotBlank() }
        ?: obj.str("name").takeIf { it.isNotBlank() }
  }

  fun parseHistory(text: String): List<TraktHistoryItem> {
    val array = runCatching { Json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return emptyList()
    val out = mutableListOf<TraktHistoryItem>()
    array.forEachIndexed { index, element ->
      val obj = runCatching { element.jsonObject }.getOrNull() ?: return@forEachIndexed
      val type = obj.str("type")
      val watchedAt = obj.str("watched_at")
      val fullId = obj["id"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: index.toLong()
      if (type == "movie") {
        val movie = runCatching { obj["movie"]?.jsonObject }.getOrNull() ?: return@forEachIndexed
        val title = movie.str("title").ifBlank { "Untitled movie" }
        out.add(
          TraktHistoryItem(
            id = fullId,
            type = type,
            title = title,
            subtitle = movie.str("year"),
            watchedAt = watchedAt,
            imdbId = idsImdb(movie)
          )
        )
      } else if (type == "episode") {
        val episode = runCatching { obj["episode"]?.jsonObject }.getOrNull() ?: return@forEachIndexed
        val show = runCatching { obj["show"]?.jsonObject }.getOrNull() ?: return@forEachIndexed
        val season = episode.int("season")
        val number = episode.int("number")
        val episodeTitle = episode.str("title")
        val code = if (season != null && number != null) "S${season}E$number" else ""
        val subtitle = listOf(code, episodeTitle).filter { it.isNotBlank() }.joinToString(" • ")
        out.add(
          TraktHistoryItem(
            id = fullId,
            type = type,
            title = show.str("title").ifBlank { "Untitled show" },
            subtitle = subtitle,
            watchedAt = watchedAt,
            imdbId = idsImdb(show),
            season = season,
            episode = number
          )
        )
      }
    }
    return out
  }

  /**
   * Body for POST /scrobble/stop. Trakt marks the item watched when progress
   * is above 80%, so finishing an episode or movie lands in history.
   */
  fun buildScrobbleBody(
    progressPercent: Double,
    imdbId: String,
    season: Int? = null,
    episode: Int? = null
  ): String {
    val rounded = (progressPercent.coerceIn(0.0, 100.0) * 10.0).roundToInt() / 10.0
    return buildJsonObject {
      put("progress", JsonPrimitive(rounded))
      if (season != null && episode != null) {
        put(
          "episode",
          buildJsonObject {
            put("season", JsonPrimitive(season))
            put("number", JsonPrimitive(episode))
          }
        )
        put(
          "show",
          buildJsonObject {
            put(
              "ids",
              buildJsonObject { put("imdb", JsonPrimitive(imdbId)) }
            )
          }
        )
      } else {
        put(
          "movie",
          buildJsonObject {
            put(
              "ids",
              buildJsonObject { put("imdb", JsonPrimitive(imdbId)) }
            )
          }
        )
      }
    }.toString()
  }

  private fun idsImdb(obj: JsonObject): String? =
    runCatching { obj["ids"]?.jsonObject?.str("imdb")?.takeIf { it.isNotBlank() } }.getOrNull()

  private fun objectOf(text: String): JsonObject? =
    runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()

  private fun JsonObject.str(key: String): String =
    runCatching { get(key)?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()

  private fun JsonObject.int(key: String): Int? =
    runCatching { get(key)?.jsonPrimitive?.intOrNull }.getOrNull()
}

/**
 * Minimal Trakt API v2 client: device-code OAuth login, token refresh,
 * profile, watched history, and scrobble stop.
 *
 * Refresh tokens are single-use on Trakt, so refresh runs under a mutex.
 */
object TraktClient {
  private const val AUTH_BASE = "https://auth.trakt.tv"
  private const val API_BASE = "https://api.trakt.tv"
  private const val USER_AGENT = "CineraTV-Android"
  private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
  private val refreshMutex = Mutex()

  private val client: OkHttpClient by lazy {
    TlsSupport.applyTo(
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
    ).build()
  }

  private data class HttpResult(val code: Int, val body: String)

  suspend fun requestDeviceCode(clientId: String): Result<TraktDeviceCode> =
    withContext(Dispatchers.IO) {
      runCatching {
        val body = buildJsonObject { put("client_id", JsonPrimitive(clientId)) }.toString()
        val res = post("$AUTH_BASE/oauth/device/code", body, clientId)
        if (res.code !in 200..299) {
          throw IOException("Trakt refused the login request (HTTP ${res.code})")
        }
        TraktParser.parseDeviceCode(res.body)
          ?: throw IOException("Trakt returned an invalid login response")
      }
    }

  suspend fun pollDeviceToken(
    device: TraktDeviceCode,
    clientId: String,
    clientSecret: String
  ): Result<TraktTokens> = withContext(Dispatchers.IO) {
    runCatching {
      val body = buildJsonObject {
        put("code", JsonPrimitive(device.deviceCode))
        put("client_id", JsonPrimitive(clientId))
        put("client_secret", JsonPrimitive(clientSecret))
      }.toString()
      var interval = device.intervalSeconds.coerceAtLeast(1)
      val deadline = System.currentTimeMillis() + device.expiresInSeconds.coerceAtLeast(1) * 1000L
      while (System.currentTimeMillis() <= deadline) {
        val res = post("$AUTH_BASE/oauth/device/token", body, clientId)
        when (res.code) {
          200 -> return@runCatching TraktParser.parseTokens(res.body)
            ?: throw IOException("Trakt returned an invalid token response")
          400 -> Unit // Waiting for the user to approve the code.
          404 -> throw IOException("Trakt login code is not valid.")
          409 -> throw IOException("This Trakt login code was already used. Start login again.")
          410 -> throw IOException("The Trakt login code expired. Start login again.")
          418 -> throw IOException("Trakt login was denied on the Trakt website.")
          429 -> interval += 2
          else -> throw IOException("Trakt answered HTTP ${res.code}")
        }
        delay(interval * 1000L)
      }
      throw IOException("The Trakt login code expired. Start login again.")
    }
  }

  private fun refreshLocked(): String {
    val clientId = TraktPrefs.clientId()
    val clientSecret = TraktPrefs.clientSecret()
    val refreshToken = TraktPrefs.refreshToken()
    if (clientId.isBlank() || clientSecret.isBlank() || refreshToken.isBlank()) {
      TraktPrefs.clearTokens()
      throw IOException("Not signed in to Trakt")
    }
    val body = buildJsonObject {
      put("refresh_token", JsonPrimitive(refreshToken))
      put("client_id", JsonPrimitive(clientId))
      put("client_secret", JsonPrimitive(clientSecret))
      put("redirect_uri", JsonPrimitive("urn:ietf:wg:oauth:2.0:oob"))
      put("grant_type", JsonPrimitive("refresh_token"))
    }.toString()
    val res = post("$AUTH_BASE/oauth/token", body, clientId)
    if (res.code !in 200..299) {
      TraktPrefs.clearTokens()
      throw IOException("Trakt session expired. Sign in again.")
    }
    val tokens = TraktParser.parseTokens(res.body)
      ?: throw IOException("Trakt returned an invalid token response")
    TraktPrefs.saveTokens(tokens)
    return tokens.accessToken
  }

  private suspend fun validAccessToken(): String = withContext(Dispatchers.IO) {
    refreshMutex.withLock {
      val token = TraktPrefs.accessToken()
      if (token.isBlank() && TraktPrefs.refreshToken().isBlank()) {
        throw IOException("Not signed in to Trakt")
      }
      if (TraktPrefs.isAccessTokenFresh()) return@withLock token
      refreshLocked()
    }
  }

  suspend fun fetchProfile(): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      val token = validAccessToken()
      val res = get("$API_BASE/users/me", TraktPrefs.clientId(), token)
      if (res.code !in 200..299) throw IOException("Trakt profile request failed (HTTP ${res.code})")
      TraktParser.parseUsername(res.body) ?: throw IOException("Trakt profile response was empty")
    }
  }

  suspend fun fetchHistory(limit: Int = 20): Result<List<TraktHistoryItem>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val token = validAccessToken()
        val res = get(
          "$API_BASE/users/me/history?limit=${limit.coerceIn(1, 100)}&page=1",
          TraktPrefs.clientId(),
          token
        )
        if (res.code !in 200..299) {
          throw IOException("Trakt history request failed (HTTP ${res.code})")
        }
        TraktParser.parseHistory(res.body)
      }
    }

  /**
   * Reports playback progress to Trakt. Above 80% Trakt records the item as
   * watched in history. A 409 means it was just scrobbled and counts as done.
   */
  suspend fun scrobbleStop(
    imdbId: String,
    progressPercent: Double,
    season: Int? = null,
    episode: Int? = null
  ): Result<Unit> = withContext(Dispatchers.IO) {
    runCatching {
      if (!TraktPrefs.isLoggedIn()) throw IOException("Not signed in to Trakt")
      val token = validAccessToken()
      val body = TraktParser.buildScrobbleBody(
        progressPercent = progressPercent,
        imdbId = imdbId,
        season = season,
        episode = episode
      )
      val res = post("$API_BASE/scrobble/stop", body, TraktPrefs.clientId(), token)
      if (res.code != 409 && res.code !in 200..299) {
        throw IOException("Trakt scrobble failed (HTTP ${res.code})")
      }
    }
  }

  /** Revokes the token when possible, then clears local tokens. */
  suspend fun logout() {
    withContext(Dispatchers.IO) {
      runCatching {
        val token = TraktPrefs.accessToken()
        val clientId = TraktPrefs.clientId()
        val clientSecret = TraktPrefs.clientSecret()
        if (token.isNotBlank() && clientId.isNotBlank()) {
          val body = buildJsonObject {
            put("token", JsonPrimitive(token))
            put("client_id", JsonPrimitive(clientId))
            put("client_secret", JsonPrimitive(clientSecret))
          }.toString()
          post("$AUTH_BASE/oauth/revoke", body, clientId, token)
        }
      }
      TraktPrefs.clearTokens()
    }
  }

  private fun get(url: String, clientId: String, accessToken: String): HttpResult {
    val request = Request.Builder()
      .url(url)
      .header("Content-Type", "application/json")
      .header("User-Agent", USER_AGENT)
      .header("trakt-api-version", "2")
      .header("trakt-api-key", clientId)
      .header("Authorization", "Bearer $accessToken")
      .get()
      .build()
    client.newCall(request).execute().use { response ->
      return HttpResult(response.code, response.body.string())
    }
  }

  private fun post(
    url: String,
    body: String,
    clientId: String,
    accessToken: String? = null
  ): HttpResult {
    val builder = Request.Builder()
      .url(url)
      .header("Content-Type", "application/json")
      .header("User-Agent", USER_AGENT)
      .header("trakt-api-version", "2")
      .header("trakt-api-key", clientId)
      .post(body.toRequestBody(JSON_MEDIA_TYPE))
    if (!accessToken.isNullOrBlank()) {
      builder.header("Authorization", "Bearer $accessToken")
    }
    client.newCall(builder.build()).execute().use { response ->
      return HttpResult(response.code, response.body.string())
    }
  }
}
