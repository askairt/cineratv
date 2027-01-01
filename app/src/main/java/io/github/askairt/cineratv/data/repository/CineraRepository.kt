package io.github.askairt.cineratv.data.repository

import io.github.askairt.cineratv.data.local.AddonDao
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.LibraryDao
import io.github.askairt.cineratv.data.local.LibraryItemEntity
import io.github.askairt.cineratv.data.local.RecentStreamDao
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryDao
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.local.decodeCatalogDefsJson
import io.github.askairt.cineratv.data.local.encodeCatalogDefsJson
import io.github.askairt.cineratv.data.local.encodeHeadersJson
import io.github.askairt.cineratv.data.network.OpenCinemaCatalog
import io.github.askairt.cineratv.data.network.StremioProtocolClient
import io.github.askairt.cineratv.data.provider.CloudStreamResolver
import io.github.askairt.cineratv.data.provider.ProviderHealthStore
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.model.AddonCatalogDef
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.model.AddonManifest
import io.github.askairt.cineratv.model.CINEMETA_BASE_URL
import io.github.askairt.cineratv.model.CatalogShelf
import io.github.askairt.cineratv.model.DiscoverFilters
import io.github.askairt.cineratv.model.DiscoverSourceKind
import io.github.askairt.cineratv.model.DiscoverSourceOption
import io.github.askairt.cineratv.model.DiscoverSources
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.ProviderOutcome
import io.github.askairt.cineratv.model.ProviderReport
import io.github.askairt.cineratv.model.OPENSUBTITLES_V3_BASE_URL
import io.github.askairt.cineratv.data.stream.StreamLens
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.StreamQueryState
import io.github.askairt.cineratv.model.SubtitleTrack
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

class CineraRepository(
  private val protocolClient: StremioProtocolClient,
  private val libraryDao: LibraryDao,
  private val historyDao: WatchHistoryDao,
  private val addonDao: AddonDao,
  private val recentStreamDao: RecentStreamDao,
  private val cinemetaBaseUrl: String = CINEMETA_BASE_URL
) {

  /**
   * How many CloudStream providers may query at once, and how long the whole
   * addon+provider phase may take before remaining sources are cut off. A repo
   * with many providers is the slow case; the window keeps it bounded.
   */
  private companion object {
    const val PROVIDER_PARALLELISM = 5
    const val PROVIDER_WINDOW_MS = 40_000L

    /** Guide links load on the detail page, so they get their own short window. */
    const val WATCH_LINK_WINDOW_MS = 12_000L

    /** Cinemeta `skip` offsets scanned per Discover Asian Drama page batch (4 x 50 top-rated dramas). */
    val ASIAN_DRAMA_PAGE_SKIPS = listOf(0, 50, 100, 150)
    const val ASIAN_DRAMA_BATCH_SPAN = 200

    /** (shelf id, display label, Cinemeta genre) for the optional Home rows. */
    val HOME_GENRE_SHELVES = listOf(
      Triple("action", "Action", "Action"),
      Triple("comedy", "Comedy", "Comedy"),
      Triple("scifi", "Sci-Fi", "Sci-Fi"),
      Triple("horror", "Horror", "Horror"),
      Triple("drama", "Drama", "Drama"),
      Triple("romance", "Romance", "Romance")
    )
  }

  private val itemAddonBaseUrls = java.util.concurrent.ConcurrentHashMap<String, String>()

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
    if (KidsModePrefs.isEnabled) {
      val kids = buildMixedGenreShelf(
        id = "kids",
        title = "Kids",
        subtitle = "Family & animation picks",
        genres = listOf("Family", "Animation")
      )
      return@coroutineScope listOfNotNull(kids)
    }
    val settings = HomePrefs.settings.value
    val openCinemaShelf = CatalogShelf(
      id = "open_cinema",
      title = "Open Cinema • Ready to Stream",
      subtitle = "Public Domain & Creative Commons HD Films",
      items = OpenCinemaCatalog.getMediaItems()
    )

    val addonShelves = if (settings.showAddonCatalogs) {
      loadAddonCatalogShelves()
    } else {
      emptyList()
    }
    if (settings.showAddonCatalogs && settings.replaceCinemetaCatalogs && addonShelves.isNotEmpty()) {
      val replaced = mutableListOf<CatalogShelf>()
      replaced.addAll(addonShelves)
      if (settings.showOpenCinema) replaced.add(openCinemaShelf)
      return@coroutineScope replaced
    }

    val popularMoviesTask = if (settings.showTrending) {
      async {
        protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.MOVIE, "top")
          .getOrDefault(emptyList())
          .take(24)
      }
    } else {
      null
    }
    val popularSeriesTask = if (settings.showTrending) {
      async {
        protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.SERIES, "top")
          .getOrDefault(emptyList())
          .take(24)
      }
    } else {
      null
    }
    val ratedMoviesTask = if (settings.showTopRated) {
      async {
        protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.MOVIE, "imdbRating")
          .getOrDefault(emptyList())
          .take(24)
      }
    } else {
      null
    }
    val ratedSeriesTask = if (settings.showTopRated) {
      async {
        protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.SERIES, "imdbRating")
          .getOrDefault(emptyList())
          .take(24)
      }
    } else {
      null
    }
    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
    val newMoviesTask = if (settings.showNewReleases) {
      async { loadNewShelf(MediaType.MOVIE, currentYear) }
    } else {
      null
    }
    val newSeriesTask = if (settings.showNewReleases) {
      async { loadNewShelf(MediaType.SERIES, currentYear) }
    } else {
      null
    }
    val kidsTask = if (settings.showKids) {
      async {
        buildMixedGenreShelf(
          id = "kids",
          title = "Kids",
          subtitle = "Family & animation picks",
          genres = listOf("Family", "Animation")
        )
      }
    } else {
      null
    }
    val genreTasks = if (settings.showGenreShelves) {
      HOME_GENRE_SHELVES.map { (id, label, genre) ->
        async {
          buildMixedGenreShelf(
            id = "genre_$id",
            title = "$label · Movies & Series",
            subtitle = "Popular $label titles",
            genres = listOf(genre)
          )
        }
      }
    } else {
      emptyList()
    }

    val shelves = mutableListOf<CatalogShelf>()
    shelves.addAll(addonShelves)

    val popularMovies = popularMoviesTask?.await().orEmpty()
    val popularSeries = popularSeriesTask?.await().orEmpty()
    val ratedMovies = ratedMoviesTask?.await().orEmpty()
    val ratedSeries = ratedSeriesTask?.await().orEmpty()

    if (popularMovies.isNotEmpty()) {
      shelves.add(CatalogShelf("popular_movies", "Popular Movies", "Trending on Cinemeta", popularMovies))
    }
    if (popularSeries.isNotEmpty()) {
      shelves.add(CatalogShelf("popular_series", "Popular TV Shows", "Trending series & episodes", popularSeries))
    }
    newMoviesTask?.await()?.let { shelves.add(it) }
    newSeriesTask?.await()?.let { shelves.add(it) }
    kidsTask?.await()?.let { shelves.add(it) }
    if (settings.showOpenCinema) shelves.add(openCinemaShelf)
    if (ratedMovies.isNotEmpty()) {
      shelves.add(CatalogShelf("top_movies", "Top Rated Movies", "Highest IMDb ratings", ratedMovies))
    }
    if (ratedSeries.isNotEmpty()) {
      shelves.add(CatalogShelf("top_series", "Top Rated Series", "Critically acclaimed television", ratedSeries))
    }
    genreTasks.forEach { task -> task.await()?.let { shelves.add(it) } }

    // Home lists shelves in a LazyColumn keyed by shelf id; a misbehaving addon
    // can return two catalog definitions with the same type/id (or collide with
    // a built-in shelf id), which would otherwise crash composition.
    shelves.distinctBy { it.id }
  }

  /**
   * Loads browsable catalog shelves from enabled Stremio-compatible addons
   * (such as AIOmetadata, TMDB catalogs, Trakt lists, etc.).
   *
   * Existing installs that predate `catalogsJson` are backfilled lazily by
   * re-fetching `manifest.json` once.
   */
  private suspend fun loadAddonCatalogShelves(): List<CatalogShelf> = coroutineScope {
    val enabled = addonDao.getEnabledAddons().filter { addon ->
      !addon.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true)
    }
    if (enabled.isEmpty()) return@coroutineScope emptyList()

    val candidates = mutableListOf<Pair<InstalledAddonEntity, AddonCatalogDef>>()
    for (addon in enabled) {
      val resources = addon.resourcesCsv.split(",").map { it.trim().lowercase() }
      val storedDefs = decodeCatalogDefsJson(addon.catalogsJson)
      val mayHaveCatalogs = resources.contains("catalog") || storedDefs.isNotEmpty() || addon.catalogsJson == null
      if (!mayHaveCatalogs) continue

      addonCatalogDefs(addon)
        .filter { !it.hasRequiredExtra }
        .forEach { def ->
          candidates.add(addon to def)
        }
    }

    if (candidates.isEmpty()) return@coroutineScope emptyList()

    // Bound parallel addon catalog requests so Home stays snappy even with large AIOmetadata configs.
    candidates
      .distinctBy { (addon, def) -> "addon_${addon.id}_${def.type}_${def.id}" }
      .take(12)
      .map { (addon, def) ->
        async(Dispatchers.IO) {
          val items = withTimeoutOrNull(10_000L) {
            protocolClient.fetchCatalogByType(
              baseUrl = addon.baseUrl,
              typeApiValue = def.type,
              catalogId = def.id
            ).getOrDefault(emptyList())
          }.orEmpty().distinctBy { it.id }.take(24)
          if (items.isEmpty()) {
            null
          } else {
            val cleanAddonBaseUrl = addon.baseUrl.trimEnd('/')
            items.forEach { itemAddonBaseUrls[it.id] = cleanAddonBaseUrl }
            val shelfTitle = def.name.ifBlank { def.id }
            CatalogShelf(
              id = "addon_${addon.id}_${def.type}_${def.id}",
              title = shelfTitle,
              subtitle = addon.name,
              items = items
            )
          }
        }
      }.awaitAll().filterNotNull().distinctBy { it.id }
  }

  /**
   * Catalog definitions of one installed addon, backfilling `catalogsJson`
   * from `manifest.json` for installs that predate the column.
   */
  private suspend fun addonCatalogDefs(addon: InstalledAddonEntity): List<AddonCatalogDef> {
    var defs = decodeCatalogDefsJson(addon.catalogsJson)
    if (addon.catalogsJson == null && addon.manifestUrl.isNotBlank()) {
      val refreshed = withTimeoutOrNull(8_000L) {
        protocolClient.fetchManifest(addon.manifestUrl).getOrNull()
      }
      if (refreshed != null) {
        defs = refreshed.catalogs
        addonDao.upsert(
          addon.copy(
            resourcesCsv = refreshed.resources.joinToString(","),
            typesCsv = refreshed.types.joinToString(","),
            catalogsJson = encodeCatalogDefsJson(refreshed.catalogs) ?: ""
          )
        )
      }
    }
    return defs
  }

  /**
   * Sources for the Discover switcher: built-in Stremio (Cinemeta +
   * OpenCinema), every enabled installed Stremio addon that exposes catalogs,
   * and every enabled CloudStream (.cs3) provider.
   */
  suspend fun discoverSources(): List<DiscoverSourceOption> {
    val options = mutableListOf(DiscoverSources.stremioOption())
    addonDao.getEnabledAddons()
      .filter { addon -> !addon.baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) }
      .forEach { addon ->
      val defs = addonCatalogDefs(addon).filter { !it.hasRequiredExtra }
      if (defs.isNotEmpty()) {
        val types = defs.map { it.type.lowercase() }.distinct()
            .map { type -> if (type == "movie") "Movies" else "Series" }
        options.add(
          DiscoverSourceOption(
            key = DiscoverSources.addonKey(addon.id),
            label = addon.name,
            subtitle = types.joinToString(" · "),
            kind = DiscoverSourceKind.STREMIO_ADDON
          )
        )
      }
    }
    CloudStreamResolver.enabledProviderNames().forEach { provider ->
      options.add(
        DiscoverSourceOption(
          key = DiscoverSources.providerKey(provider),
          label = provider,
          kind = DiscoverSourceKind.CS3_PROVIDER
        )
      )
    }
    return options
  }

  private suspend fun loadNewShelf(type: MediaType, year: Int): CatalogShelf? {
    var usedYear = year
    var items = protocolClient.fetchCatalog(
      CINEMETA_BASE_URL,
      type,
      "year",
      genre = year.toString()
    ).getOrDefault(emptyList())
    if (items.isEmpty()) {
      usedYear = year - 1
      items = protocolClient.fetchCatalog(
        CINEMETA_BASE_URL,
        type,
        "year",
        genre = usedYear.toString()
      ).getOrDefault(emptyList())
    }
    if (items.isEmpty()) return null
    val label = if (type == MediaType.MOVIE) "New Movies" else "New Series"
    return CatalogShelf(
      id = "new_${type.apiValue}",
      title = "$label ($usedYear)",
      subtitle = "Fresh releases from $usedYear",
      items = items.take(24)
    )
  }

  private suspend fun buildMixedGenreShelf(
    id: String,
    title: String,
    subtitle: String,
    genres: List<String>
  ): CatalogShelf? = coroutineScope {
    val moviesDeferred = async { fetchByGenres(MediaType.MOVIE, genres) }
    val seriesDeferred = async { fetchByGenres(MediaType.SERIES, genres) }
    val items = interleave(moviesDeferred.await(), seriesDeferred.await()).take(24)
    if (items.isEmpty()) null else CatalogShelf(id, title, subtitle, items)
  }

  private suspend fun fetchByGenres(type: MediaType, genres: List<String>): List<MediaItem> {
    val seen = linkedMapOf<String, MediaItem>()
    for (genre in genres) {
      protocolClient.fetchCatalog(CINEMETA_BASE_URL, type, "top", genre = genre)
        .getOrDefault(emptyList())
        .forEach { seen.putIfAbsent(it.id, it) }
    }
    return seen.values.toList()
  }

  private fun interleave(first: List<MediaItem>, second: List<MediaItem>): List<MediaItem> {
    val out = mutableListOf<MediaItem>()
    val seen = mutableSetOf<String>()
    val count = maxOf(first.size, second.size)
    for (i in 0 until count) {
      first.getOrNull(i)?.let { if (seen.add(it.id)) out.add(it) }
      second.getOrNull(i)?.let { if (seen.add(it.id)) out.add(it) }
    }
    return out
  }

  suspend fun discoverCatalog(
    type: MediaType,
    query: String = "",
    genre: String? = null,
    source: String? = null,
    skip: Int = 0,
    providerPage: Int = 1
  ): Result<List<MediaItem>> {
    val cleanQuery = query.trim()
    val selectedGenre = genre?.takeIf { it.isNotBlank() && it != "All" }
    val kidsMode = KidsModePrefs.isEnabled
    val effectiveGenre = if (kidsMode) "Kids" else selectedGenre
    val effectiveSource = if (kidsMode) DiscoverSources.STREMIO_KEY else source
    val addonId = DiscoverSources.addonIdOf(effectiveSource)
    if (!kidsMode && addonId != null) {
      return addonCatalog(type = type, addonId = addonId, query = cleanQuery, skip = skip)
    }
    val providerName = DiscoverSources.providerNameOf(effectiveSource)
    if (!kidsMode && providerName != null) {
      return CloudStreamResolver.providerCatalog(
        providerName = providerName,
        query = cleanQuery,
        wantSeries = type == MediaType.SERIES,
        page = providerPage
      )
    }
    if (effectiveGenre == DiscoverFilters.ASIAN_DRAMA_GENRE) {
      return asianDramaCatalog(type = type, query = cleanQuery, page = providerPage)
    }
    if (effectiveGenre == "Kids") {
      return runCatching {
        val pageSkip = if (cleanQuery.isBlank()) skip else 0
        val family = protocolClient.fetchCatalog(
          cinemetaBaseUrl,
          type,
          "top",
          genre = "Family",
          skip = pageSkip
        ).getOrDefault(emptyList())
        val animation = protocolClient.fetchCatalog(
          cinemetaBaseUrl,
          type,
          "top",
          genre = "Animation",
          skip = pageSkip
        ).getOrDefault(emptyList())
        val combined = (family + animation)
          .distinctBy { it.id }
          .filter { cleanQuery.isBlank() || DiscoverFilters.matchesQuery(it, cleanQuery) }
          .sortedByDescending { it.imdbRating.toFloatOrNull() ?: 0f }
        if (combined.isEmpty() && cleanQuery.isBlank()) error("No titles found for Kids")
        combined
      }
    }
    val openMatches = if (type == MediaType.MOVIE && effectiveGenre == null) {
      OpenCinemaCatalog.search(cleanQuery)
    } else {
      emptyList()
    }

    val remoteResult = protocolClient.fetchCatalog(
      baseUrl = cinemetaBaseUrl,
      type = type,
      catalogId = "top",
      searchQuery = cleanQuery.takeIf { it.isNotBlank() },
      genre = effectiveGenre,
      skip = skip.takeIf { cleanQuery.isBlank() }
    )

    val baseResult = remoteResult.map { remote ->
      if (cleanQuery.isNotBlank()) {
        (openMatches + remote).distinctBy { it.id }
      } else {
        remote
      }
    }.recoverCatching { err ->
      if (openMatches.isNotEmpty()) openMatches else throw err
    }

    return baseResult
  }

  /** Catalog page of an installed Stremio addon, filtered client-side by [query]. */
  private suspend fun addonCatalog(
    type: MediaType,
    addonId: String,
    query: String,
    skip: Int
  ): Result<List<MediaItem>> = runCatching {
    val addon = addonDao.getEnabledAddons().firstOrNull { it.id == addonId }
      ?: error("Addon is not installed or is disabled")
    val def = addonCatalogDefs(addon)
      .firstOrNull { !it.hasRequiredExtra && it.type.equals(type.apiValue, ignoreCase = true) }
      ?: error("${addon.name} has no ${type.label} catalog")
    val items = protocolClient.fetchCatalogByType(
      baseUrl = addon.baseUrl,
      typeApiValue = type.apiValue,
      catalogId = def.id,
      skip = skip.takeIf { it > 0 }
    ).getOrThrow()
    val cleanAddonBaseUrl = addon.baseUrl.trimEnd('/')
    items.forEach { itemAddonBaseUrls[it.id] = cleanAddonBaseUrl }
    if (query.isBlank()) items else items.filter { DiscoverFilters.matchesQuery(it, query) }
  }

  /**
   * Cinemeta has no Asian Drama genre: `genre=Asian Drama` returns an empty
   * list. Instead scan the top-rated Drama pages and keep titles whose
   * production country is East/Southeast Asian, dropping animation.
   *
   * Every page is read up front (four pages, fetched concurrently) because
   * Asian titles are sparse (typically 0-7 per 50-item page), so a single
   * Cinemeta page would look empty.
   */
  private suspend fun asianDramaCatalog(
    type: MediaType,
    query: String,
    page: Int = 1
  ): Result<List<MediaItem>> = coroutineScope {
    runCatching {
      val normalizedPage = page.coerceAtLeast(1)
      val baseSkip = (normalizedPage - 1) * ASIAN_DRAMA_BATCH_SPAN
      val pages = ASIAN_DRAMA_PAGE_SKIPS.map { offset ->
        async {
          protocolClient.fetchCatalog(
            baseUrl = cinemetaBaseUrl,
            type = type,
            catalogId = "imdbRating",
            genre = "Drama",
            skip = baseSkip + offset
          )
        }
      }.awaitAll()
      val firstError = pages.firstNotNullOfOrNull { it.exceptionOrNull() }
      val fetched = pages.mapNotNull { it.getOrNull() }
      if (fetched.isEmpty() && firstError != null) throw firstError
      val curated = fetched
        .flatten()
        .distinctBy { it.id }
        .let { DiscoverFilters.filterAsianDrama(it) }
        .filter { query.isBlank() || DiscoverFilters.matchesQuery(it, query) }
      if (curated.isEmpty() && normalizedPage == 1 && query.isBlank()) {
        error("No Asian Drama titles found")
      }
      curated
    }
  }

  fun providerFilters(): List<String> = CloudStreamResolver.enabledProviderNames()

  /** Mixed movie/series Cinemeta picks for a genre, minus titles already watched. */
  suspend fun loadGenreRecommendations(
    genre: String,
    excludeIds: Set<String>
  ): List<MediaItem> = coroutineScope {
    val movies = async {
      protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.MOVIE, "top", genre = genre)
        .getOrDefault(emptyList())
    }
    val series = async {
      protocolClient.fetchCatalog(CINEMETA_BASE_URL, MediaType.SERIES, "top", genre = genre)
        .getOrDefault(emptyList())
    }
    interleave(movies.await(), series.await())
      .filter { it.id !in excludeIds }
      .take(24)
  }

  /** Similar titles of the same [type] sharing up to two primary genres. */
  suspend fun loadSimilarTitles(
    type: MediaType,
    genres: List<String>,
    excludeId: String
  ): List<MediaItem> = coroutineScope {
    val cleanGenres = genres.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(2)
    if (cleanGenres.isEmpty()) return@coroutineScope emptyList()
    val lists = cleanGenres.map { genre ->
      async(Dispatchers.IO) {
        withTimeoutOrNull(8_000L) {
          protocolClient.fetchCatalog(CINEMETA_BASE_URL, type, "top", genre = genre)
            .getOrDefault(emptyList())
        }.orEmpty()
      }
    }.awaitAll()
    val merged = if (lists.size == 1) lists[0] else interleave(lists[0], lists[1])
    merged.filter { it.id != excludeId }.distinctBy { it.id }.take(18)
  }

  suspend fun loadProviderDetail(providerName: String, url: String): Result<MediaDetail> =
    CloudStreamResolver.loadProviderDetail(providerName, url)

  /**
   * Provider-title stream picker. The provider already gave us the exact detail
   * URL/episode payload, so this bypasses title search and queries only that
   * plugin. The flow mirrors the normal picker's progressive snapshots.
   */
  fun queryProviderStreamsProgressively(
    providerName: String,
    dataUrl: String,
    title: String,
    year: String,
    season: Int?,
    episode: Int?
  ): Flow<StreamQueryState> = channelFlow {
    val lock = Any()
    val sources = mutableListOf<StreamSource>()
    val errors = mutableListOf<String>()
    val pending = mutableListOf(providerName)
    val reports = mutableListOf<ProviderReport>()

    fun snapshot(finished: Boolean): StreamQueryState = synchronized(lock) {
      val playable = StreamLens.pickerStreams(sources.toList())
      val trimmed = StreamLens.apply(
        streams = playable,
        allowedQualities = StreamPrefs.allowedQualities(),
        maxPerQuality = StreamPrefs.maxPerQuality(),
        order = StreamSortOrder.SOURCE
      )
      StreamQueryState(
        streams = trimmed,
        errors = errors.toList(),
        pendingSources = pending.toList(),
        resolvedSources = if (finished) listOf(providerName) else emptyList(),
        finished = finished,
        rawStreamCount = playable.size,
        providerReports = reports.toList()
      )
    }

    send(snapshot(finished = false))
    val result = runCatching {
      CloudStreamResolver.resolveProviderDataProgressively(
        providerName = providerName,
        dataUrl = dataUrl,
        title = title,
        year = year,
        season = season,
        episode = episode
      ) { source ->
        synchronized(lock) { sources.add(source) }
        trySend(snapshot(finished = false))
      }
    }
    synchronized(lock) {
      pending.clear()
      result.onFailure {
        val report = ProviderReport(
          providerName = providerName,
          outcome = ProviderOutcome.ERROR,
          message = it.message ?: "Request failed",
          resultCount = sources.size
        )
        reports.add(report)
        ProviderHealthStore.record(report)
        errors.add("$providerName: ${report.message}")
      }
      if (result.isSuccess) {
        ProviderHealthStore.health.value[providerName]?.let { health ->
          reports.add(
            ProviderReport(
              providerName = providerName,
              outcome = health.lastOutcome ?: ProviderOutcome.SUCCESS,
              message = health.lastMessage,
              matchedTitle = health.lastMatchedTitle,
              matchedYear = health.lastMatchedYear,
              resultCount = health.lastResultCount,
              durationMs = health.lastDurationMs
            )
          )
        }
      }
    }
    send(snapshot(finished = true))
  }

  suspend fun loadDetail(type: MediaType, id: String): Result<MediaDetail> {
    OpenCinemaCatalog.getDetailById(id)?.let { return Result.success(it) }

    val cinemetaTrimmed = cinemetaBaseUrl.trimEnd('/')
    val originBaseUrl = itemAddonBaseUrls[id]
      ?.takeIf { !it.contains("v3-cinemeta.strem.io", ignoreCase = true) && it != cinemetaTrimmed }
    val metaAddonUrls = enabledMetaAddons(type).map { it.baseUrl.trimEnd('/') }

    val candidates = if (id.startsWith("tt")) {
      listOf(cinemetaTrimmed) + listOfNotNull(originBaseUrl) + metaAddonUrls
    } else {
      listOfNotNull(originBaseUrl) + metaAddonUrls + cinemetaTrimmed
    }.distinct()

    var firstAddonFailure: Result<MediaDetail>? = null
    var lastFailure: Result<MediaDetail>? = null
    for (baseUrl in candidates) {
      val result = protocolClient.fetchMetaDetail(baseUrl, type, id)
      if (result.isSuccess) return result
      val isCinemeta = baseUrl.contains("v3-cinemeta.strem.io", ignoreCase = true) ||
        baseUrl == cinemetaTrimmed
      if (!isCinemeta && firstAddonFailure == null) {
        firstAddonFailure = result
      }
      lastFailure = result
    }
    return firstAddonFailure
      ?: lastFailure
      ?: Result.failure(IllegalStateException("No metadata source available for $id"))
  }

  private suspend fun enabledMetaAddons(type: MediaType): List<InstalledAddonEntity> {
    val cinemetaTrimmed = cinemetaBaseUrl.trimEnd('/')
    return addonDao.getEnabledAddons()
      .filter { addon ->
        val cleanBase = addon.baseUrl.trimEnd('/')
        val isCinemeta = cleanBase.contains("v3-cinemeta.strem.io", ignoreCase = true) ||
          cleanBase == cinemetaTrimmed
        if (isCinemeta) return@filter false
        val resources = addon.resourcesCsv
          .split(",")
          .map { it.trim().lowercase() }
          .filter { it.isNotBlank() }
        resources.contains("meta")
      }
      .sortedBy { addon ->
        val types = addon.typesCsv
          .split(",")
          .map { it.trim().lowercase() }
          .filter { it.isNotBlank() }
        if (types.isEmpty() || types.contains(type.apiValue)) 0 else 1
      }
  }

  suspend fun queryAllStreams(
    type: MediaType,
    mediaOrEpisodeId: String,
    title: String = "",
    year: String = "",
    season: Int? = null,
    episode: Int? = null
  ): Pair<List<StreamSource>, List<String>> {
    var last = StreamQueryState()
    queryStreamsProgressively(type, mediaOrEpisodeId, title, year, season, episode)
      .collect { last = it }
    return last.streams to last.errors
  }

  /**
   * Same search as [queryAllStreams], but emits a snapshot whenever a source
   * answers. The picker needs this: Torrentio replies in about a second while a
   * scraping provider can take forty, and they must not share a deadline.
   */
  fun queryStreamsProgressively(
    type: MediaType,
    mediaOrEpisodeId: String,
    title: String = "",
    year: String = "",
    season: Int? = null,
    episode: Int? = null
  ): Flow<StreamQueryState> = channelFlow {
    // Mutable accumulators are shared by the worker coroutines below, so every
    // read and write is taken under the same lock.
    val lock = Any()
    val sources = mutableListOf<StreamSource>()
    val errors = mutableListOf<String>()
    val resolved = mutableListOf<String>()
    val pending = mutableListOf<String>()
    val reports = mutableListOf<ProviderReport>()

    fun snapshot(finished: Boolean): StreamQueryState = synchronized(lock) {
      // Guide links (WatchHub's "watch on Netflix" pointers) are not playable
      // sources and do not belong in the picker; they are loaded separately for
      // the detail page. Dropping them first also keeps the "x trimmed" counter
      // honest about quality/cap trimming.
      val playable = StreamLens.pickerStreams(sources.toList())
      // Trim here, not in the UI: a 250-link torrent addon must never be handed
      // to Compose at full size just to be filtered afterwards.
      val trimmed = StreamLens.apply(
        streams = playable,
        allowedQualities = StreamPrefs.allowedQualities(),
        maxPerQuality = StreamPrefs.maxPerQuality(),
        order = StreamSortOrder.SOURCE
      )
      StreamQueryState(
        streams = trimmed,
        errors = errors.toList(),
        pendingSources = pending.toList(),
        resolvedSources = resolved.toList(),
        finished = finished,
        rawStreamCount = playable.size,
        providerReports = reports.toList()
      )
    }

    // 1. Built-in legal Open Cinema streams. Local, so they lead the list.
    val baseId = mediaOrEpisodeId.substringBefore(":")
    sources.addAll(OpenCinemaCatalog.getStreamsForId(baseId))

    // 2. Enabled user-installed Stremio-compatible stream addons.
    val addons = enabledStreamAddons(type)

    // 3. CloudStream extension providers, when any are installed and enabled.
    // They cannot be keyed by TMDB/IMDB id, so they need a title to search for.
    val providers = if (title.isNotBlank()) CloudStreamResolver.enabledProviders() else emptyList()

    pending.addAll(addons.map { it.name })
    pending.addAll(providers.map { it.name })

    send(snapshot(finished = false))

    // Every CloudStream provider runs search -> detail -> link extraction, and a
    // large extension repo installs dozens of them. Losing the cap means each is
    // allowed to hold the network for tens of seconds at the same time, which is
    // exactly the "streams take forever and half the sources stall" wall. So:
    // - only a handful of providers query at once (semaphore),
    // - the whole addon+provider phase is cut short at PROVIDER_WINDOW_MS and the
    //   picker keeps whatever already arrived.
    val providerGate = Semaphore(PROVIDER_PARALLELISM)
    val jobs = mutableListOf<Job>()

    addons.forEach { addon ->
      jobs += launch(Dispatchers.IO) {
        val addonResult = protocolClient.fetchStreams(
          baseUrl = addon.baseUrl,
          addonName = addon.name,
          type = type,
          mediaOrEpisodeId = mediaOrEpisodeId
        )
        synchronized(lock) {
          addonResult.onSuccess { sources.addAll(it) }
            .onFailure { errors.add("${addon.name}: ${it.message ?: "Request failed"}") }
          pending.remove(addon.name)
          resolved.add(addon.name)
        }
        send(snapshot(finished = false))
      }
    }

    providers.forEach { api ->
      jobs += launch(Dispatchers.IO) {
        providerGate.withPermit {
          // Each link is pushed into the result set and a snapshot is emitted as
          // soon as that provider's extractor answers, so the first playable
          // source is visible long before `loadLinks` returns. `trySend` is used
          // because extractor callbacks are not suspending and may run on any
          // thread; dropping an intermediate snapshot is harmless since every
          // snapshot is cumulative and the finished one is sent with `send`.
          val providerResult = runCatching {
            CloudStreamResolver.resolveOneWithReport(
              api = api,
              title = title,
              year = year,
              isSeries = type == MediaType.SERIES,
              season = season,
              episode = episode
            ) { source ->
              synchronized(lock) { sources.add(source) }
              trySend(snapshot(finished = false))
            }
          }
            synchronized(lock) {
              providerResult
                .onSuccess { resolution ->
                  reports.add(resolution.report)
                }
                .onFailure {
                  val message = it.message ?: it::class.java.simpleName
                  errors.add("${api.name}: $message")
                  val report = ProviderReport(
                    providerName = api.name,
                    outcome = ProviderOutcome.ERROR,
                    message = message,
                    resultCount = sources.count { source -> source.providerName == api.name }
                  )
                  reports.add(report)
                  ProviderHealthStore.record(report)
                }
              pending.remove(api.name)
            resolved.add(api.name)
          }
          send(snapshot(finished = false))
        }
      }
    }

    // Wait for every source to answer, but only up to the window. Anything still
    // running when it closes is cancelled below; the user already has results and
    // can re-search if they want the slow tail.
    withTimeoutOrNull(PROVIDER_WINDOW_MS) { jobs.forEach { it.join() } }
    jobs.filter { it.isActive }.forEach { it.cancel() }

    send(snapshot(finished = true))
  }

  /**
   * Enabled Stremio addons that can answer a stream request for [type]. Shared by
   * the picker search and the detail page's guide-link lookup so both agree on
   * what a usable stream addon is.
   */
  private suspend fun enabledStreamAddons(type: MediaType): List<InstalledAddonEntity> =
    addonDao.getEnabledAddons().filter { addon ->
      val resources = addon.resourcesCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
      val types = addon.typesCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
      val supportsStream = resources.isEmpty() || resources.contains("stream")
      val supportsType = types.isEmpty() || types.contains(type.apiValue)
      supportsStream && supportsType
    }

  /**
   * "Where to watch" pointers for the detail page, e.g. WatchHub's Netflix,
   * Prime Video and HBO deep links.
   *
   * These are [StreamKind.EXTERNAL_LINK] sources, never playable files, so they
   * are excluded from the picker and surfaced on the title page instead. The
   * lookup is deliberately independent of the picker search: the user should see
   * the services without having to ask for streams first. Guide addons answer
   * quickly, so the whole lookup is bounded by [WATCH_LINK_WINDOW_MS].
   */
  suspend fun queryWatchLinks(
    type: MediaType,
    mediaOrEpisodeId: String
  ): List<StreamSource> = coroutineScope {
    // Guide addons (WatchHub...) key content by IMDb id. The built-in open
    // catalogue uses synthetic ids, and asking every addon about one of those
    // would only produce 404 noise.
    if (!mediaOrEpisodeId.startsWith("tt")) return@coroutineScope emptyList()
    val addons = enabledStreamAddons(type)
    if (addons.isEmpty()) return@coroutineScope emptyList()

    val results = addons.map { addon ->
      async(Dispatchers.IO) {
        withTimeoutOrNull(WATCH_LINK_WINDOW_MS) {
          protocolClient.fetchStreams(
            baseUrl = addon.baseUrl,
            addonName = addon.name,
            type = type,
            mediaOrEpisodeId = mediaOrEpisodeId
          ).getOrDefault(emptyList())
        } ?: emptyList()
      }
    }.awaitAll().flatten()

    StreamLens.externalLinks(results)
      .sortedBy { (it.externalService ?: it.addonName).lowercase() }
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
          enabled = true,
          catalogsJson = encodeCatalogDefsJson(manifest.catalogs) ?: ""
        )
      )
    }
    return result
  }

  suspend fun setAddonEnabled(id: String, enabled: Boolean) = addonDao.setEnabled(id, enabled)

  suspend fun removeAddon(id: String) = addonDao.deleteById(id)

  /**
   * Curated directory of strictly legal, open-protocol Stremio addons (no piracy sources).
   */
  fun getCuratedLegalAddonDirectory(): List<AddonDirectoryItem> = listOf(
    AddonDirectoryItem(
      name = "Torrentio",
      manifestUrl = "https://torrentio.strem.fun/manifest.json",
      description = "Torrent streams matching Stremio's default Torrentio configuration. Tune qualities and caps in StreamLens (or paste a custom /configure URL).",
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

  /** Full online addon library from stremio-addons.net. */
  suspend fun loadStremioAddonsCatalog(): Result<List<AddonDirectoryItem>> =
    protocolClient.fetchStremioAddonsCatalog()

  fun parseStremioAddonsCatalog(rawJson: String): Result<List<AddonDirectoryItem>> =
    protocolClient.parseStremioAddonsCatalog(rawJson)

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

  suspend fun removeFromLibrary(mediaId: String) {
    libraryDao.deleteById(mediaId)
  }

  // --- Full local snapshots used by account sync (Simkl) ---

  suspend fun getAllLibraryItems(): List<LibraryItemEntity> = libraryDao.getAll()

  suspend fun getAllWatchHistory(): List<WatchHistoryEntity> = historyDao.getAll()

  suspend fun upsertLibraryItem(item: LibraryItemEntity) = libraryDao.upsert(item)

  suspend fun upsertWatchHistoryEntry(entry: WatchHistoryEntity) = historyDao.upsert(entry)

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
    durationMs: Long,
    headers: Map<String, String> = emptyMap()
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
        updatedAt = System.currentTimeMillis(),
        headersJson = encodeHeadersJson(headers)
      )
    )
  }

  suspend fun markWatchHistoryWatched(entry: WatchHistoryEntity) {
    val dur = entry.durationMs.takeIf { it > 0L } ?: 1L
    historyDao.upsert(
      entry.copy(
        positionMs = dur,
        durationMs = dur,
        updatedAt = System.currentTimeMillis()
      )
    )
  }

  suspend fun getSavedPosition(key: String): Long = historyDao.getByKey(key)?.positionMs ?: 0L

  suspend fun removeWatchHistoryItem(key: String) = historyDao.deleteByKey(key)
}
