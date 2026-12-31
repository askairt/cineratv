package io.github.askairt.cineratv.data.network

import io.github.askairt.cineratv.model.AddonCatalogDef
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.model.AddonManifest
import io.github.askairt.cineratv.model.CINEMETA_BASE_URL
import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.SubtitleTrack
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

class StremioProtocolClient(
  private val okHttpClient: OkHttpClient = defaultClient(),
  private val stremioAddonsCatalogUrl: String = STREMIO_ADDONS_CATALOG_URL
) {

  suspend fun fetchManifest(rawUrl: String): Result<AddonManifest> = withContext(Dispatchers.IO) {
    runCatching {
      val normalizedManifestUrl = normalizeManifestUrl(rawUrl)
      val baseUrl = normalizedManifestUrl.removeSuffix("/manifest.json").trimEnd('/')
      val jsonText = executeGet(normalizedManifestUrl)
      val obj = JSONObject(jsonText)

      val id = obj.optString("id").ifBlank { baseUrl }
      val name = obj.optString("name").ifBlank { "Custom Addon" }
      val version = obj.optString("version", "1.0.0")
      val description = obj.optString("description", "")
      val logo = obj.optString("logo").takeIf { it.isNotBlank() }

      val types = parseStringList(obj.optJSONArray("types"))
      val resources = parseResources(obj.optJSONArray("resources"))
      val catalogs = parseCatalogDefs(obj.optJSONArray("catalogs"))

      AddonManifest(
        id = id,
        name = name,
        version = version,
        description = description,
        manifestUrl = normalizedManifestUrl,
        baseUrl = baseUrl,
        logoUrl = logo,
        types = types,
        resources = resources,
        catalogs = catalogs
      )
    }
  }

  suspend fun fetchCatalog(
    baseUrl: String = CINEMETA_BASE_URL,
    type: MediaType,
    catalogId: String = "top",
    searchQuery: String? = null,
    genre: String? = null,
    skip: Int? = null
  ): Result<List<MediaItem>> = fetchCatalogByType(
    baseUrl = baseUrl,
    typeApiValue = type.apiValue,
    catalogId = catalogId,
    searchQuery = searchQuery,
    genre = genre,
    skip = skip
  )

  suspend fun fetchCatalogByType(
    baseUrl: String = CINEMETA_BASE_URL,
    typeApiValue: String,
    catalogId: String = "top",
    searchQuery: String? = null,
    genre: String? = null,
    skip: Int? = null
  ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanBase = baseUrl.trimEnd('/')
      val extras = buildList {
        when {
          !searchQuery.isNullOrBlank() ->
            add("search=${URLEncoder.encode(searchQuery.trim(), "UTF-8").replace("+", "%20")}")
          !genre.isNullOrBlank() ->
            add("genre=${URLEncoder.encode(genre.trim(), "UTF-8").replace("+", "%20")}")
        }
        if (skip != null && skip > 0) add("skip=$skip")
      }
      val extraSegment = if (extras.isEmpty()) "" else "/" + extras.joinToString("&")
      val url = "$cleanBase/catalog/$typeApiValue/$catalogId$extraSegment.json"
      val jsonText = executeGet(url)
      val root = JSONObject(jsonText)
      val metas = root.optJSONArray("metas") ?: JSONArray()
      val items = mutableListOf<MediaItem>()
      // Addons such as K-Drama Crush repeat the same meta id inside one catalog
      // page; the Home LazyRow keys items by id, so duplicates crash composition.
      val seenIds = HashSet<String>()
      for (i in 0 until metas.length()) {
        val m = metas.optJSONObject(i) ?: continue
        val itemId = m.optString("id")
        val title = m.optString("name")
        if (itemId.isBlank() || title.isBlank()) continue
        if (!seenIds.add(itemId)) continue
        items.add(
          MediaItem(
            id = itemId,
            type = MediaType.fromApi(m.optString("type", typeApiValue)),
            title = title,
            posterUrl = m.optString("poster").takeIf { it.isNotBlank() },
            backdropUrl = m.optString("background").takeIf { it.isNotBlank() }
              ?: m.optString("poster").takeIf { it.isNotBlank() },
            releaseInfo = m.optString("releaseInfo", m.optString("year", "")),
            imdbRating = m.optString("imdbRating", ""),
            description = m.optString("description", ""),
            genres = parseStringList(m.optJSONArray("genres")),
            country = parseCountry(m),
            sourceAddonBaseUrl = cleanBase
          )
        )
      }
      items
    }
  }

  suspend fun fetchMetaDetail(
    baseUrl: String = CINEMETA_BASE_URL,
    type: MediaType,
    id: String
  ): Result<MediaDetail> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanBase = baseUrl.trimEnd('/')
      val encodedId = URLEncoder.encode(id, "UTF-8").replace("+", "%20").replace("%3A", ":")
      val url = "$cleanBase/meta/${type.apiValue}/$encodedId.json"
      val jsonText = executeGet(url)
      val root = JSONObject(jsonText)
      val meta = root.optJSONObject("meta")
        ?: throw IOException("Metadata payload missing for $id")

      val episodes = parseEpisodes(meta.optJSONArray("videos"))
      val trailerYoutubeId = parseTrailerYoutubeId(meta)
      val castMembers = parseCastMembers(meta)

      MediaDetail(
        id = meta.optString("id", id),
        type = MediaType.fromApi(meta.optString("type", type.apiValue)),
        title = meta.optString("name", "Untitled"),
        posterUrl = meta.optString("poster").takeIf { it.isNotBlank() },
        backdropUrl = meta.optString("background").takeIf { it.isNotBlank() }
          ?: meta.optString("poster").takeIf { it.isNotBlank() },
        logoUrl = meta.optString("logo").takeIf { it.isNotBlank() },
        description = meta.optString("description", ""),
        releaseInfo = meta.optString("releaseInfo", meta.optString("year", "")),
        imdbRating = meta.optString("imdbRating", ""),
        runtime = meta.optString("runtime", ""),
        genres = parseStringList(meta.optJSONArray("genres")),
        directors = parseFlexibleStringList(meta, "director"),
        producers = (parseFlexibleStringList(meta, "producer") + parseFlexibleStringList(meta, "producers"))
          .distinctBy { it.lowercase() },
        cast = castMembers.map { it.name }.ifEmpty { parseFlexibleStringList(meta, "cast") },
        castMembers = castMembers,
        episodes = episodes,
        trailerYoutubeId = trailerYoutubeId
      )
    }
  }

  suspend fun fetchStreams(
    baseUrl: String,
    addonName: String,
    type: MediaType,
    mediaOrEpisodeId: String
  ): Result<List<StreamSource>> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanBase = baseUrl.trimEnd('/')
      val encodedId = URLEncoder.encode(mediaOrEpisodeId, "UTF-8").replace("%3A", ":")
      val url = "$cleanBase/stream/${type.apiValue}/$encodedId.json"
      val jsonText = executeGet(url)
      val root = JSONObject(jsonText)
      val arr = root.optJSONArray("streams") ?: JSONArray()
      val results = mutableListOf<StreamSource>()

      for (i in 0 until arr.length()) {
        val s = arr.optJSONObject(i) ?: continue
        val directUrl = s.optString("url").takeIf { it.isNotBlank() }
        val infoHash = s.optString("infoHash").takeIf { it.isNotBlank() }
        // Guide addons (WatchHub) answer with deep links instead of files.
        val androidTvUrl = s.optString("androidTvUrl").takeIf { it.isNotBlank() }
        val androidUrl = s.optString("androidUrl").takeIf { it.isNotBlank() }
        val externalUrl = s.optString("externalUrl").takeIf { it.isNotBlank() }
        val fileIdx = if (s.has("fileIdx") && !s.isNull("fileIdx")) s.optInt("fileIdx") else null
        val sources = parseStringList(s.optJSONArray("sources"))
        val rawTitle = s.optString("title").ifBlank { s.optString("description") }
        val rawName = s.optString("name").ifBlank { addonName }

        val kind = when {
          directUrl != null && directUrl.startsWith("magnet:", ignoreCase = true) ->
            StreamKind.MAGNET_OR_TORRENT
          infoHash != null -> StreamKind.MAGNET_OR_TORRENT
          directUrl != null -> StreamKind.DIRECT_HTTP
          externalUrl != null -> StreamKind.EXTERNAL_LINK
          else -> continue
        }

        val magnet = when {
          directUrl != null && directUrl.startsWith("magnet:", ignoreCase = true) -> directUrl
          infoHash != null -> buildMagnetUri(infoHash, rawTitle.ifBlank { mediaOrEpisodeId }, sources)
          else -> null
        }

        val displayTitle = rawName.trim().replace(Regex("\\s*\\n+\\s*"), " • ")
        val parsedMeta = parseStreamMetadata(rawTitle)
        val displayDesc = parsedMeta.cleanDescription.ifBlank {
          rawTitle.trim().ifBlank {
            when (kind) {
              StreamKind.MAGNET_OR_TORRENT -> "Magnet / BitTorrent Stream"
              StreamKind.EXTERNAL_LINK -> "Watch on ${rawName.trim().ifBlank { "a streaming service" }}"
              StreamKind.DIRECT_HTTP -> "Direct Stream"
            }
          }
        }

        results.add(
          StreamSource(
            id = "${addonName}_${i}_${infoHash ?: (directUrl ?: externalUrl).hashCode()}",
            title = displayTitle,
            description = displayDesc,
            addonName = addonName,
            kind = kind,
            url = if (kind == StreamKind.DIRECT_HTTP) directUrl else null,
            infoHash = infoHash,
            fileIdx = fileIdx,
            magnetUri = magnet,
            qualityBadge = extractQualityBadge("$displayTitle $rawTitle"),
            sources = sources,
            seeders = parsedMeta.seeders,
            fileSize = parsedMeta.fileSize,
            audioLanguages = parsedMeta.audioLanguages,
            indexer = parsedMeta.indexer,
            // Prefer the TV deep link: a guide addon's androidUrl is usually a
            // plain web page, while androidTvUrl addresses the installed TV app.
            externalUrl = if (kind == StreamKind.EXTERNAL_LINK) {
              externalLinkTarget(androidTvUrl, androidUrl, externalUrl)
            } else {
              null
            },
            externalService = if (kind == StreamKind.EXTERNAL_LINK) rawName.trim() else null
          )
        )
      }
      results
    }
  }

  suspend fun fetchSubtitles(
    baseUrl: String,
    sourceName: String,
    type: MediaType,
    mediaOrEpisodeId: String
  ): Result<List<SubtitleTrack>> = withContext(Dispatchers.IO) {
    runCatching {
      val cleanBase = baseUrl.trimEnd('/')
      val encodedId = URLEncoder.encode(mediaOrEpisodeId, "UTF-8").replace("%3A", ":")
      val url = "$cleanBase/subtitles/${type.apiValue}/$encodedId.json"
      val jsonText = executeGet(url)
      val root = JSONObject(jsonText)
      val arr = root.optJSONArray("subtitles") ?: JSONArray()
      val tracks = mutableListOf<SubtitleTrack>()

      for (i in 0 until arr.length()) {
        val s = arr.optJSONObject(i) ?: continue
        val subUrl = s.optString("url").takeIf { it.isNotBlank() } ?: continue
        val langCode = s.optString("lang", "und").trim().lowercase()
        val displayLang = resolveLanguageDisplayName(langCode)
        val rawLabel = s.optString("label").takeIf { it.isNotBlank() }
        val id = s.optString("id").ifBlank { "${sourceName}_${i}_${subUrl.hashCode()}" }

        tracks.add(
          SubtitleTrack(
            id = id,
            url = subUrl,
            langCode = langCode,
            displayLanguage = displayLang,
            label = rawLabel ?: "$displayLang ($sourceName)",
            sourceName = sourceName
          )
        )
      }
      tracks
    }
  }

  suspend fun fetchAddonCollectionFromUrl(collectionUrl: String): Result<List<AddonDirectoryItem>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val clean = collectionUrl.trim().let {
          if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
        }
        val jsonText = executeGet(clean)
        parseAddonCollectionJson(jsonText).getOrThrow()
      }
    }

  /**
   * Parses a user-supplied JSON addon collection in any of three open formats:
   * 1) Object template: { "name": "...", "addons": [ { "name": "...", "manifestUrl": "https://..." } ] }
   * 2) Stremio collection array: [ { "transportUrl": "https://.../manifest.json", "manifest": { ... } } ]
   * 3) Plain URL array: [ "https://.../manifest.json", ... ]
   */
  fun parseAddonCollectionJson(rawJson: String): Result<List<AddonDirectoryItem>> = runCatching {
    val trimmed = rawJson.trim()
    if (trimmed.isBlank()) throw IOException("JSON input is empty.")

    val items = mutableListOf<AddonDirectoryItem>()
    var collectionLabel = "Imported JSON"

    val jsonArray: JSONArray = if (trimmed.startsWith("[")) {
      JSONArray(trimmed)
    } else {
      val root = JSONObject(trimmed)
      collectionLabel = root.optString("name", collectionLabel).ifBlank { "Imported JSON" }
      root.optJSONArray("addons")
        ?: root.optJSONArray("plugins")
        ?: root.optJSONArray("items")
        ?: throw IOException("Expected an 'addons' array or top-level JSON array.")
    }

    for (i in 0 until jsonArray.length()) {
      val entry = jsonArray.opt(i) ?: continue
      when (entry) {
        is String -> {
          val url = entry.trim()
          if (url.isNotBlank()) {
            val normalized = normalizeManifestUrl(url)
            items.add(
              AddonDirectoryItem(
                name = normalized.removePrefix("https://").removePrefix("http://").substringBefore("/"),
                manifestUrl = normalized,
                description = "Manifest from $collectionLabel",
                category = collectionLabel
              )
            )
          }
        }
        is JSONObject -> {
          val rawUrl = entry.optString("manifestUrl")
            .ifBlank { entry.optString("transportUrl") }
            .ifBlank { entry.optString("url") }
          if (rawUrl.isBlank()) continue
          val normalized = normalizeManifestUrl(rawUrl)
          val nestedManifest = entry.optJSONObject("manifest")
          val name = entry.optString("name")
            .ifBlank { nestedManifest?.optString("name").orEmpty() }
            .ifBlank { normalized.removePrefix("https://").removePrefix("http://").substringBefore("/") }
          val desc = entry.optString("description")
            .ifBlank { nestedManifest?.optString("description").orEmpty() }
          val types = parseStringList(entry.optJSONArray("types") ?: nestedManifest?.optJSONArray("types"))
          val category = entry.optString("category").ifBlank { collectionLabel }

          items.add(
            AddonDirectoryItem(
              name = name,
              manifestUrl = normalized,
              description = desc,
              category = category,
              types = types
            )
          )
        }
      }
    }

    items.distinctBy { it.manifestUrl }
  }

  /**
   * Fetches the community addon catalogue published by stremio-addons.net.
   * The endpoint is a single static JSON document with every listed addon,
   * so the whole library is loaded once and filtered locally.
   */
  suspend fun fetchStremioAddonsCatalog(
    catalogUrl: String = stremioAddonsCatalogUrl
  ): Result<List<AddonDirectoryItem>> = withContext(Dispatchers.IO) {
    runCatching {
      parseStremioAddonsCatalog(executeGet(catalogUrl)).getOrThrow()
    }
  }

  /**
   * Parses the stremio-addons.net catalogue format:
   * `{ "addons": [ { "transportUrl": "https://.../manifest.json",
   * "manifest": { "id", "name", "description", "logo", "types", "resources" }, "transportName": "http" } ] }`
   *
   * Entries can also be plain strings or a top-level array, which keeps the
   * parser tolerant of older/newer catalogue snapshots. Only `http(s)`
   * transport URLs are accepted; an addon without a manifest URL is skipped.
   */
  fun parseStremioAddonsCatalog(rawJson: String): Result<List<AddonDirectoryItem>> = runCatching {
    val trimmed = rawJson.trim()
    if (trimmed.isBlank()) throw IOException("Addon catalogue is empty.")

    val addonsArray: JSONArray = if (trimmed.startsWith("[")) {
      JSONArray(trimmed)
    } else {
      val root = JSONObject(trimmed)
      root.optJSONArray("addons")
        ?: root.optJSONArray("items")
        ?: throw IOException("Expected an 'addons' array in the catalogue.")
    }

    val items = mutableListOf<AddonDirectoryItem>()
    for (i in 0 until addonsArray.length()) {
      val entry = addonsArray.opt(i) ?: continue
      val manifest: JSONObject?
      val rawUrl: String
      when (entry) {
        is String -> {
          manifest = null
          rawUrl = entry.trim()
        }
        is JSONObject -> {
          manifest = entry.optJSONObject("manifest")
          rawUrl = entry.optString("transportUrl")
            .ifBlank { entry.optString("manifestUrl") }
            .ifBlank { entry.optString("url") }
            .trim()
        }
        else -> continue
      }
      if (!rawUrl.startsWith("http://", ignoreCase = true) &&
        !rawUrl.startsWith("https://", ignoreCase = true)
      ) {
        continue
      }
      val manifestUrl = normalizeManifestUrl(rawUrl)
      val types = parseStringList(manifest?.optJSONArray("types"))
      val resources = parseResources(manifest?.optJSONArray("resources"))
      val name = manifest?.optString("name")?.trim().orEmpty()
        .ifBlank { manifestUrl.removePrefix("https://").removePrefix("http://").substringBefore("/") }
      val description = manifest?.optString("description")?.trim().orEmpty()
      val logo = manifest?.optString("logo")?.trim()?.takeIf { it.isNotBlank() }
      items.add(
        AddonDirectoryItem(
          name = name,
          manifestUrl = manifestUrl,
          description = description.ifBlank { "Community addon listed on stremio-addons.net." },
          category = stremioAddonCategory(resources),
          types = types,
          logoUrl = logo
        )
      )
    }

    items
      .filter { it.name.isNotBlank() && it.manifestUrl.isNotBlank() }
      .distinctBy { it.manifestUrl }
  }

  /** Category bucket for a catalogue entry, based on the resources it serves. */
  private fun stremioAddonCategory(resources: List<String>): String = when {
    resources.any { it.equals("stream", ignoreCase = true) } -> "Streams"
    resources.any { it.equals("subtitles", ignoreCase = true) } -> "Subtitles"
    resources.any { it.equals("catalog", ignoreCase = true) } -> "Catalogs"
    resources.any { it.equals("meta", ignoreCase = true) } -> "Metadata"
    else -> "Other"
  }

  private fun resolveLanguageDisplayName(code: String): String {
    val mapped = when (code.lowercase()) {
      "eng", "en" -> "English"
      "ind", "id" -> "Indonesian"
      "msa", "may", "ms" -> "Malay"
      "spa", "es" -> "Spanish"
      "fra", "fre", "fr" -> "French"
      "deu", "ger", "de" -> "German"
      "ita", "it" -> "Italian"
      "por", "pt", "pob" -> "Portuguese"
      "jpn", "ja" -> "Japanese"
      "kor", "ko" -> "Korean"
      "zho", "chi", "zh" -> "Chinese"
      "ara", "ar" -> "Arabic"
      "rus", "ru" -> "Russian"
      "nld", "dut", "nl" -> "Dutch"
      "tur", "tr" -> "Turkish"
      "vie", "vi" -> "Vietnamese"
      "tha", "th" -> "Thai"
      "pol", "pl" -> "Polish"
      "hin", "hi" -> "Hindi"
      "srp", "sr" -> "Serbian"
      "hrv", "hr" -> "Croatian"
      "rum", "ron", "ro" -> "Romanian"
      "ell", "gre", "el" -> "Greek"
      "heb", "he" -> "Hebrew"
      "swe", "sv" -> "Swedish"
      "nor", "no" -> "Norwegian"
      "dan", "da" -> "Danish"
      "fin", "fi" -> "Finnish"
      "ces", "cze", "cs" -> "Czech"
      "hun", "hu" -> "Hungarian"
      "ukr", "uk" -> "Ukrainian"
      "fil", "tgl", "tl" -> "Filipino"
      else -> null
    }
    if (mapped != null) return mapped
    return try {
      val name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH)
      if (name.isNotBlank() && !name.equals(code, ignoreCase = true)) {
        name.replaceFirstChar { it.uppercase() }
      } else {
        code.uppercase()
      }
    } catch (_: Throwable) {
      code.uppercase()
    }
  }

  private fun executeGet(url: String): String {
    val request = Request.Builder()
      .url(url)
      .header("User-Agent", "CineraTV/1.0 (Android TV)")
      .header("Accept", "application/json")
      .get()
      .build()
    okHttpClient.newCall(request).execute().use { response ->
      if (!response.isSuccessful) {
        throw IOException("HTTP ${response.code} from $url")
      }
      val body = response.body.string()
    if (body.isBlank()) throw IOException("Empty response body")
    return body
    }
  }

  private fun normalizeManifestUrl(raw: String): String {
    var trimmed = raw.trim()
    if (trimmed.startsWith("stremio://", ignoreCase = true)) {
      trimmed = "https://" + trimmed.removePrefix("stremio://")
    }
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
      !trimmed.startsWith("https://", ignoreCase = true)
    ) {
      trimmed = "https://$trimmed"
    }
    return if (trimmed.endsWith("/manifest.json", ignoreCase = true)) {
      trimmed
    } else {
      trimmed.trimEnd('/') + "/manifest.json"
    }
  }

  /**
   * Cinemeta exposes trailers as `trailers: [{ source, type }]` (preferring
   * `type == "Trailer"`), with `trailerStreams: [{ ytId }]` as an older fallback.
   */
  internal fun parseTrailerYoutubeId(meta: JSONObject): String? {
    val trailers = meta.optJSONArray("trailers")
    if (trailers != null) {
      val candidates = (0 until trailers.length()).mapNotNull { trailers.optJSONObject(it) }
      val preferred = candidates.firstOrNull {
        it.optString("type").equals("Trailer", ignoreCase = true)
      } ?: candidates.firstOrNull()
      preferred?.optString("source")?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
    }
    val trailerStreams = meta.optJSONArray("trailerStreams")
    if (trailerStreams != null) {
      for (i in 0 until trailerStreams.length()) {
        val stream = trailerStreams.optJSONObject(i) ?: continue
        stream.optString("ytId").trim().takeIf { it.isNotBlank() }?.let { return it }
      }
    }
    return null
  }

  /**
   * Cast credits in every shape the metadata ecosystem uses:
   * - Cinemeta: `cast: ["Name", ...]` (names only, monogram fallback)
   * - TMDB-backed addons: `cast` / `castDetails` / `credits.cast` arrays of
   *   `{ name, character, profile_path | photo | image }`
   *
   * Later sources only fill gaps, so the first credit for a name wins.
   */
  internal fun parseCastMembers(meta: JSONObject): List<CastMember> {
    val byName = LinkedHashMap<String, CastMember>()

    fun addFromArray(array: JSONArray?) {
      if (array == null) return
      for (i in 0 until array.length()) {
        when (val item = array.opt(i)) {
          is JSONObject -> {
            val name = item.optString("name")
              .ifBlank { item.optString("actor") }
              .ifBlank { item.optString("title") }
              .trim()
            if (name.isBlank()) continue
            val character = item.optString("character")
              .ifBlank { item.optString("role") }
              .ifBlank { item.optString("characterName") }
              .trim()
              .takeIf { it.isNotBlank() }
            val photo = firstNonBlank(
              item.optString("photo"),
              item.optString("photoUrl"),
              item.optString("image"),
              item.optString("profilePath"),
              item.optString("profile_path"),
              item.optString("avatar")
            )
            byName.putIfAbsent(name, CastMember(name, character, normalizePortraitUrl(photo)))
          }
          is String -> {
            val name = item.trim()
            if (name.isNotBlank()) byName.putIfAbsent(name, CastMember(name))
          }
        }
      }
    }

    addFromArray(meta.optJSONArray("castDetails"))
    meta.optJSONObject("castDetails")?.let { addFromArray(it.optJSONArray("cast")) }
    addFromArray(meta.optJSONArray("cast"))
    meta.optJSONObject("credits")?.let { addFromArray(it.optJSONArray("cast")) }
    addFromArray(meta.optJSONArray("actors"))
    return byName.values.toList()
  }

  private fun firstNonBlank(vararg values: String?): String? =
    values.firstOrNull { !it.isNullOrBlank() }

  /**
   * Portrait URLs arrive as absolute links, protocol-relative links or TMDB
   * `profile_path` fragments such as `/abc.jpg`; the fragment is expanded
   * against TMDB's w185 bucket so the Detail portrait grid can load it directly.
   */
  internal fun normalizePortraitUrl(raw: String?): String? {
    val value = raw?.trim().orEmpty()
    if (value.isBlank()) return null
    return when {
      value.startsWith("https://", ignoreCase = true) ||
        value.startsWith("http://", ignoreCase = true) -> value
      value.startsWith("//") -> "https:$value"
      value.startsWith("/") -> "https://image.tmdb.org/t/p/w185$value"
      else -> null
    }
  }

  /**
   * Production countries from a meta object. Cinemeta sends a comma-separated
   * string ("South Korea, United States"); some addons send an array.
   */
  private fun parseCountry(meta: JSONObject): String {
    val arr = meta.optJSONArray("country")
    if (arr != null) return parseStringList(arr).joinToString(", ")
    return meta.optString("country", "").trim()
  }

  private fun parseStringList(array: JSONArray?): List<String> {
    if (array == null) return emptyList()
    val list = mutableListOf<String>()
    for (i in 0 until array.length()) {
      val v = array.optString(i)
      if (v.isNotBlank()) list.add(v)
    }
    return list
  }

  private fun parseFlexibleStringList(obj: JSONObject, key: String): List<String> {
    val arr = obj.optJSONArray(key)
    if (arr != null) return parseStringList(arr)
    val single = obj.optString(key)
    return if (single.isNotBlank()) {
      single.split(",").map { it.trim() }.filter { it.isNotBlank() }
    } else {
      emptyList()
    }
  }

  private fun parseResources(array: JSONArray?): List<String> {
    if (array == null) return emptyList()
    val out = mutableListOf<String>()
    for (i in 0 until array.length()) {
      val item = array.opt(i)
      when (item) {
        is String -> if (item.isNotBlank()) out.add(item)
        is JSONObject -> {
          val name = item.optString("name")
          if (name.isNotBlank()) out.add(name)
        }
      }
    }
    return out.distinct()
  }

  private fun parseCatalogDefs(array: JSONArray?): List<AddonCatalogDef> {
    if (array == null) return emptyList()
    val out = mutableListOf<AddonCatalogDef>()
    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      val type = obj.optString("type")
      val id = obj.optString("id")
      val name = obj.optString("name", id)
      val extraArr = obj.optJSONArray("extra")
      var hasRequiredExtra = false
      if (extraArr != null) {
        for (j in 0 until extraArr.length()) {
          val extraObj = extraArr.optJSONObject(j) ?: continue
          if (extraObj.optBoolean("isRequired", false)) {
            hasRequiredExtra = true
            break
          }
        }
      }
      if (type.isNotBlank() && id.isNotBlank()) {
        out.add(
          AddonCatalogDef(
            type = type,
            id = id,
            name = name,
            hasRequiredExtra = hasRequiredExtra
          )
        )
      }
    }
    return out
  }

  private fun parseEpisodes(array: JSONArray?): List<EpisodeItem> {
    if (array == null) return emptyList()
    val out = mutableListOf<EpisodeItem>()
    for (i in 0 until array.length()) {
      val v = array.optJSONObject(i) ?: continue
      val epId = v.optString("id")
      val season = v.optInt("season", 1)
      val episode = v.optInt("episode", v.optInt("number", i + 1))
      val title = v.optString("title", v.optString("name", "Episode $episode"))
      val released = v.optString("released", "").take(10)
      val overview = v.optString("overview", v.optString("description", ""))
      val thumb = v.optString("thumbnail").takeIf { it.isNotBlank() }
      if (epId.isNotBlank() && season >= 0) {
        out.add(
          EpisodeItem(
            id = epId,
            season = season,
            episode = episode,
            title = title,
            released = released,
            overview = overview,
            thumbnailUrl = thumb
          )
        )
      }
    }
    return out.sortedWith(compareBy<EpisodeItem> { it.season }.thenBy { it.episode })
  }

  companion object {
    /** Public JSON feed behind https://stremio-addons.net/ (all listed addons). */
    const val STREMIO_ADDONS_CATALOG_URL =
      "https://stremio-addons.net/api/addon_catalog/all/stremio-addons.net.json"

    /** Human-facing directory page for the same catalogue. */
    const val STREMIO_ADDONS_SITE_URL = "https://stremio-addons.net/"

    fun defaultClient(): OkHttpClient = TlsSupport.applyTo(
      OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
    ).build()

    /**
     * Chooses the target for a guide link. `androidTvUrl` is the intent: URI that
     * reaches the installed TV app; `androidUrl` and `externalUrl` are ordinary
     * web pages used as fallbacks when no TV build exists.
     */
    internal fun externalLinkTarget(
      androidTvUrl: String?,
      androidUrl: String?,
      externalUrl: String?
    ): String? = androidTvUrl ?: androidUrl ?: externalUrl

    fun buildMagnetUri(infoHash: String, displayName: String, sources: List<String> = emptyList()): String {
      val cleanHash = infoHash.trim().lowercase()
      val encodedName = URLEncoder.encode(displayName.take(80), "UTF-8")
      val trackers = mutableListOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://explodie.org:6969/announce",
        "udp://exodus.desync.com:6969/announce"
      )
      sources.forEach { src ->
        if (src.startsWith("tracker:")) {
          val trackerUrl = src.removePrefix("tracker:")
          if (trackerUrl.isNotBlank() && !trackers.contains(trackerUrl)) {
            trackers.add(trackerUrl)
          }
        }
      }
      val trackerParams = trackers.joinToString("") {
        "&tr=${URLEncoder.encode(it, "UTF-8")}"
      }
      return "magnet:?xt=urn:btih:$cleanHash&dn=$encodedName$trackerParams"
    }

    private data class ParsedStreamMetadata(
      val cleanDescription: String,
      val seeders: Int?,
      val fileSize: String?,
      val audioLanguages: List<String>,
      val indexer: String?
    )

    private val SEEDERS_REGEX = Regex("""👤\s*(\d+)|(?i)\b(?:seeds?|seeders?)\s*:?\s*(\d+)""")
    private val SIZE_REGEX = Regex("""💾\s*([\d.,]+\s*(?:TB|GB|MB|KB|GiB|MiB))|\b([\d.,]+\s*(?:TB|GB|MB|GiB|MiB))\b""", RegexOption.IGNORE_CASE)
    private val INDEXER_REGEX = Regex("""⚙️?\s*([^\n\r]+)""")

    private val FLAG_TO_LANG = mapOf(
      "ID" to "ID", "JP" to "JP", "GB" to "EN", "US" to "EN", "AU" to "EN",
      "KR" to "KO", "CN" to "ZH", "TW" to "ZH", "HK" to "ZH",
      "ES" to "ES", "MX" to "ES", "FR" to "FR", "DE" to "DE",
      "IT" to "IT", "RU" to "RU", "PT" to "PT", "BR" to "PT",
      "TH" to "TH", "VN" to "VI", "IN" to "HI", "SA" to "AR",
      "NL" to "NL", "PL" to "PL", "TR" to "TR", "MY" to "MS",
      "PH" to "TL", "SE" to "SV", "NO" to "NO", "DK" to "DA",
      "FI" to "FI", "GR" to "EL", "UA" to "UK", "HU" to "HU",
      "CZ" to "CS", "RO" to "RO", "IL" to "HE"
    )

    private fun parseStreamMetadata(rawTitle: String): ParsedStreamMetadata {
      if (rawTitle.isBlank()) {
        return ParsedStreamMetadata("", null, null, emptyList(), null)
      }

      val seeders = SEEDERS_REGEX.find(rawTitle)?.let { m ->
        (m.groupValues[1].ifBlank { m.groupValues[2] }).toIntOrNull()
      }

      val fileSize = SIZE_REGEX.find(rawTitle)?.let { m ->
        (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
      }

      val indexer = INDEXER_REGEX.find(rawTitle)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }

      val langs = linkedSetOf<String>()
      // Extract regional-indicator flag emojis (U+1F1E6..U+1F1FF pairs)
      val codePoints = rawTitle.codePoints().toArray()
      var i = 0
      while (i < codePoints.size - 1) {
        val c1 = codePoints[i]
        val c2 = codePoints[i + 1]
        if (c1 in 0x1F1E6..0x1F1FF && c2 in 0x1F1E6..0x1F1FF) {
          val country = "${('A'.code + (c1 - 0x1F1E6)).toChar()}${('A'.code + (c2 - 0x1F1E6)).toChar()}"
          val lang = FLAG_TO_LANG[country] ?: country
          langs.add(lang)
          i += 2
          continue
        }
        i++
      }

      // Also check common text audio tags when flags aren't present or as extra info
      val upper = rawTitle.uppercase()
      if (upper.contains("DUAL AUDIO") || upper.contains("DUAL-AUDIO")) langs.add("Dual Audio")
      if (upper.contains("MULTI-AUDIO") || upper.contains("MULTI AUDIO")) langs.add("Multi")
      if (langs.isEmpty()) {
        if (Regex("""\b(IND|INDONESIAN|INDO)\b""").containsMatchIn(upper)) langs.add("ID")
        if (Regex("""\b(JPN|JAPANESE|JAP)\b""").containsMatchIn(upper)) langs.add("JP")
        if (Regex("""\b(ENG|ENGLISH)\b""").containsMatchIn(upper)) langs.add("EN")
      }

      // Keep release/filename lines, stripping the stats line (👤/💾/⚙️) and pure-flag line
      val keptLines = rawTitle.lines().map { it.trim() }.filter { line ->
        if (line.isBlank()) return@filter false
        val isStatsLine = line.contains("👤") || line.contains("💾") || line.contains("⚙")
        val strippedFlags = line.replace(Regex("""[\uD83C][\uDDE6-\uDDFF]|[/\s,•|]+"""), "")
        val isFlagOnlyLine = strippedFlags.isEmpty()
        !isStatsLine && !isFlagOnlyLine
      }

      val cleanDesc = keptLines.joinToString("\n").ifBlank { rawTitle.trim() }
      return ParsedStreamMetadata(
        cleanDescription = cleanDesc,
        seeders = seeders,
        fileSize = fileSize,
        audioLanguages = langs.toList(),
        indexer = indexer
      )
    }

    fun extractQualityBadge(text: String): String {
      val upper = text.uppercase()
      return when {
        upper.contains("2160P") || upper.contains("4K") || upper.contains("UHD") -> "4K"
        upper.contains("1080P") -> "1080p"
        upper.contains("720P") -> "720p"
        upper.contains("480P") -> "480p"
        upper.contains("HLS") || upper.contains("M3U8") -> "HLS"
        else -> "HD"
      }
    }
  }
}
