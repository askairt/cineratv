package io.github.askairt.cineratv.data.repository

import io.github.askairt.cineratv.data.local.AddonDao
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryDao
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamDao
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryDao
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.network.OpenCinemaCatalog
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.model.AddonManifest
import io.github.askairt.cineratv.model.CINEMETA_BASE_URL
import io.github.askairt.cineratv.model.CatalogShelf
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.OPENSUBTITLES_V3_BASE_URL
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.SubtitleTrack
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CineraRepository(
  private val protocolClient: StremioProtocolClient,
  private val libraryDao: LibraryDao,
  private val historyDao: WatchHistoryDao,
  private val addonDao: AddonDao,
  private val recentStreamDao: RecentStreamDao
) {

  val libraryItems: Flow<List<MediaItem>> = libraryDao.observeLibrary().map { list ->
    list.map {
      MediaItem(
        id = it.id,
        type = MediaType.fromApi(it.type),
        title = it.title,
        posterUrl = it.posterUrl,
        backdropUrl = it.backdropUrl,
        releaseInfo = it.releaseInfo,
        imdbRating = it.imdbRating,
        description = it.description,
        isOpenCinema = it.isOpenCinema
      )
    }
  }

  val continueWatching: Flow<List<WatchHistoryEntity>> = historyDao.observeContinueWatching()
  val installedAddons: Flow<List<InstalledAddonEntity>> = addonDao.observeAddons()
  val recentStreams: Flow<List<RecentStreamEntity>> = recentStreamDao.observeRecentStreams()

  fun observeIsInLibrary(id: String): Flow<Boolean> = libraryDao.observeIsInLibrary(id)

  suspend fun toggleLibrary(item: MediaItem, currentlyInLibrary: Boolean) {
    if (currentlyInLibrary) {
      libraryDao.deleteById(item.id)
    } else {
      libraryDao.upsert(
        LibraryItemEntity(
          id = item.id,
          type = item.type.apiValue,
          title = item.title,
          posterUrl = item.posterUrl,
          backdropUrl = item.backdropUrl,
          releaseInfo = item.releaseInfo,
          imdbRating = item.imdbRating,
          description = item.description,
          isOpenCinema = item.isOpenCinema
        )
      )
    }
  }

  suspend fun toggleLibrary(detail: MediaDetail, currentlyInLibrary: Boolean) {
    toggleLibrary(
      MediaItem(
        id = detail.id,
        type = detail.type,
        title = detail.title,
        posterUrl = detail.posterUrl,
        backdropUrl = detail.backdropUrl,
        releaseInfo = detail.releaseInfo,
        imdbRating = detail.imdbRating,
        description = detail.description,
        genres = detail.genres,
        isOpenCinema = detail.isOpenCinema
      ),
      currentlyInLibrary
    )
  }

  suspend fun loadHomeShelves(): List<CatalogShelf> = coroutineScope {
    val openCinemaShelf = CatalogShelf(
      id = "open_cinema",
      title = "Open Cinema • Ready to Stream",
      subtitle = "Public Domain & Creative Commons HD Films",
      items = OpenCinemaCatalog.getMediaItems()
    )

    val popularMoviesDeferred = async {
      protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.MOVIE, "top").getOrDefault(emptyList())
    }
    val popularSeriesDeferred = async {
      protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.SERIES, "top").getOrDefault(emptyList())
    }
    val featuredMoviesDeferred = async {
      protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.MOVIE, "imdbRating").getOrDefault(emptyList())
    }
    val featuredSeriesDeferred = async {
      protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.SERIES, "imdbRating").getOrDefault(emptyList())
    }

    val shelves = mutableListOf<CatalogShelf>()
    val popularMovies = popularMoviesDeferred.await().take(24)
    val popularSeries = popularSeriesDeferred.await().take(24)
    val ratedMovies = featuredMoviesDeferred.await().take(24)
    val ratedSeries = featuredSeriesDeferred.await().take(24)

    if (popularMovies.isNotEmpty()) {
      shelves.add(CatalogShelf("popular_movies", "Popular Movies", "Trending on Cinemeta", popularMovies))
    }
    if (popularSeries.isNotEmpty()) {
      shelves.add(CatalogShelf("popular_series", "Popular TV Shows", "Trending series & episodes", popularSeries))
    }
    shelves.add(openCinemaShelf)
    if (ratedMovies.isNotEmpty()) {
      shelves.add(CatalogShelf("top_movies", "Top Rated Movies", "Highest IMDb ratings", ratedMovies))
    }
    if (ratedSeries.isNotEmpty()) {
      shelves.add(CatalogShelf("top_series", "Top Rated Series", "Critically acclaimed television", ratedSeries))
    }

    shelves
  }

  suspend fun discoverCatalog(
    type: MediaType,
    query: String = "",
    genre: String? = null
  ): Result<List<MediaItem>> {
    val cleanQuery = query.trim()
    val openMatches = if (type == MediaType.MOVIE && genre == null) {
      OpenCinemaCatalog.search(cleanQuery)
    } else {
      emptyList()
    }

    val remoteResult = protocolClient.fetchCatalog(
      baseUrl = CINEMETA_BASE_URL,
      type = type,
      catalogId = "top",
      searchQuery = cleanQuery.takeIf { it.isNotBlank() },
      genre = genre?.takeIf { it.isNotBlank() && it != "All" }
    )

    return remoteResult.map { remote ->
      if (cleanQuery.isNotBlank()) {
        (openMatches + remote).distinctBy { it.id }
      } else {
        remote
      }
    }.recoverCatching { err ->
      if (openMatches.isNotEmpty()) openMatches else throw err
    }
  }

  suspend fun loadDetail(type: MediaType, id: String): Result<MediaDetail> {
    OpenCinemaCatalog.getDetailById(id)?.let { return Result.success(it) }
    return protocolClient.fetchMetaDetail(CINEMETA_BASE_URL, type, id)
  }

  suspend fun queryAllStreams(
    type: MediaType,
    mediaOrEpisodeId: String
  ): Pair<List<StreamSource>, List<String>> = coroutineScope {
    val collected = mutableListOf<StreamSource>()
    val errors = mutableListOf<String>()

    // 1. Built-in legal Open Cinema streams
    val baseId = mediaOrEpisodeId.substringBefore(":")
    collected.addAll(OpenCinemaCatalog.getStreamsForId(baseId))

    // 2. Enabled user-installed Stremio-compatible stream addons
    val addons = addonDao.getEnabledAddons().filter { addon ->
      val resources = addon.resourcesCsv.split(",").map { it.trim().lowercase() }
      val types = addon.typesCsv.split(",").map { it.trim().lowercase() }
      val supportsStream = resources.isEmpty() || resources.contains("stream")
      val supportsType = types.isEmpty() || types.contains(type.apiValue)
      supportsStream && supportsType
    }

    val deferred = addons.map { addon ->
      async {
        addon.name to protocolClient.fetchStreams(
          baseUrl = addon.baseUrl,
          addonName = addon.name,
          type = type,
          mediaOrEpisodeId = mediaOrEpisodeId
        )
      }
    }

    deferred.awaitAll().forEach { (addonName, result) ->
      result.onSuccess { streams ->
        collected.addAll(streams)
      }.onFailure { err ->
        errors.add("$addonName: ${err.message ?: "Request failed"}")
      }
    }

    collected to errors
  }

  suspend fun fetchOnlineSubtitles(
    type: MediaType,
    mediaOrEpisodeId: String
  ): List<SubtitleTrack> = coroutineScope {
    if (mediaOrEpisodeId.isBlank() || mediaOrEpisodeId.startsWith("direct_") || mediaOrEpisodeId.startsWith("intent_")) {
      return@coroutineScope emptyList()
    }

    val providers = mutableListOf(
      "OpenSubtitles v3" to OPENSUBTITLES_V3_BASE_URL
    )

    val customSubAddons = addonDao.getEnabledAddons().filter { addon ->
      val resources = addon.resourcesCsv.split(",").map { it.trim().lowercase() }
      resources.contains("subtitles")
    }
    customSubAddons.forEach { addon ->
      providers.add(addon.name to addon.baseUrl)
    }

    val results = providers.map { (name, baseUrl) ->
      async {
        protocolClient.fetchSubtitles(
          baseUrl = baseUrl,
          sourceName = name,
          type = type,
          mediaOrEpisodeId = mediaOrEpisodeId
        ).getOrDefault(emptyList())
      }
    }.awaitAll().flatten()

    val priorityLangs = listOf("eng", "en", "ind", "id", "spa", "es", "fra", "fr", "deu", "de")
    results
      .distinctBy { it.url }
      .sortedWith(
        compareBy<SubtitleTrack> { track ->
          val idx = priorityLangs.indexOf(track.langCode.lowercase())
          if (idx >= 0) idx else 100
        }.thenBy { it.displayLanguage }
      )
  }

  suspend fun installAddon(manifestUrl: String): Result<AddonManifest> {
    val result = protocolClient.fetchManifest(manifestUrl)
    result.onSuccess { manifest ->
      addonDao.upsert(
        InstalledAddonEntity(
          id = manifest.id,
          manifestUrl = manifest.manifestUrl,
          baseUrl = manifest.baseUrl,
          name = manifest.name,
          description = manifest.description,
          version = manifest.version,
          logoUrl = manifest.logoUrl,
          resourcesCsv = manifest.resources.joinToString(","),
          typesCsv = manifest.types.joinToString(","),
          enabled = true
        )
      )
    }
    return result
  }

  suspend fun setAddonEnabled(id: String, enabled: Boolean) = addonDao.setEnabled(id, enabled)

  suspend fun removeAddon(id: String) = addonDao.deleteById(id)

  suspend fun seedDefaultTorrentioAddon() {
    val manifestUrl = "https://torrentio.strem.fun/language=indonesian,japanese|qualityfilter=1080p/manifest.json"
    val baseUrl = manifestUrl.removeSuffix("/manifest.json")
    addonDao.upsert(
      InstalledAddonEntity(
        id = "com.stremio.torrentio.addon",
        manifestUrl = manifestUrl,
        baseUrl = baseUrl,
        name = "Torrentio",
        description = "Torrent streams (Indonesian & Japanese priority, 1080p filter).",
        version = "0.0.15",
        logoUrl = "https://torrentio.strem.fun/images/logo_v1.png",
        resourcesCsv = "stream",
        typesCsv = "movie,series,anime,other",
        enabled = true
      )
    )
  }

  /**
   * Curated directory of strictly legal, open-protocol Stremio addons (no piracy sources).
   */
  fun getCuratedLegalAddonDirectory(): List<AddonDirectoryItem> = listOf(
    AddonDirectoryItem(
      name = "Torrentio (ID/JP • 1080p)",
      manifestUrl = "https://torrentio.strem.fun/language=indonesian,japanese|qualityfilter=1080p/manifest.json",
      description = "Torrent streams configured for Indonesian & Japanese languages with 1080p quality filter.",
      category = "Streams",
      types = listOf("movie", "series", "anime")
    ),
    AddonDirectoryItem(
      name = "Public Domain Movies",
      manifestUrl = "https://org-stremio-pubdomainmovies.strem.fun/manifest.json",
      description = "Classic public-domain films and open archive cinema streams.",
      category = "Official Legal",
      types = listOf("movie")
    ),
    AddonDirectoryItem(
      name = "WatchHub",
      manifestUrl = "https://watchhub.strem.io/manifest.json",
      description = "Official Stremio guide showing where titles are legally available to stream or rent.",
      category = "Official Legal",
      types = listOf("movie", "series")
    ),
    AddonDirectoryItem(
      name = "Anime Kitsu",
      manifestUrl = "https://anime-kitsu.strem.fun/manifest.json",
      description = "Open anime catalog and episode metadata powered by Kitsu.io.",
      category = "Legal Metadata",
      types = listOf("series", "movie")
    ),
    AddonDirectoryItem(
      name = "OpenSubtitles v3",
      manifestUrl = "https://opensubtitles-v3.strem.io/manifest.json",
      description = "Free multi-language online subtitle addon (already active by default in Cinera TV).",
      category = "Subtitles",
      types = listOf("movie", "series")
    )
  )

  fun getSampleCollectionJsonTemplate(): String = """
{
  "name": "My Cinera Addon Collection",
  "addons": [
    {
      "name": "Public Domain Movies",
      "description": "Classic public-domain films",
      "manifestUrl": "https://org-stremio-pubdomainmovies.strem.fun/manifest.json",
      "types": ["movie"]
    },
    {
      "name": "WatchHub",
      "description": "Official legal streaming & rental links",
      "manifestUrl": "https://watchhub.strem.io/manifest.json",
      "types": ["movie", "series"]
    },
    {
      "name": "Anime Kitsu",
      "description": "Anime catalog and metadata",
      "manifestUrl": "https://anime-kitsu.strem.fun/manifest.json",
      "types": ["series", "movie"]
    }
  ]
}
  """.trimIndent()

  suspend fun loadAddonCollectionFromUrl(url: String): Result<List<AddonDirectoryItem>> =
    protocolClient.fetchAddonCollectionFromUrl(url)

  fun parseAddonCollectionJson(rawJson: String): Result<List<AddonDirectoryItem>> =
    protocolClient.parseAddonCollectionJson(rawJson)

  fun exportInstalledAddonsJson(addons: List<InstalledAddonEntity>): String {
    val root = org.json.JSONObject()
    root.put("name", "Cinera TV Exported Addons")
    val arr = org.json.JSONArray()
    addons.forEach { addon ->
      val obj = org.json.JSONObject()
      obj.put("name", addon.name)
      obj.put("description", addon.description)
      obj.put("manifestUrl", addon.manifestUrl)
      val typesArr = org.json.JSONArray()
      addon.typesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach {
        typesArr.put(it)
      }
      obj.put("types", typesArr)
      arr.put(obj)
    }
    root.put("addons", arr)
    return root.toString(2)
  }

  suspend fun recordRecentStream(label: String, uri: String) {
    val cleanUri = uri.trim()
    val isMagnet = cleanUri.startsWith("magnet:", ignoreCase = true)
    recentStreamDao.deleteByUri(cleanUri)
    recentStreamDao.insert(
      RecentStreamEntity(
        label = label.ifBlank { if (isMagnet) "Magnet Stream" else "Direct Video Stream" },
        uri = cleanUri,
        isMagnet = isMagnet
      )
    )
  }

  suspend fun deleteRecentStream(id: Long) = recentStreamDao.deleteById(id)

  suspend fun saveWatchProgress(
    mediaId: String,
    mediaType: MediaType,
    episodeId: String?,
    title: String,
    subtitle: String,
    posterUrl: String?,
    backdropUrl: String?,
    streamUrl: String?,
    magnetUri: String?,
    fileIdx: Int?,
    positionMs: Long,
    durationMs: Long
  ) {
    if (positionMs < 3_000L && durationMs <= 0L) return
    val key = episodeId ?: mediaId.ifBlank { (magnetUri ?: streamUrl).hashCode().toString() }
    historyDao.upsert(
      WatchHistoryEntity(
        key = key,
        mediaId = mediaId,
        mediaType = mediaType.apiValue,
        episodeId = episodeId,
        title = title,
        subtitle = subtitle,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        streamUrl = streamUrl,
        magnetUri = magnetUri,
        fileIdx = fileIdx,
        positionMs = positionMs,
        durationMs = durationMs,
        updatedAt = System.currentTimeMillis()
      )
    )
  }

  suspend fun getSavedPosition(key: String): Long = historyDao.getByKey(key)?.positionMs ?: 0L

  suspend fun removeWatchHistoryItem(key: String) = historyDao.deleteByKey(key)
}
