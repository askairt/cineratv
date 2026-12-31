package io.github.askairt.cineratv.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.askairt.cineratv.BuildConfig
import io.github.askairt.cineratv.CineraApplication
import io.github.askairt.cineratv.data.backup.BackupFormatException
import io.github.askairt.cineratv.data.backup.BackupImportPreview
import io.github.askairt.cineratv.data.backup.BackupManager
import io.github.askairt.cineratv.data.backup.BackupRestoreException
import io.github.askairt.cineratv.data.backup.BackupSnapshot
import io.github.askairt.cineratv.data.backup.toPreview
import io.github.askairt.cineratv.data.local.CineraDatabase
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.network.CastPortraitResolver
import io.github.askairt.cineratv.data.network.CreditsEnricher
import io.github.askairt.cineratv.data.network.SimklClient
import io.github.askairt.cineratv.data.network.SimklPinChallenge
import io.github.askairt.cineratv.data.network.SimklPinPollResult
import io.github.askairt.cineratv.data.network.SkipSegment
import io.github.askairt.cineratv.data.network.SkipSegmentsResolver
import io.github.askairt.cineratv.data.network.TrailerStreamResolver
import io.github.askairt.cineratv.data.network.TriviaFact
import io.github.askairt.cineratv.data.network.TriviaResolver
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.lagradost.cloudstream3.plugins.RepositoryManager
import io.github.askairt.cineratv.data.provider.BundledExtensions
import io.github.askairt.cineratv.data.provider.CloudStreamHost
import io.github.askairt.cineratv.data.provider.CloudStreamResolver
import io.github.askairt.cineratv.data.provider.LinkCache
import io.github.askairt.cineratv.data.provider.ProviderCatalog
import io.github.askairt.cineratv.data.provider.ProviderEntry
import io.github.askairt.cineratv.data.provider.ProviderHealth
import io.github.askairt.cineratv.data.provider.ProviderHealthStore
import io.github.askairt.cineratv.data.provider.ProviderPrefs
import io.github.askairt.cineratv.data.provider.ProviderRepo
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.data.settings.HeroMode
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.data.settings.KidsModePrefs
import io.github.askairt.cineratv.data.settings.SimklPrefs
import io.github.askairt.cineratv.data.stream.StreamLens
import io.github.askairt.cineratv.data.sync.SimklSyncManager
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.data.update.AppUpdateManager
import io.github.askairt.cineratv.data.update.AppUpdateParser
import io.github.askairt.cineratv.data.update.UpdateInfo
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.model.CatalogShelf
import io.github.askairt.cineratv.model.DiscoverFilters
import io.github.askairt.cineratv.model.DiscoverSourceOption
import io.github.askairt.cineratv.model.DiscoverSources
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.HomeUpNextItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.ProviderReport
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamQueryState
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.SubtitleTrack
import io.github.askairt.cineratv.player.TorrentStreamEngine
import io.github.askairt.cineratv.player.TorrentStreamState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

data class HomeUiState(
  val isLoading: Boolean = true,
  val shelves: List<CatalogShelf> = emptyList(),
  /** Up to five top picks the hero carousel cycles through. */
  val heroItems: List<MediaItem> = emptyList(),
  val featuredItem: MediaItem? = null,
  val becauseYouWatched: CatalogShelf? = null,
  val upNext: List<HomeUpNextItem> = emptyList(),
  val isLoadingPersonalized: Boolean = false,
  val errorMessage: String? = null
)

class HomeViewModel(
  private val repository: CineraRepository,
  private val simklSyncManager: SimklSyncManager? = null
) : ViewModel() {
  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  val continueWatching: StateFlow<List<WatchHistoryEntity>> =
    combine(repository.continueWatching, HomePrefs.settings) { history, settings ->
      if (settings.hideWatched) history.filterNot { it.isFinished() } else history
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val libraryItems: StateFlow<List<MediaItem>> = repository.libraryItems
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  /** Full local watch history (including finished titles) for the Library tabs. */
  val watchHistory: StateFlow<List<WatchHistoryEntity>> = repository.continueWatching
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  /** Recent direct/magnet streams stored by the launcher and player. */
  val recentStreams: StateFlow<List<RecentStreamEntity>> = repository.recentStreams
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var trendingCandidates: List<MediaItem> = emptyList()
  private var allCandidates: List<MediaItem> = emptyList()
  private var refreshJob: Job? = null
  private var personalizedJob: Job? = null

  init {
    refresh()
    viewModelScope.launch {
      HomePrefs.settings.drop(1).collect { refresh() }
    }
    viewModelScope.launch {
      KidsModePrefs.settings.drop(1).collect { refresh() }
    }
    viewModelScope.launch {
      repository.installedAddons
        .map { list -> list.map { "${it.id}:${it.enabled}:${it.catalogsJson.hashCode()}" } }
        .distinctUntilChanged()
        .drop(1)
        .collect { refresh() }
    }
  }

  fun refresh() {
    refreshJob?.cancel()
    refreshJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      try {
        // LazyColumn item keys must be unique; guard here too in case any shelf
        // source ever returns a duplicate id.
        val shelves = repository.loadHomeShelves().distinctBy { it.id }
        val settings = HomePrefs.settings.value
        trendingCandidates = shelves
          .filter { it.id == "popular_movies" || it.id == "popular_series" || it.id.startsWith("addon_") }
          .flatMap { it.items }
          .distinctBy { it.id }
        allCandidates = shelves
          .filter { it.id != "open_cinema" }
          .flatMap { it.items }
          .distinctBy { it.id }
        val heroes = buildHeroItems(settings.heroMode)
        val initialFeatured = heroes.firstOrNull() ?: pickHero(settings.heroMode)
        val anyShelfEnabled = settings.showTrending || settings.showTopRated ||
          settings.showNewReleases || settings.showGenreShelves ||
          settings.showKids || settings.showOpenCinema || settings.showAddonCatalogs
        _uiState.update {
          it.copy(
            isLoading = false,
            shelves = shelves,
            heroItems = heroes,
            featuredItem = initialFeatured ?: it.featuredItem,
            errorMessage = if (shelves.isEmpty() && anyShelfEnabled) {
              "Unable to load catalogs. Check your internet connection."
            } else {
              null
            }
          )
        }
        loadPersonalized()
      } catch (e: Throwable) {
        _uiState.update {
          it.copy(isLoading = false, errorMessage = e.message ?: "Failed to load home catalogs")
        }
      }
    }
  }

  fun onItemFocused(item: MediaItem) {
    _uiState.update { it.copy(featuredItem = item) }
  }

  /**
   * The hero carousel shows up to five titles. Trending honours the shelf order
   * so the first pill is the leading pick; Random shuffles the pool each refresh.
   */
  private fun buildHeroItems(mode: HeroMode): List<MediaItem> {
    val pool = when (mode) {
      HeroMode.RANDOM -> allCandidates
      HeroMode.TRENDING -> trendingCandidates.ifEmpty { allCandidates }
    }
    if (pool.isEmpty()) return emptyList()
    return when (mode) {
      HeroMode.TRENDING -> pool.take(HERO_SIZE)
      HeroMode.RANDOM -> pool.shuffled(Random).take(HERO_SIZE)
    }
  }

  private fun pickHero(mode: HeroMode): MediaItem? {
    val pool = when (mode) {
      HeroMode.RANDOM -> allCandidates
      HeroMode.TRENDING -> trendingCandidates.ifEmpty { allCandidates }
    }
    if (pool.isEmpty()) return null
    return when (mode) {
      HeroMode.RANDOM -> pool[Random.nextInt(pool.size)]
      HeroMode.TRENDING -> pool[0]
    }
  }

  fun toggleLibrary(item: MediaItem) {
    viewModelScope.launch {
      val currentlySaved = libraryItems.value.any { it.id == item.id }
      repository.toggleLibrary(item, currentlySaved)
    }
  }

  fun removeContinueWatching(key: String) {
    viewModelScope.launch { repository.removeWatchHistoryItem(key) }
  }

  fun markWatched(entry: WatchHistoryEntity) {
    viewModelScope.launch {
      repository.markWatchHistoryWatched(entry)
      val settings = SimklPrefs.settings.value
      if (settings.isConnected && settings.autoSyncEnabled) {
        val manager = simklSyncManager ?: return@launch
        try {
          manager.pushWatchedEntry(entry)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Throwable) {
          // Silent fire-and-forget: local watch state is already saved.
        }
      }
    }
  }

  fun removeFromLibrary(mediaId: String) {
    viewModelScope.launch { repository.removeFromLibrary(mediaId) }
  }

  fun deleteRecentStream(id: Long) {
    viewModelScope.launch { repository.deleteRecentStream(id) }
  }

  private fun loadPersonalized() {
    personalizedJob?.cancel()
    if (!HomePrefs.settings.value.showPersonalized || KidsModePrefs.isEnabled) {
      _uiState.update {
        it.copy(becauseYouWatched = null, upNext = emptyList(), isLoadingPersonalized = false)
      }
      return
    }
    personalizedJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingPersonalized = true) }
      val history = repository.continueWatching.first()
      val cinemeta = history.filter { it.mediaId.startsWith("tt") }
      val upNext = coroutineScope {
        cinemeta
          .filter { it.mediaType == MediaType.SERIES.apiValue && !it.isFinished() }
          .take(5)
          .map { entry -> async { buildUpNext(entry) } }
          .awaitAll()
          .filterNotNull()
          .distinctBy { it.mediaId }
      }
      val seed = cinemeta.firstOrNull { !it.isFinished() } ?: cinemeta.firstOrNull()
      val because = buildBecauseYouWatched(seed, cinemeta.map { it.mediaId }.toSet())
      _uiState.update {
        it.copy(
          becauseYouWatched = because,
          upNext = upNext,
          isLoadingPersonalized = false
        )
      }
    }
  }

  private suspend fun buildUpNext(entry: WatchHistoryEntity): HomeUpNextItem? {
    if (!entry.mediaId.startsWith("tt")) return null
    val detail = repository.loadDetail(MediaType.SERIES, entry.mediaId).getOrNull() ?: return null
    val ordered = detail.episodes.sortedWith(compareBy({ it.season }, { it.episode }))
    val index = ordered.indexOfFirst { it.id == entry.episodeId }
    val next = ordered.getOrNull(index + 1) ?: return null
    return HomeUpNextItem(
      mediaId = detail.id,
      mediaType = detail.type,
      seriesTitle = detail.title,
      season = next.season,
      episode = next.episode,
      episodeTitle = next.title,
      posterUrl = detail.posterUrl,
      backdropUrl = detail.backdropUrl
    )
  }

  private suspend fun buildBecauseYouWatched(
    seed: WatchHistoryEntity?,
    excludeIds: Set<String>
  ): CatalogShelf? {
    if (seed == null) return null
    val type = MediaType.fromApi(seed.mediaType)
    val detail = repository.loadDetail(type, seed.mediaId).getOrNull() ?: return null
    val genre = detail.genres.firstOrNull() ?: return null
    val items = repository.loadGenreRecommendations(genre, excludeIds + detail.id)
    if (items.isEmpty()) return null
    return CatalogShelf(
      id = "because_you_watched",
      title = "Because you watched ${detail.title}",
      subtitle = "More $genre picks",
      items = items
    )
  }

  private companion object {
    const val HERO_SIZE = 5
  }
}

private const val FINISHED_FRACTION = 0.9

private fun WatchHistoryEntity.isFinished(): Boolean =
  durationMs > 0L && positionMs >= (durationMs * FINISHED_FRACTION).toLong()

data class DiscoverUiState(
  val selectedType: MediaType = MediaType.MOVIE,
  val query: String = "",
  val selectedGenre: String = "All",
  /** Selected [DiscoverSources] key; null/"stremio" means built-in Cinemeta + OpenCinema. */
  val selectedSource: String? = null,
  val sources: List<DiscoverSourceOption> = emptyList(),
  val isLoading: Boolean = true,
  val isLoadingMore: Boolean = false,
  val canLoadMore: Boolean = true,
  val providerPage: Int = 1,
  val items: List<MediaItem> = emptyList(),
  val errorMessage: String? = null
)

class DiscoverViewModel(
  private val repository: CineraRepository,
  private val appContext: android.content.Context
) : ViewModel() {
  val genres = listOf(
    "All", "Kids", "Action", "Adventure", "Animation", "Comedy",
    "Crime", "Documentary", "Drama", DiscoverFilters.ASIAN_DRAMA_GENRE,
    "Fantasy", "Horror", "Sci-Fi", "Thriller"
  )

  private val _uiState = MutableStateFlow(DiscoverUiState())
  val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null
  private var loadMoreJob: Job? = null

  init {
    refreshSources()
    loadCatalog()
  }

  fun selectType(type: MediaType) {
    _uiState.update { it.copy(selectedType = type) }
    loadCatalog()
  }

  fun selectGenre(genre: String) {
    _uiState.update { it.copy(selectedGenre = genre, query = "") }
    loadCatalog()
  }

  fun selectSource(source: String?) {
    _uiState.update { it.copy(selectedSource = source?.takeIf { !DiscoverSources.isStremio(it) }) }
    loadCatalog()
  }

  /** Kept for callers that still select a raw CloudStream provider name. */
  fun selectProvider(provider: String?) {
    selectSource(provider?.takeIf { it.isNotBlank() }?.let { DiscoverSources.providerKey(it) })
  }

  /** Locks Discover to the Kids category and clears any source selection. */
  fun enterKidsMode() {
    val state = _uiState.value
    if (state.selectedGenre == "Kids" && state.selectedSource == null) return
    _uiState.update { it.copy(selectedGenre = "Kids", selectedSource = null) }
    loadCatalog()
  }

  /** Reloads the installed Stremio addons and CloudStream (.cs3) sources. */
  fun refreshSources() {
    viewModelScope.launch {
      runCatching {
        if (CloudStreamResolver.enabledProviders().isEmpty()) {
          CloudStreamHost.boot(appContext)
          CloudStreamHost.loadInstalled(appContext)
        }
      }
      val sources = repository.discoverSources()
      _uiState.update { state ->
        state.copy(
          sources = sources,
          selectedSource = state.selectedSource?.takeIf { key ->
            key == DiscoverSources.STREMIO_KEY || sources.any { it.key == key }
          }
        )
      }
    }
  }

  /** Kept for the old "tap to refresh" affordance. */
  fun refreshProviderFilters() = refreshSources()

  fun updateQuery(query: String) {
    _uiState.update { it.copy(query = query) }
  }

  fun submitSearch() {
    loadCatalog()
  }

  fun clearSearch() {
    _uiState.update { it.copy(query = "") }
    loadCatalog()
  }

  fun loadCatalog() {
    searchJob?.cancel()
    loadMoreJob?.cancel()
    loadMoreJob = null
    searchJob = viewModelScope.launch {
      val state = _uiState.value
      _uiState.update {
        it.copy(
          isLoading = true,
          isLoadingMore = false,
          canLoadMore = true,
          errorMessage = null
        )
      }
      val result = repository.discoverCatalog(
        type = state.selectedType,
        query = state.query,
        genre = state.selectedGenre.takeIf { it != "All" },
        source = state.selectedSource,
        providerPage = 1
      )
      result.onSuccess { items ->
        _uiState.update {
          it.copy(
            isLoading = false,
            items = items,
            providerPage = 1,
            canLoadMore = items.isNotEmpty()
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(isLoading = false, errorMessage = err.message ?: "Unable to fetch catalog")
        }
      }
    }
  }

  /** Loads the next Cinemeta/provider page and appends new titles to the grid. */
  fun loadMore() {
    val state = _uiState.value
    if (state.isLoading || state.isLoadingMore || !state.canLoadMore) return
    loadMoreJob?.cancel()
    val nextProviderPage = state.providerPage + 1
    loadMoreJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingMore = true) }
      val result = repository.discoverCatalog(
        type = state.selectedType,
        query = state.query,
        genre = state.selectedGenre.takeIf { it != "All" },
        source = state.selectedSource,
        skip = state.items.size,
        providerPage = nextProviderPage
      )
      result.onSuccess { more ->
        _uiState.update { current ->
          if (current.selectedType != state.selectedType ||
            current.selectedSource != state.selectedSource ||
            current.selectedGenre != state.selectedGenre ||
            current.query != state.query
          ) {
            current.copy(isLoadingMore = false)
          } else {
            val merged = (current.items + more).distinctBy { it.id }
            current.copy(
              isLoadingMore = false,
              items = merged,
              providerPage = nextProviderPage,
              canLoadMore = more.isNotEmpty() && merged.size > current.items.size
            )
          }
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isLoadingMore = false,
            canLoadMore = false,
            errorMessage = it.errorMessage ?: (err.message ?: "Unable to load more")
          )
        }
      }
    }
  }

}

data class DetailUiState(
  val isLoading: Boolean = true,
  val detail: MediaDetail? = null,
  val selectedSeason: Int = 1,
  val errorMessage: String? = null,
  val showStreamSheet: Boolean = false,
  val streamTargetLabel: String = "",
  val streamTargetEpisode: EpisodeItem? = null,
  val streamQuery: StreamQueryState = StreamQueryState(),
  /** Guide links ("watch on Netflix") shown on the detail page, not the picker. */
  val watchLinks: List<StreamSource> = emptyList(),
  val isLoadingWatchLinks: Boolean = false,
  /** Direct progressive trailer URL resolved from [MediaDetail.trailerYoutubeId]. */
  val trailerStreamUrl: String? = null,
  /** Similar movies/series matching the current title's genres. */
  val similarItems: List<MediaItem> = emptyList()
) {
  val isLoadingStreams: Boolean get() = streamQuery.isSearching && streamQuery.streams.isEmpty()
}

/**
 * Backs the Detail screen. Open so UI tests can supply a fake state holder
 * without touching the network or the database.
 */
open class DetailViewModel(
  private val repository: CineraRepository,
  private val simklSyncManager: SimklSyncManager? = null
) : ViewModel() {
  private val _uiState = MutableStateFlow(DetailUiState())
  open val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

  private val _isInLibrary = MutableStateFlow(false)
  open val isInLibrary: StateFlow<Boolean> = _isInLibrary.asStateFlow()

  private val _watchedEpisodeIds = MutableStateFlow<Set<String>>(emptySet())
  open val watchedEpisodeIds: StateFlow<Set<String>> = _watchedEpisodeIds.asStateFlow()

  private val _episodeProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
  open val episodeProgress: StateFlow<Map<String, Float>> = _episodeProgress.asStateFlow()

  private var libraryCollectJob: Job? = null
  private var watchedCollectJob: Job? = null
  private var watchLinksJob: Job? = null
  private var trailerJob: Job? = null
  private var castPortraitsJob: Job? = null
  private var similarJob: Job? = null
  private var providerName: String? = null

  private fun observeWatchedEpisodes(mediaId: String) {
    watchedCollectJob?.cancel()
    watchedCollectJob = viewModelScope.launch {
      repository.continueWatching.collect { entries ->
        val matching = entries.filter { it.mediaId == mediaId && !it.episodeId.isNullOrBlank() }
        _watchedEpisodeIds.value = matching
          .filter { it.isFinished() }
          .mapNotNull { it.episodeId }
          .toSet()
        _episodeProgress.value = matching
          .filter { !it.isFinished() && it.positionMs > 3_000L && it.durationMs > 0L }
          .associate { entry ->
            entry.episodeId!! to (entry.positionMs.toFloat() / entry.durationMs.toFloat())
              .coerceIn(0.02f, 0.99f)
          }
      }
    }
  }

  open fun load(type: MediaType, id: String) {
    providerName = null
    libraryCollectJob?.cancel()
    watchLinksJob?.cancel()
    observeWatchedEpisodes(id)
    libraryCollectJob = viewModelScope.launch {
      repository.observeIsInLibrary(id).collect { saved ->
        _isInLibrary.value = saved
      }
    }

    viewModelScope.launch {
      _uiState.value = DetailUiState(isLoading = true)
      repository.loadDetail(type, id)
        .onSuccess { detail ->
          val seasons = detail.episodes.map { it.season }.filter { it > 0 }.distinct().sorted()
          val defaultSeason = seasons.firstOrNull() ?: detail.episodes.firstOrNull()?.season ?: 1
          _uiState.update {
            it.copy(isLoading = false, detail = detail, selectedSeason = defaultSeason)
          }
          loadWatchLinks(detail)
          loadTrailer(detail)
          loadCastPortraits(detail)
          loadSimilarTitles(detail)
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load details")
          }
        }
    }
  }

  /** Loads a title straight from an installed CloudStream plugin. */
  open fun loadProvider(provider: String, url: String) {
    providerName = provider
    libraryCollectJob?.cancel()
    watchedCollectJob?.cancel()
    watchLinksJob?.cancel()
    _isInLibrary.value = false
    _watchedEpisodeIds.value = emptySet()
    _episodeProgress.value = emptyMap()
    viewModelScope.launch {
      _uiState.value = DetailUiState(isLoading = true)
      repository.loadProviderDetail(provider, url)
        .onSuccess { detail ->
          observeWatchedEpisodes(detail.id)
          val seasons = detail.episodes.map { it.season }.filter { it > 0 }.distinct().sorted()
          val defaultSeason = seasons.firstOrNull() ?: detail.episodes.firstOrNull()?.season ?: 1
          _uiState.update {
            it.copy(isLoading = false, detail = detail, selectedSeason = defaultSeason)
          }
          loadTrailer(detail)
          loadCastPortraits(detail)
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoading = false,
              errorMessage = err.message ?: "$provider could not load this title"
            )
          }
        }
    }
  }

  /**
   * Guide links are loaded separately from the stream picker so they can be shown
   * on the title page without the user opening the picker first. A guide addon
   * that is missing, disabled or slow simply contributes nothing: watch links are
   * a bonus, never a reason for the detail page to fail.
   */
  private fun loadWatchLinks(detail: MediaDetail) {
    // Guide addons are keyed by IMDb id; the built-in open catalogue cannot have
    // a "where to watch" answer, so do not flash a loading row for it.
    if (!detail.id.startsWith("tt")) return
    watchLinksJob?.cancel()
    watchLinksJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingWatchLinks = true, watchLinks = emptyList()) }
      val links = try {
        repository.queryWatchLinks(detail.type, detail.id)
      } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
      } catch (_: Throwable) {
        emptyList()
      }
      _uiState.update { it.copy(isLoadingWatchLinks = false, watchLinks = links) }
    }
  }

  /**
   * Resolves the Cinemeta YouTube trailer into a direct progressive stream in
   * the background. Failures are silent: the detail hero simply keeps the Ken
   * Burns backdrop. Nothing is resolved when the user turned auto-play off.
   */
  private fun loadTrailer(detail: MediaDetail) {
    trailerJob?.cancel()
    val youtubeId = detail.trailerYoutubeId
    if (!HomePrefs.settings.value.autoPlayTrailers || youtubeId.isNullOrBlank()) {
      _uiState.update { it.copy(trailerStreamUrl = null) }
      return
    }
    trailerJob = viewModelScope.launch {
      val url = try {
        TrailerStreamResolver.resolveYoutubeTrailer(youtubeId)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Throwable) {
        null
      }
      _uiState.update { it.copy(trailerStreamUrl = url) }
    }
  }

  private fun loadCastPortraits(detail: MediaDetail) {
    castPortraitsJob?.cancel()
    val baseMembers = detail.castMembers.ifEmpty {
      detail.cast.map { io.github.askairt.cineratv.model.CastMember(name = it) }
    }
    val canEnrichCredits = detail.id.startsWith("tt")
    if (!canEnrichCredits && baseMembers.none { it.photoUrl.isNullOrBlank() }) return

    castPortraitsJob = viewModelScope.launch {
      val enrichedCredits = if (canEnrichCredits) {
        try {
          CreditsEnricher.fetchCredits(detail.id, detail.type)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Throwable) {
          null
        }
      } else {
        null
      }

      // Preserve Cinemeta's top-billed ordering, filling roles/photos from
      // enriched credits and then appending the rest of the full cast list.
      val mergedMap = LinkedHashMap<String, CastMember>()
      baseMembers.forEach { member ->
        mergedMap.putIfAbsent(member.name.lowercase(), member)
      }
      enrichedCredits?.castMembers?.forEach { extra ->
        val key = extra.name.lowercase()
        val existing = mergedMap[key]
        if (existing == null) {
          mergedMap[key] = extra
        } else {
          mergedMap[key] = existing.copy(
            character = existing.character ?: extra.character,
            photoUrl = existing.photoUrl ?: extra.photoUrl
          )
        }
      }
      val mergedMembers = mergedMap.values.toList()
      val mergedDirectors = (detail.directors + enrichedCredits?.directors.orEmpty())
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }
      val mergedProducers = (detail.producers + enrichedCredits?.producers.orEmpty())
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }

      // Publish enriched cast + director/producer names immediately before
      // running Wikipedia portrait fallbacks for any remaining missing photos.
      _uiState.update { state ->
        val current = state.detail
        if (current != null && current.id == detail.id) {
          state.copy(
            detail = current.copy(
              cast = mergedMembers.map { it.name },
              castMembers = mergedMembers,
              directors = mergedDirectors,
              producers = mergedProducers
            )
          )
        } else {
          state
        }
      }

      if (mergedMembers.none { it.photoUrl.isNullOrBlank() }) return@launch

      val withPortraits = coroutineScope {
        mergedMembers.mapIndexed { index, member ->
          async {
            if (!member.photoUrl.isNullOrBlank() || index >= 30) {
              member
            } else {
              val url = try {
                CastPortraitResolver.resolvePortraitUrl(member.name)
              } catch (cancelled: CancellationException) {
                throw cancelled
              } catch (_: Throwable) {
                null
              }
              if (url != null) member.copy(photoUrl = url) else member
            }
          }
        }.awaitAll()
      }
      _uiState.update { state ->
        val current = state.detail
        if (current != null && current.id == detail.id) {
          state.copy(detail = current.copy(castMembers = withPortraits))
        } else {
          state
        }
      }
    }
  }

  private fun loadSimilarTitles(detail: MediaDetail) {
    similarJob?.cancel()
    if (detail.genres.isEmpty()) return
    similarJob = viewModelScope.launch {
      val items = try {
        repository.loadSimilarTitles(
          type = detail.type,
          genres = detail.genres,
          excludeId = detail.id
        )
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Throwable) {
        emptyList()
      }
      _uiState.update { state ->
        val current = state.detail
        if (current != null && current.id == detail.id) {
          state.copy(similarItems = items)
        } else {
          state
        }
      }
    }
  }

  override fun onCleared() {
    super.onCleared()
    watchedCollectJob?.cancel()
    watchLinksJob?.cancel()
    trailerJob?.cancel()
    castPortraitsJob?.cancel()
    similarJob?.cancel()
  }

  open fun selectSeason(season: Int) {
    _uiState.update { it.copy(selectedSeason = season) }
  }

  open fun toggleLibrary() {
    val detail = _uiState.value.detail ?: return
    viewModelScope.launch {
      repository.toggleLibrary(detail, _isInLibrary.value)
    }
  }

  open fun markEpisodeWatched(episode: EpisodeItem) {
    val detail = _uiState.value.detail ?: return
    viewModelScope.launch {
      val entry = WatchHistoryEntity(
        key = episode.id,
        mediaId = detail.id,
        mediaType = detail.type.apiValue,
        episodeId = episode.id,
        title = detail.title,
        subtitle = "S${episode.season}E${episode.episode} • ${episode.title}",
        posterUrl = detail.posterUrl,
        backdropUrl = episode.thumbnailUrl ?: detail.backdropUrl,
        streamUrl = null,
        magnetUri = null,
        fileIdx = null,
        positionMs = 1L,
        durationMs = 1L,
        updatedAt = System.currentTimeMillis()
      )
      repository.upsertWatchHistoryEntry(entry)
      val settings = SimklPrefs.settings.value
      if (settings.isConnected && settings.autoSyncEnabled) {
        val manager = simklSyncManager ?: return@launch
        try {
          manager.pushWatchedEntry(entry)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Throwable) {
          // Local watch state is already persisted.
        }
      }
    }
  }

  open fun unmarkEpisodeWatched(episodeId: String) {
    viewModelScope.launch {
      repository.removeWatchHistoryItem(episodeId)
    }
  }

  open fun openStreamPickerForMovie() {
    val detail = _uiState.value.detail ?: return
    fetchStreams(detail.type, detail.id, detail.title, null)
  }

  open fun openStreamPickerForEpisode(episode: EpisodeItem) {
    val detail = _uiState.value.detail ?: return
    val label = "S${episode.season}E${episode.episode} • ${episode.title}"
    fetchStreams(detail.type, episode.id, label, episode)
  }

  open fun dismissStreamPicker() {
    _uiState.update { it.copy(showStreamSheet = false) }
  }

  private var streamJob: Job? = null

  private fun fetchStreams(
    type: MediaType,
    targetId: String,
    targetLabel: String,
    episode: EpisodeItem?
  ) {
    streamJob?.cancel()
    streamJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          showStreamSheet = true,
          streamTargetLabel = targetLabel,
          streamTargetEpisode = episode,
          streamQuery = StreamQueryState()
        )
      }
      val detail = _uiState.value.detail
      val provider = providerName
      val providerData = if (provider != null) {
        if (episode != null) episode.id else detail?.providerDataUrl
      } else {
        null
      }
      if (provider != null && !providerData.isNullOrBlank()) {
        repository.queryProviderStreamsProgressively(
          providerName = provider,
          dataUrl = providerData,
          title = detail?.title.orEmpty(),
          year = detail?.releaseInfo.orEmpty(),
          season = episode?.season,
          episode = episode?.episode
        ).collect { snapshot ->
          _uiState.update { it.copy(streamQuery = snapshot) }
        }
      } else if (provider != null) {
        _uiState.update {
          it.copy(
            streamQuery = StreamQueryState(
              finished = true,
              errors = listOf("This provider title has no episode payload to resolve")
            )
          )
        }
      } else {
        repository.queryStreamsProgressively(
          type = type,
          mediaOrEpisodeId = targetId,
          // Extension providers search by title and need the year to reject sequels
          // and same-name remakes, so both travel with the request.
          title = detail?.title.orEmpty(),
          year = detail?.releaseInfo.orEmpty(),
          season = episode?.season,
          episode = episode?.episode
        ).collect { snapshot ->
          _uiState.update { it.copy(streamQuery = snapshot) }
        }
      }
    }
  }

  open fun buildPlaybackRequest(stream: StreamSource): PlaybackRequest? {
    val detail = _uiState.value.detail ?: return null
    val episode = _uiState.value.streamTargetEpisode
    val resolvedLogo = detail.logoUrl ?: if (detail.id.startsWith("tt")) {
      "https://images.metahub.space/logo/medium/${detail.id}/img"
    } else {
      null
    }
    return PlaybackRequest(
      title = detail.title,
      subtitle = if (episode != null) {
        "S${episode.season}E${episode.episode} • ${episode.title}"
      } else {
        stream.title
      },
      mediaId = detail.id,
      mediaType = detail.type,
      episodeId = episode?.id,
      posterUrl = detail.posterUrl,
      backdropUrl = detail.backdropUrl,
      logoUrl = resolvedLogo,
      streamUrl = if (stream.kind == StreamKind.DIRECT_HTTP) stream.url else null,
      magnetUri = if (stream.kind == StreamKind.MAGNET_OR_TORRENT) stream.magnetUri else null,
      fileIdx = stream.fileIdx,
      headers = stream.headers,
      providerName = stream.providerName,
      addonName = stream.addonName,
      releaseYear = detail.releaseInfo,
      detailProviderName = detail.providerName,
      detailProviderUrl = detail.providerUrl,
      container = stream.container
    )
  }
}

data class AddonsUiState(
  val manifestInput: String = "",
  val collectionUrlInput: String = "",
  val collectionJsonInput: String = "",
  val isInstalling: Boolean = false,
  val isLoadingCollection: Boolean = false,
  val curatedDirectory: List<AddonDirectoryItem> = emptyList(),
  val importedCollection: List<AddonDirectoryItem> = emptyList(),
  // Online Stremio addon catalogue (stremio-addons.net)
  val onlineCatalogItems: List<AddonDirectoryItem> = emptyList(),
  val isLoadingOnlineCatalog: Boolean = false,
  val onlineCatalogMessage: String? = null,
  val onlineCatalogError: Boolean = false,
  val onlineCatalogQuery: String = "",
  val onlineCatalogCategory: String = "All",
  val onlineCatalogType: String = "All",
  val onlineCatalogPageSize: Int = 40,
  val statusMessage: String? = null,
  val isError: Boolean = false,
  val cacheSizeBytes: Long = 0L,
  // CloudStream extension providers
  val isLoadingProviders: Boolean = false,
  val providers: List<ProviderEntry> = emptyList(),
  val repositories: List<ProviderRepo> = emptyList(),
  val repoInput: String = "",
  val providerBusyName: String? = null,
  val providerMessage: String? = null,
  val providerError: Boolean = false,
  /** Registered-and-enabled providers, i.e. what the stream picker will actually query. */
  val activeProviderCount: Int = 0,
  /** Filters the available list; a 753-entry catalogue is unusable without it. */
  val providerQuery: String = "",
  /** How many available providers are currently materialised in the UI. */
  val providerPageSize: Int = 40,
  /** Provider currently running the lightweight Test action on the Sources screen. */
  val providerTestingName: String? = null,
  // Stream picker limits
  /** Empty means the user has not restricted quality; UI shows all chips on. */
  val allowedQualities: Set<String> = emptySet(),
  /** 0 means unlimited. */
  val maxPerQuality: Int = 0,
  val streamSortOrder: StreamSortOrder = StreamSortOrder.QUALITY,
  /** Provider/content pairs currently held by the in-memory [LinkCache]. */
  val linkCacheEntries: Int = 0,
  // In-app update from GitHub releases
  val currentVersion: String = BuildConfig.VERSION_NAME,
  val isCheckingUpdate: Boolean = false,
  val updateInfo: UpdateInfo? = null,
  val updateAvailable: Boolean = false,
  val updateForced: Boolean = false,
  val showUpdateDialog: Boolean = false,
  val isDownloadingUpdate: Boolean = false,
  val updateBytesDone: Long = 0L,
  val updateBytesTotal: Long = 0L,
  /** True once an APK is downloaded and can be handed to the installer. */
  val updateReadyToInstall: Boolean = false,
  val updateMessage: String? = null,
  val updateError: Boolean = false,
  // Simkl account sync
  val simklClientIdInput: String = "",
  val simklPin: SimklPinChallenge? = null,
  val simklPolling: Boolean = false,
  val simklSyncing: Boolean = false,
  val simklMessage: String? = null,
  val simklError: Boolean = false,
  // Backup & restore (Settings > Storage & Updates)
  val isBackupBusy: Boolean = false,
  val backupMessage: String? = null,
  val backupError: Boolean = false,
  /** Set after a file is read and validated; the UI shows a confirmation dialog. */
  val pendingBackupImport: BackupImportPreview? = null,
  /** Bumped after each successful restore so the Settings pane reloads local state. */
  val backupRestoreRevision: Int = 0
)

class AddonsAndMagnetViewModel(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine,
  private val appContext: android.content.Context,
  private val simklClient: SimklClient? = null,
  private val simklSyncManager: SimklSyncManager? = null
) : ViewModel() {

  val installedAddons: StateFlow<List<InstalledAddonEntity>> = repository.installedAddons
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentStreams: StateFlow<List<RecentStreamEntity>> = repository.recentStreams
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val providerHealth: StateFlow<Map<String, ProviderHealth>> = ProviderHealthStore.health

  private var simklPollJob: Job? = null

  private val _uiState = MutableStateFlow(
    AddonsUiState(
      curatedDirectory = repository.getCuratedLegalAddonDirectory(),
      allowedQualities = StreamPrefs.allowedQualities() ?: emptySet(),
      maxPerQuality = StreamPrefs.maxPerQuality(),
      streamSortOrder = StreamPrefs.sortOrder(),
      simklClientIdInput = SimklPrefs.settings.value.clientId
    )
  )
  val uiState: StateFlow<AddonsUiState> = _uiState.asStateFlow()

  init {
    refreshCacheSize()
  }

  // --- Simkl account sync ---

  fun updateSimklClientId(value: String) {
    SimklPrefs.setClientId(value)
    _uiState.update {
      it.copy(simklClientIdInput = value, simklMessage = null, simklError = false)
    }
  }

  fun startSimklPinLogin() {
    simklPollJob?.cancel()
    val client = simklClient
    val rawClientId = _uiState.value.simklClientIdInput
      .ifBlank { SimklPrefs.settings.value.clientId }
      .trim()
    if (rawClientId.isBlank()) {
      _uiState.update {
        it.copy(
          simklPolling = false,
          simklPin = null,
          simklMessage = "Enter your Simkl client_id first.",
          simklError = true
        )
      }
      return
    }
    if (client == null) {
      _uiState.update {
        it.copy(
          simklPolling = false,
          simklPin = null,
          simklMessage = "Simkl is unavailable in this build.",
          simklError = true
        )
      }
      return
    }
    SimklPrefs.setClientId(rawClientId)
    _uiState.update {
      it.copy(
        simklClientIdInput = rawClientId,
        simklPolling = true,
        simklPin = null,
        simklMessage = "Requesting Simkl PIN…",
        simklError = false
      )
    }

    simklPollJob = viewModelScope.launch {
      val challenge = withContext(Dispatchers.IO) { client.requestPin(rawClientId) }
        .getOrElse { err ->
          _uiState.update {
            it.copy(
              simklPolling = false,
              simklPin = null,
              simklMessage = err.message ?: "Could not request Simkl PIN",
              simklError = true
            )
          }
          return@launch
        }
      _uiState.update {
        it.copy(
          simklPin = challenge,
          simklMessage = "Open ${challenge.verificationUrl} and enter the code above.",
          simklError = false
        )
      }

      val intervalMs = challenge.intervalSec.coerceAtLeast(1L) * 1000L
      val deadlineMs = System.currentTimeMillis() +
        challenge.expiresInSec.coerceAtLeast(30L) * 1000L
      while (isActive && System.currentTimeMillis() < deadlineMs) {
        delay(intervalMs)
        val poll = withContext(Dispatchers.IO) {
          client.pollPin(rawClientId, challenge.userCode)
        }.getOrElse { err ->
          _uiState.update {
            it.copy(
              simklPolling = false,
              simklPin = null,
              simklMessage = err.message ?: "Simkl polling failed",
              simklError = true
            )
          }
          return@launch
        }
        when (poll) {
          is SimklPinPollResult.Pending -> Unit
          is SimklPinPollResult.Approved -> {
            val accountName = withContext(Dispatchers.IO) {
              client.fetchUserSettings(rawClientId, poll.accessToken)
                .getOrNull()
                ?.accountName
            }?.takeIf { it.isNotBlank() } ?: "Simkl account"
            SimklPrefs.saveAuth(
              accessToken = poll.accessToken,
              refreshToken = "",
              accountName = accountName
            )
            _uiState.update {
              it.copy(
                simklPolling = false,
                simklPin = null,
                simklMessage = "Connected to Simkl as $accountName",
                simklError = false
              )
            }
            return@launch
          }
          is SimklPinPollResult.Error -> {
            _uiState.update {
              it.copy(
                simklPolling = false,
                simklPin = null,
                simklMessage = poll.message.ifBlank { "Simkl login failed" },
                simklError = true
              )
            }
            return@launch
          }
        }
      }
      _uiState.update {
        it.copy(
          simklPolling = false,
          simklPin = null,
          simklMessage = "Simkl login timed out. Try again.",
          simklError = true
        )
      }
    }
  }

  fun cancelSimklPinLogin() {
    simklPollJob?.cancel()
    simklPollJob = null
    _uiState.update {
      it.copy(
        simklPolling = false,
        simklPin = null,
        simklMessage = "Simkl login cancelled.",
        simklError = false
      )
    }
  }

  fun syncSimklNow() {
    val manager = simklSyncManager
    if (manager == null) {
      _uiState.update {
        it.copy(
          simklSyncing = false,
          simklMessage = "Simkl is unavailable in this build.",
          simklError = true
        )
      }
      return
    }
    if (!SimklPrefs.settings.value.isConnected) {
      _uiState.update {
        it.copy(simklMessage = "Connect Simkl first.", simklError = true)
      }
      return
    }
    if (_uiState.value.simklSyncing) return
    viewModelScope.launch {
      _uiState.update { it.copy(simklSyncing = true, simklMessage = null, simklError = false) }
      val result = withContext(Dispatchers.IO) { manager.syncNow() }
      result.onSuccess { summary ->
        _uiState.update {
          it.copy(simklSyncing = false, simklMessage = summary, simklError = false)
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            simklSyncing = false,
            simklMessage = err.message ?: "Simkl sync failed",
            simklError = true
          )
        }
      }
    }
  }

  fun setSimklAutoSync(enabled: Boolean) {
    SimklPrefs.setAutoSync(enabled)
  }

  fun disconnectSimkl() {
    simklPollJob?.cancel()
    simklPollJob = null
    SimklPrefs.disconnect()
    _uiState.update {
      it.copy(
        simklPolling = false,
        simklPin = null,
        simklMessage = "Disconnected from Simkl.",
        simklError = false
      )
    }
  }

  fun updateManifestInput(value: String) {
    _uiState.update { it.copy(manifestInput = value, statusMessage = null, isError = false) }
  }

  fun updateCollectionUrlInput(value: String) {
    _uiState.update { it.copy(collectionUrlInput = value, statusMessage = null, isError = false) }
  }

  fun updateCollectionJsonInput(value: String) {
    _uiState.update { it.copy(collectionJsonInput = value, statusMessage = null, isError = false) }
  }

  fun loadSampleJsonTemplate() {
    _uiState.update {
      it.copy(
        collectionJsonInput = repository.getSampleCollectionJsonTemplate(),
        statusMessage = "Sample JSON config template loaded. Edit URLs or click Parse JSON.",
        isError = false
      )
    }
  }

  fun exportInstalledToJsonEditor() {
    val exported = repository.exportInstalledAddonsJson(installedAddons.value)
    _uiState.update {
      it.copy(
        collectionJsonInput = exported,
        statusMessage = "Exported ${installedAddons.value.size} installed addon(s) into the JSON editor.",
        isError = false
      )
    }
  }

  fun parsePastedJsonCollection() {
    val raw = _uiState.value.collectionJsonInput
    repository.parseAddonCollectionJson(raw)
      .onSuccess { items ->
        _uiState.update {
          it.copy(
            importedCollection = items,
            statusMessage = if (items.isEmpty()) {
              "No valid manifest URLs found in JSON."
            } else {
              "Loaded ${items.size} addon(s) from JSON config. Select any to install."
            },
            isError = items.isEmpty()
          )
        }
      }
      .onFailure { err ->
        _uiState.update {
          it.copy(
            statusMessage = "JSON parse error: ${err.message ?: "Invalid format"}",
            isError = true
          )
        }
      }
  }

  fun fetchCollectionFromUrl() {
    val url = _uiState.value.collectionUrlInput.trim()
    if (url.isBlank()) {
      _uiState.update { it.copy(statusMessage = "Enter a remote JSON collection URL.", isError = true) }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingCollection = true, statusMessage = null, isError = false) }
      repository.loadAddonCollectionFromUrl(url)
        .onSuccess { items ->
          _uiState.update {
            it.copy(
              isLoadingCollection = false,
              importedCollection = items,
              statusMessage = if (items.isEmpty()) {
                "No addons found in remote JSON file."
              } else {
                "Fetched ${items.size} addon(s) from remote JSON collection."
              },
              isError = items.isEmpty()
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingCollection = false,
              statusMessage = "Failed to load JSON collection: ${err.message ?: "Network error"}",
              isError = true
            )
          }
        }
    }
  }

  fun installAddon(explicitUrl: String? = null) {
    val url = (explicitUrl ?: _uiState.value.manifestInput).trim()
    if (url.isBlank()) {
      _uiState.update { it.copy(statusMessage = "Enter a valid Stremio addon manifest URL.", isError = true) }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isInstalling = true, statusMessage = null, isError = false) }
      repository.installAddon(url)
        .onSuccess { manifest ->
          _uiState.update {
            it.copy(
              manifestInput = if (explicitUrl == null) "" else it.manifestInput,
              isInstalling = false,
              statusMessage = "Installed ${manifest.name} v${manifest.version}",
              isError = false
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isInstalling = false,
              statusMessage = "Could not load manifest: ${err.message ?: "Invalid URL"}",
              isError = true
            )
          }
        }
    }
  }

  // --- Online Stremio addon catalogue (stremio-addons.net) ---

  fun loadOnlineAddonCatalog(force: Boolean = false) {
    val state = _uiState.value
    if (state.isLoadingOnlineCatalog) return
    if (!force && state.onlineCatalogItems.isNotEmpty()) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isLoadingOnlineCatalog = true,
          onlineCatalogMessage = null,
          onlineCatalogError = false
        )
      }
      repository.loadStremioAddonsCatalog()
        .onSuccess { items ->
          _uiState.update {
            it.copy(
              isLoadingOnlineCatalog = false,
              onlineCatalogItems = items,
              onlineCatalogPageSize = ONLINE_CATALOG_PAGE_SIZE,
              onlineCatalogMessage = if (items.isEmpty()) {
                "stremio-addons.net returned no addons."
              } else {
                "Loaded ${items.size} addon(s) from stremio-addons.net"
              },
              onlineCatalogError = items.isEmpty()
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingOnlineCatalog = false,
              onlineCatalogMessage = "Could not load stremio-addons.net catalog: ${err.message ?: "Network error"}",
              onlineCatalogError = true
            )
          }
        }
    }
  }

  fun updateOnlineCatalogQuery(value: String) {
    _uiState.update { it.copy(onlineCatalogQuery = value, onlineCatalogPageSize = ONLINE_CATALOG_PAGE_SIZE) }
  }

  fun setOnlineCatalogCategory(category: String) {
    _uiState.update { it.copy(onlineCatalogCategory = category, onlineCatalogPageSize = ONLINE_CATALOG_PAGE_SIZE) }
  }

  fun setOnlineCatalogType(type: String) {
    _uiState.update { it.copy(onlineCatalogType = type, onlineCatalogPageSize = ONLINE_CATALOG_PAGE_SIZE) }
  }

  fun showMoreOnlineCatalog() {
    _uiState.update { it.copy(onlineCatalogPageSize = it.onlineCatalogPageSize + ONLINE_CATALOG_PAGE_SIZE) }
  }

  fun installAllFromImportedCollection() {
    val list = _uiState.value.importedCollection
    if (list.isEmpty()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isInstalling = true, statusMessage = "Installing ${list.size} addon(s)…", isError = false) }
      var installedCount = 0
      var failedCount = 0
      list.forEach { item ->
        repository.installAddon(item.manifestUrl)
          .onSuccess { installedCount++ }
          .onFailure { failedCount++ }
      }
      _uiState.update {
        it.copy(
          isInstalling = false,
          statusMessage = if (failedCount == 0) {
            "Installed all $installedCount addon(s) from collection."
          } else {
            "Installed $installedCount addon(s); $failedCount failed to load."
          },
          isError = installedCount == 0 && failedCount > 0
        )
      }
    }
  }

  fun toggleAddon(id: String, enabled: Boolean) {
    viewModelScope.launch { repository.setAddonEnabled(id, enabled) }
  }

  fun removeAddon(id: String) {
    viewModelScope.launch { repository.removeAddon(id) }
  }

  fun recordDirectStream(label: String, uri: String) {
    viewModelScope.launch { repository.recordRecentStream(label, uri) }
  }

  fun deleteRecentStream(id: Long) {
    viewModelScope.launch { repository.deleteRecentStream(id) }
  }

  fun refreshCacheSize() {
    viewModelScope.launch(Dispatchers.IO) {
      val size = torrentEngine.getCacheSizeBytes()
      _uiState.update { it.copy(cacheSizeBytes = size) }
    }
  }

  fun clearTorrentCache() {
    viewModelScope.launch(Dispatchers.IO) {
      val size = torrentEngine.clearCache()
      _uiState.update {
        it.copy(cacheSizeBytes = size, statusMessage = "Torrent stream cache cleared.", isError = false)
      }
    }
  }

  // --- Backup & restore ---

  private val backupManager: BackupManager by lazy {
    val app = appContext.applicationContext
    val container = (app as? CineraApplication)?.container
    BackupManager(
      context = app,
      database = container?.database ?: CineraDatabase.getInstance(app),
      onSettingsRestored = { container?.reloadAfterRestore() }
    )
  }

  /** Snapshot whose preview is currently waiting for confirmation. */
  private var pendingBackupSnapshot: BackupSnapshot? = null

  fun onBackupExportCancelled() {
    _uiState.update {
      it.copy(backupMessage = "Export cancelled. No file was written.", backupError = false)
    }
  }

  fun onBackupImportCancelled() {
    _uiState.update {
      it.copy(backupMessage = "Import cancelled. Nothing was changed.", backupError = false)
    }
  }

  /**
   * Writes a snapshot to the document URI returned by the system "save as"
   * picker. Uses the app's ContentResolver, so no storage permission is needed.
   */
  fun exportBackup(uri: android.net.Uri) {
    if (_uiState.value.isBackupBusy) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(isBackupBusy = true, backupMessage = "Writing backup…", backupError = false)
      }
      val result = runCatching {
        withContext(Dispatchers.IO) {
          // Encode before opening the destination so a failure cannot truncate
          // a file the user chose to overwrite.
          val bytes = backupManager.exportBytes(BuildConfig.VERSION_NAME)
          val output = appContext.contentResolver.openOutputStream(uri, "wt")
            ?: throw java.io.IOException("Could not open the selected file for writing.")
          output.use {
            it.write(bytes)
            it.flush()
          }
        }
      }
      _uiState.update { state ->
        if (result.isSuccess) {
          state.copy(
            isBackupBusy = false,
            backupMessage = "Backup saved. It includes settings, library, watch history, " +
              "add-ons, recent streams and cast pairings; Kids Mode and Simkl were not included.",
            backupError = false
          )
        } else {
          state.copy(
            isBackupBusy = false,
            backupMessage = "Export failed: ${backupErrorMessage(result.exceptionOrNull())}",
            backupError = true
          )
        }
      }
    }
  }

  /**
   * Reads and validates the document URI returned by the system file picker and
   * exposes a preview for confirmation. Malformed or incompatible files are
   * rejected here, before anything on the device is touched.
   */
  fun prepareBackupImport(uri: android.net.Uri) {
    if (_uiState.value.isBackupBusy) return
    pendingBackupSnapshot = null
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isBackupBusy = true,
          backupMessage = "Reading backup…",
          backupError = false,
          pendingBackupImport = null
        )
      }
      val result = runCatching {
        withContext(Dispatchers.IO) {
          val displayName = queryBackupDisplayName(uri)
          val input = appContext.contentResolver.openInputStream(uri)
            ?: throw java.io.IOException("Could not open the selected file.")
          val snapshot = input.use { backupManager.readImport(it) }
          snapshot to displayName
        }
      }
      result.onSuccess { (snapshot, displayName) ->
        pendingBackupSnapshot = snapshot
        _uiState.update {
          it.copy(
            isBackupBusy = false,
            backupMessage = null,
            backupError = false,
            pendingBackupImport = snapshot.toPreview(displayName)
          )
        }
      }.onFailure { error ->
        pendingBackupSnapshot = null
        _uiState.update {
          it.copy(
            isBackupBusy = false,
            backupMessage = if (error is BackupFormatException) {
              backupErrorMessage(error)
            } else {
              "Import failed: ${backupErrorMessage(error)}"
            },
            backupError = true,
            pendingBackupImport = null
          )
        }
      }
    }
  }

  /** Applies the validated snapshot from the confirmation dialog. */
  fun confirmBackupImport() {
    if (_uiState.value.isBackupBusy) return
    val snapshot = pendingBackupSnapshot
    if (snapshot == null) {
      _uiState.update {
        it.copy(
          pendingBackupImport = null,
          backupMessage = "No backup is waiting to be restored. Pick the file again.",
          backupError = true
        )
      }
      return
    }
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isBackupBusy = true,
          pendingBackupImport = null,
          backupMessage = "Restoring backup…",
          backupError = false
        )
      }
      val result = runCatching { backupManager.applyRestore(snapshot) }
      pendingBackupSnapshot = null
      result.onSuccess {
        refreshAfterRestore()
        _uiState.update {
          it.copy(
            isBackupBusy = false,
            backupMessage = "Backup restored. Settings, library, watch history, add-ons, " +
              "recent streams and cast pairings were replaced.",
            backupError = false,
            backupRestoreRevision = it.backupRestoreRevision + 1
          )
        }
      }.onFailure { error ->
        _uiState.update {
          it.copy(
            isBackupBusy = false,
            backupMessage = if (error is BackupRestoreException) {
              backupErrorMessage(error)
            } else {
              "Restore failed: ${backupErrorMessage(error)}"
            },
            backupError = true
          )
        }
      }
    }
  }

  fun cancelBackupImport() {
    if (_uiState.value.isBackupBusy) return
    pendingBackupSnapshot = null
    _uiState.update { it.copy(pendingBackupImport = null) }
  }

  /**
   * Refreshes ViewModel-held copies of restored settings. Theme/Home/Player/
   * provider state is reattached by `AppContainer.reloadAfterRestore()`; Room
   * flows (library, history, add-ons, recent streams) invalidate on commit.
   */
  private fun refreshAfterRestore() {
    _uiState.update { state ->
      state.copy(
        allowedQualities = StreamPrefs.allowedQualities() ?: emptySet(),
        maxPerQuality = StreamPrefs.maxPerQuality(),
        streamSortOrder = StreamPrefs.sortOrder(),
        providers = state.providers.map {
          it.copy(enabled = ProviderPrefs.isEnabledByName(it.displayName))
        },
        activeProviderCount = CloudStreamResolver.enabledProviders().size
      )
    }
    refreshLinkCacheStats()
    refreshCacheSize()
  }

  private fun backupErrorMessage(error: Throwable?): String = when (error) {
    is BackupFormatException ->
      error.message ?: "This file is not a valid Cinera TV backup."
    is BackupRestoreException ->
      error.message ?: "Restore failed."
    else ->
      error?.message?.takeIf { it.isNotBlank() } ?: "Unexpected error."
  }

  private fun queryBackupDisplayName(uri: android.net.Uri): String? = runCatching {
    appContext.contentResolver.query(
      uri,
      arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
      null,
      null,
      null
    )?.use { cursor ->
      if (!cursor.moveToFirst()) return@use null
      val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
      if (index < 0) null else cursor.getString(index)?.takeIf { it.isNotBlank() }
    }
  }.getOrNull()

  // --- In-app update from GitHub releases ---

  private val updateManager: AppUpdateManager by lazy { AppUpdateManager(appContext) }
  private var downloadedUpdateFile: java.io.File? = null
  private var updateChecked = false

  private fun updatePrefs() =
    appContext.getSharedPreferences("cinera_prefs", android.content.Context.MODE_PRIVATE)

  private fun isUpdateSnoozed(version: String): Boolean {
    val prefs = updatePrefs()
    val snoozedVersion = prefs.getString(KEY_DEFERRED_UPDATE_VERSION, null) ?: return false
    if (snoozedVersion != version) return false
    val snoozedAt = prefs.getLong(KEY_DEFERRED_UPDATE_AT, 0L)
    val elapsed = System.currentTimeMillis() - snoozedAt
    return elapsed in 0L until UPDATE_SNOOZE_MS
  }

  private fun snoozeUpdate(version: String) {
    updatePrefs().edit()
      .putString(KEY_DEFERRED_UPDATE_VERSION, version)
      .putLong(KEY_DEFERRED_UPDATE_AT, System.currentTimeMillis())
      .apply()
  }

  /** Checks GitHub for a newer release. Runs without a message when [manual] is false. */
  fun checkForUpdates(manual: Boolean = true) {
    val state = _uiState.value
    if (state.isCheckingUpdate || state.isDownloadingUpdate) return
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isCheckingUpdate = true,
          updateMessage = if (manual) null else it.updateMessage,
          updateError = false
        )
      }
      updateManager.fetchLatestRelease()
        .onSuccess { info ->
          updateChecked = true
          val available = AppUpdateParser.isNewer(info.version, BuildConfig.VERSION_NAME)
          val forced = AppUpdateParser.isForced(info, BuildConfig.VERSION_NAME)
          val showPopup = available && (forced || (!manual && !isUpdateSnoozed(info.version)))
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              updateInfo = info,
              updateAvailable = available,
              updateForced = forced,
              showUpdateDialog = showPopup,
              updateReadyToInstall = false,
              updateBytesDone = 0L,
              updateBytesTotal = info.apkSizeBytes,
              updateMessage = if (available) {
                "New version ${info.version} is available."
              } else {
                "You are on the latest version (${BuildConfig.VERSION_NAME})."
              },
              updateError = false
            )
          }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              updateMessage = "Update check failed: ${err.message ?: "Network error"}",
              updateError = true
            )
          }
        }
    }
  }

  /** Dismisses an optional update prompt and snoozes it for 24 hours. */
  fun dismissUpdateDialog() {
    val state = _uiState.value
    if (state.updateForced || state.isDownloadingUpdate) return
    state.updateInfo?.let { snoozeUpdate(it.version) }
    _uiState.update { it.copy(showUpdateDialog = false) }
  }

  /** Auto check when Settings opens; only runs until the first successful check. */
  fun checkForUpdatesIfNeeded() {
    if (!updateChecked) checkForUpdates(manual = false)
  }

  /** Downloads the latest APK, then starts the installer. */
  fun downloadAndInstallUpdate() {
    val state = _uiState.value
    if (state.isCheckingUpdate || state.isDownloadingUpdate) return
    val info = state.updateInfo
    if (info == null) {
      checkForUpdates()
      return
    }
    if (info.apkUrl == null) {
      _uiState.update {
        it.copy(updateMessage = "This release has no APK file to install.", updateError = true)
      }
      return
    }
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isDownloadingUpdate = true,
          updateBytesDone = 0L,
          updateBytesTotal = info.apkSizeBytes,
          updateReadyToInstall = false,
          updateMessage = "Downloading ${info.version}…",
          updateError = false
        )
      }
      updateManager.downloadApk(info) { done, total ->
        _uiState.update {
          if (!it.isDownloadingUpdate) {
            it
          } else {
            it.copy(
              updateBytesDone = done,
              updateBytesTotal = if (total > 0L) total else it.updateBytesTotal
            )
          }
        }
      }.onSuccess { file ->
        downloadedUpdateFile = file
        _uiState.update {
          it.copy(
            isDownloadingUpdate = false,
            updateReadyToInstall = true,
            updateMessage = "Download complete. Starting installer…",
            updateError = false
          )
        }
        installDownloadedUpdate()
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isDownloadingUpdate = false,
            updateMessage = "Download failed: ${err.message ?: "Network error"}",
            updateError = true
          )
        }
      }
    }
  }

  /** Opens the package installer for the downloaded APK, or asks for install permission first. */
  fun installDownloadedUpdate() {
    val file = downloadedUpdateFile
    if (file == null || !file.exists()) {
      _uiState.update {
        it.copy(
          updateMessage = "No downloaded update to install. Download it first.",
          updateError = true
        )
      }
      return
    }
    if (!updateManager.canRequestPackageInstalls()) {
      updateManager.openInstallPermissionSettings()
      _uiState.update {
        it.copy(
          updateMessage = "Allow \"Install unknown apps\" for Cinera TV, then tap Install Update again.",
          updateError = false
        )
      }
      return
    }
    updateManager.installApk(file)
      .onSuccess {
        _uiState.update {
          it.copy(
            updateMessage = "Follow the system installer to finish updating.",
            updateError = false
          )
        }
      }
      .onFailure { err ->
        _uiState.update {
          it.copy(
            updateMessage = "Could not start installer: ${err.message ?: "Unknown error"}",
            updateError = true
          )
        }
      }
  }

  // --- CloudStream extension providers ---

  /**
   * The catalogue is ~750 entries. Parsing it is cheap; handing every row to
   * Compose in one frame is not, so only the first page is materialised and the
   * rest arrive on demand.
   */
  fun refreshProviders() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingProviders = true, providerMessage = null, providerError = false) }
      runCatching {
        CloudStreamHost.boot(appContext)
        // MegaProvider only registers the community repositories from an async
        // coroutine in load(), so first-run refreshes used to see just the
        // prebuilt repo. Install/load the bundled plugin and import the index
        // inline before listing anything.
        BundledExtensions.installAndLoad(appContext)
        RepositoryManager.ensureCommunityRepositories()
        val repos = ProviderCatalog.repositories()
        val providers = ProviderCatalog.availableProviders(appContext)
        repos to providers
      }.onSuccess { (repos, providers) ->
        _uiState.update {
          it.copy(
            isLoadingProviders = false,
            repositories = repos,
            providers = providers,
            providerPageSize = PAGE_SIZE,
            activeProviderCount = CloudStreamResolver.enabledProviders().size
          )
        }
      }.onFailure { err ->
        _uiState.update {
          it.copy(
            isLoadingProviders = false,
            providerMessage = err.message ?: "Could not reach the provider repositories",
            providerError = true
          )
        }
      }
    }
  }

  fun updateRepoInput(value: String) {
    _uiState.update { it.copy(repoInput = value, providerMessage = null, providerError = false) }
  }

  fun updateProviderQuery(value: String) {
    // Reset paging: a new filter has a different list, so keeping the old window
    // would show the first N of a list the user is no longer looking at.
    _uiState.update { it.copy(providerQuery = value, providerPageSize = PAGE_SIZE) }
  }

  fun showMoreProviders() {
    _uiState.update { it.copy(providerPageSize = it.providerPageSize + PAGE_SIZE) }
  }

  fun addRepository() {
    val input = _uiState.value.repoInput.trim()
    if (input.isBlank()) return
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingProviders = true, providerMessage = null) }
      ProviderCatalog.addRepository(appContext, input)
        .onSuccess { repo ->
          _uiState.update {
            it.copy(repoInput = "", providerMessage = "Added ${repo.name}", providerError = false)
          }
          refreshProviders()
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingProviders = false,
              providerMessage = err.message ?: "Not a provider repository",
              providerError = true
            )
          }
        }
    }
  }

  fun removeRepository(repo: ProviderRepo) {
    viewModelScope.launch {
      ProviderCatalog.removeRepository(repo.url)
      refreshProviders()
    }
  }

  fun installProvider(entry: ProviderEntry) {
    viewModelScope.launch {
      _uiState.update { it.copy(providerBusyName = entry.internalName, providerMessage = null) }
      ProviderCatalog.install(appContext, entry)
        .onSuccess { registered ->
          val message = if (registered > 0) {
            "${entry.displayName} installed, $registered provider(s) registered"
          } else {
            "${entry.displayName} installed but registered no providers"
          }
          _uiState.update {
            it.copy(providerBusyName = null, providerMessage = message, providerError = registered == 0)
          }
          ProviderPrefs.setEnabled(entry.displayName, true)
          refreshProviders()
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              providerBusyName = null,
              providerMessage = "${entry.displayName}: ${err.message ?: "install failed"}",
              providerError = true
            )
          }
        }
    }
  }

  fun uninstallProvider(entry: ProviderEntry) {
    viewModelScope.launch {
      _uiState.update { it.copy(providerBusyName = entry.internalName) }
      ProviderCatalog.uninstall(appContext, entry)
      _uiState.update {
        it.copy(providerBusyName = null, providerMessage = "Removed ${entry.displayName}")
      }
      refreshProviders()
    }
  }

  /**
   * Toggling is local and instant: every provider already on disk is loaded at
   * startup, so enabling one is only a preference change, not an install.
   */
  fun toggleProvider(entry: ProviderEntry, enabled: Boolean) {
    ProviderPrefs.setEnabled(entry.displayName, enabled)
    _uiState.update { current ->
      current.copy(
        providers = current.providers.map {
          if (it.internalName == entry.internalName) it.copy(enabled = enabled) else it
        }
      )
    }
  }

  /** Runs a real provider search for "Home" and records the result in the health store. */
  fun testProvider(providerName: String) {
    if (_uiState.value.providerTestingName != null) return
    _uiState.update { it.copy(providerTestingName = providerName) }
    viewModelScope.launch {
      runCatching { CloudStreamResolver.testProvider(providerName) }
      _uiState.update { it.copy(providerTestingName = null) }
    }
  }

  // --- Stream picker limits ---

  /**
   * An empty allow-list means "everything", so turning every chip off would
   * hide every quality from both torrents and CloudStream providers with no way
   * back. Refuse the last removal instead.
   */
  fun toggleQuality(quality: String, enabled: Boolean) {
    val current = _uiState.value.allowedQualities.ifEmpty { StreamPrefs.ALL_QUALITIES.toSet() }
    val next = if (enabled) current + quality else current - quality
    setAllowedQualities(next)
  }

  /** Replaces the whole quality allow-list (used by the Setup Wizard presets). */
  fun setAllowedQualities(qualities: Set<String>) {
    val next = qualities.intersect(StreamPrefs.ALL_QUALITIES.toSet())
    if (next.isEmpty()) {
      _uiState.update {
        it.copy(providerMessage = "Keep at least one quality enabled.", providerError = true)
      }
      return
    }
    StreamPrefs.setAllowedQualities(next)
    _uiState.update { it.copy(allowedQualities = next, providerMessage = null) }
  }

  fun setMaxPerQuality(value: Int) {
    val clamped = value.coerceIn(0, StreamPrefs.MAX_PER_QUALITY)
    StreamPrefs.setMaxPerQuality(clamped)
    _uiState.update { it.copy(maxPerQuality = clamped) }
  }

  fun setStreamSortOrder(order: StreamSortOrder) {
    StreamPrefs.setSortOrder(order)
    _uiState.update { it.copy(streamSortOrder = order) }
  }

  // --- Resolved-link cache ---

  fun refreshLinkCacheStats() {
    _uiState.update { it.copy(linkCacheEntries = LinkCache.size()) }
  }

  /** Drops every provider/content pair; the next Watch open resolves from scratch. */
  fun clearLinkCache() {
    LinkCache.clear()
    _uiState.update {
      it.copy(
        linkCacheEntries = 0,
        statusMessage = "Resolved link cache cleared.",
        isError = false
      )
    }
  }

  private companion object {
    const val PAGE_SIZE = 40
    const val ONLINE_CATALOG_PAGE_SIZE = 40
    const val KEY_DEFERRED_UPDATE_VERSION = "deferred_update_version"
    const val KEY_DEFERRED_UPDATE_AT = "deferred_update_at_ms"
    const val UPDATE_SNOOZE_MS = 24L * 60L * 60L * 1000L
  }
}

data class PlayerUiState(
  val request: PlaybackRequest? = null,
  val resolvedStreamUrl: String? = null,
  val resumePositionMs: Long = 0L,
  val isMagnetPlayback: Boolean = false,
  val subtitles: List<SubtitleTrack> = emptyList(),
  val selectedSubtitle: SubtitleTrack? = null,
  val isLoadingSubtitles: Boolean = false,
  val seriesEpisodes: List<EpisodeItem> = emptyList(),
  val nextEpisode: EpisodeItem? = null,
  val isLoadingEpisodes: Boolean = false,
  val pendingEpisodeForStreams: EpisodeItem? = null,
  val pendingEpisodeStreams: List<StreamSource> = emptyList(),
  val isLoadingPendingEpisodeStreams: Boolean = false,
  val pendingEpisodeDone: Boolean = false,
  val pendingEpisodeErrors: List<String> = emptyList(),
  /** Sources for the title/episode currently playing, shown in the player drawer. */
  val watchStreams: List<StreamSource> = emptyList(),
  val watchStreamErrors: List<String> = emptyList(),
  val watchProviderReports: List<ProviderReport> = emptyList(),
  val isLoadingWatchStreams: Boolean = false,
  val watchStreamsDone: Boolean = false,
  /** Media/episode id the drawer list belongs to, so a new title starts clean. */
  val watchStreamsKey: String? = null,
  /** The stream currently being played, so the drawer can mark it. */
  val activeStreamId: String? = null,
  /** Lazily resolved X-Ray cast credits for the current playback title. */
  val xrayCast: List<CastMember> = emptyList(),
  /** Lazily resolved X-Ray production/trivia notes for the current title. */
  val xrayTrivia: List<TriviaFact> = emptyList(),
  val xrayCastLoading: Boolean = false,
  val xrayTriviaLoading: Boolean = false,
  /** Title key the X-Ray payload belongs to, so stale loads are dropped. */
  val xrayKey: String? = null,
  /** Intro / recap / outro skip intervals from IntroDB / AniSkip. */
  val skipSegments: List<SkipSegment> = emptyList()
)

class PlayerViewModel(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine,
  private val simklSyncManager: SimklSyncManager? = null
) : ViewModel() {

  private val _uiState = MutableStateFlow(PlayerUiState())
  val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

  val torrentState: StateFlow<TorrentStreamState> = torrentEngine.state

  val watchedEpisodeIds: StateFlow<Set<String>> = combine(
    repository.continueWatching,
    _uiState.map { it.request?.mediaId }.distinctUntilChanged()
  ) { entries, mediaId ->
    if (mediaId.isNullOrBlank()) {
      emptySet()
    } else {
      entries
        .filter { it.mediaId == mediaId && !it.episodeId.isNullOrBlank() && it.isFinished() }
        .mapNotNull { it.episodeId }
        .toSet()
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

  private var subtitleJob: Job? = null
  private var episodesJob: Job? = null
  private var episodeStreamsJob: Job? = null
  private var watchStreamsJob: Job? = null
  private var xrayJob: Job? = null
  private var skipSegmentsJob: Job? = null

  /**
   * Starts playback of [request]. [activeStreamId] identifies the picker row
   * being played so the in-player source drawer can mark it.
   *
   * A source switch for the same title keeps the already-loaded drawer list
   * instead of dropping it; only a different title or episode starts clean.
   */
  fun startPlayback(request: PlaybackRequest, activeStreamId: String? = null) {
    torrentEngine.stopStream()
    subtitleJob?.cancel()
    episodeStreamsJob?.cancel()
    xrayJob?.cancel()
    skipSegmentsJob?.cancel()

    val previous = _uiState.value
    val existingSeriesEpisodes = if (
      request.mediaType == MediaType.SERIES &&
      previous.request?.mediaId == request.mediaId &&
      previous.seriesEpisodes.isNotEmpty()
    ) {
      previous.seriesEpisodes
    } else {
      emptyList()
    }
    val sameTarget = previous.request != null &&
      previous.request.mediaId == request.mediaId &&
      previous.request.episodeId == request.episodeId
    val carriedStreams = if (sameTarget) previous.watchStreams else emptyList()
    val carriedKey = if (sameTarget) previous.watchStreamsKey else null
    val carriedDone = sameTarget && previous.watchStreamsDone

    viewModelScope.launch {
      val historyKey = request.episodeId ?: request.mediaId.ifBlank {
        (request.magnetUri ?: request.streamUrl).hashCode().toString()
      }
      val savedPos = if (request.startPositionMs > 0L) {
        request.startPositionMs
      } else {
        repository.getSavedPosition(historyKey)
      }

      val computedNext = findNextEpisode(existingSeriesEpisodes, request.episodeId)
      val resolvedActive = activeStreamId ?: inferActiveStreamId(carriedStreams, request)
      val base = PlayerUiState(
        request = request,
        resumePositionMs = savedPos,
        seriesEpisodes = existingSeriesEpisodes,
        nextEpisode = computedNext,
        activeStreamId = resolvedActive,
        xrayCast = if (sameTarget) previous.xrayCast else emptyList(),
        xrayTrivia = if (sameTarget) previous.xrayTrivia else emptyList(),
        xrayKey = if (sameTarget) previous.xrayKey else null
      )

      // Merge instead of overwriting: while this coroutine was suspended on the
      // saved position, the source drawer may have received more links. Only a
      // switch to a different title/episode starts the drawer list over.
      _uiState.update { current ->
        base.copy(
          watchStreams = if (sameTarget) current.watchStreams else emptyList(),
          watchStreamsKey = if (sameTarget) current.watchStreamsKey else null,
          watchStreamsDone = sameTarget && current.watchStreamsDone,
          watchProviderReports = if (sameTarget) current.watchProviderReports else emptyList(),
          activeStreamId = resolvedActive
            ?: inferActiveStreamId(current.watchStreams, request)
        )
      }

      if (!request.magnetUri.isNullOrBlank()) {
        _uiState.update { it.copy(isMagnetPlayback = true, resolvedStreamUrl = null) }
        torrentEngine.startMagnetStream(
          magnetUri = request.magnetUri,
          preferredFileIdx = request.fileIdx,
          label = request.title
        )
      } else {
        _uiState.update {
          it.copy(isMagnetPlayback = false, resolvedStreamUrl = request.streamUrl)
        }
      }

      loadOnlineSubtitles(request)
      if (request.mediaType == MediaType.SERIES && existingSeriesEpisodes.isEmpty()) {
        loadSeriesEpisodes(request)
      }
      loadXRay(request, reuseExisting = sameTarget)
      loadSkipSegments(request)
    }
  }

  private fun loadSkipSegments(request: PlaybackRequest) {
    skipSegmentsJob?.cancel()
    if (request.mediaType != MediaType.SERIES || !request.mediaId.startsWith("tt")) {
      _uiState.update { it.copy(skipSegments = emptyList()) }
      return
    }
    val season = seasonFromEpisodeId(request.episodeId)
      ?: Regex("""S(\d+)E\d+""", RegexOption.IGNORE_CASE).find(request.subtitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val episode = episodeNumberFromEpisodeId(request.episodeId)
      ?: Regex("""S\d+E(\d+)""", RegexOption.IGNORE_CASE).find(request.subtitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (season == null || episode == null || season <= 0 || episode <= 0) {
      _uiState.update { it.copy(skipSegments = emptyList()) }
      return
    }
    val targetKey = "${request.mediaId}:${request.episodeId}"
    skipSegmentsJob = viewModelScope.launch {
      val segments = try {
        SkipSegmentsResolver.fetchSegments(
          imdbId = request.mediaId,
          season = season,
          episode = episode
        )
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Throwable) {
        emptyList()
      }
      _uiState.update { state ->
        val currentKey = "${state.request?.mediaId}:${state.request?.episodeId}"
        if (currentKey == targetKey) state.copy(skipSegments = segments) else state
      }
    }
  }

  /**
   * Loads player X-Ray cast and trivia in the background so opening the panel
   * is instant. Missing data resolves quietly; network failures never surface.
   */
  private fun loadXRay(request: PlaybackRequest, reuseExisting: Boolean) {
    xrayJob?.cancel()
    val title = request.title.trim()
    if (title.isBlank()) {
      _uiState.update { it.copy(xrayCastLoading = false, xrayTriviaLoading = false) }
      return
    }
    val key = "${request.mediaId}|${request.episodeId}|$title"
    val current = _uiState.value
    val haveCast = reuseExisting && current.xrayCast.isNotEmpty()
    val haveTrivia = reuseExisting && current.xrayTrivia.isNotEmpty()

    xrayJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          xrayKey = key,
          xrayCast = if (reuseExisting) it.xrayCast else emptyList(),
          xrayTrivia = if (reuseExisting) it.xrayTrivia else emptyList(),
          xrayCastLoading = !haveCast,
          xrayTriviaLoading = !haveTrivia
        )
      }
      if (!haveCast) launch { loadXRayCast(request, key) }
      if (!haveTrivia) launch { loadXRayTrivia(request, key) }
    }
  }

  private suspend fun loadXRayCast(request: PlaybackRequest, key: String) {
    val base = if (request.mediaId.startsWith("tt")) {
      val result = try {
        repository.loadDetail(request.mediaType, request.mediaId)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Throwable) {
        null
      }
      result?.getOrNull()?.let { detail ->
        detail.castMembers.ifEmpty { detail.cast.map { CastMember(name = it) } }
      }.orEmpty().take(24)
    } else {
      emptyList()
    }

    val enriched = if (base.isEmpty()) {
      base
    } else {
      coroutineScope {
        base.mapIndexed { index, member ->
          async {
            if (!member.photoUrl.isNullOrBlank() || index >= 12) {
              member
            } else {
              val url = try {
                CastPortraitResolver.resolvePortraitUrl(member.name)
              } catch (cancelled: CancellationException) {
                throw cancelled
              } catch (_: Throwable) {
                null
              }
              if (url != null) member.copy(photoUrl = url) else member
            }
          }
        }.awaitAll()
      }
    }

    _uiState.update { state ->
      if (state.xrayKey == key) {
        state.copy(xrayCast = enriched, xrayCastLoading = false)
      } else {
        state
      }
    }
  }

  private suspend fun loadXRayTrivia(request: PlaybackRequest, key: String) {
    val facts = try {
      TriviaResolver.fetchFacts(
        title = request.title,
        year = request.releaseYear,
        mediaType = request.mediaType,
        episodeTitle = if (request.mediaType == MediaType.SERIES) {
          TriviaResolver.parseEpisodeTitle(request.subtitle)
        } else {
          null
        }
      )
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Throwable) {
      emptyList()
    }
    _uiState.update { state ->
      if (state.xrayKey == key) {
        state.copy(xrayTrivia = facts, xrayTriviaLoading = false)
      } else {
        state
      }
    }
  }

  /** Matches the request's URL/magnet against the drawer list, when the caller did not say. */
  private fun inferActiveStreamId(
    streams: List<StreamSource>,
    request: PlaybackRequest
  ): String? = streams.firstOrNull { stream ->
    (!stream.url.isNullOrBlank() && stream.url == request.streamUrl) ||
      (!stream.magnetUri.isNullOrBlank() && stream.magnetUri == request.magnetUri)
  }?.id

  private fun loadSeriesEpisodes(request: PlaybackRequest) {
    if (request.mediaId.isBlank()) return
    episodesJob?.cancel()
    episodesJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingEpisodes = true) }
      val providerName = request.detailProviderName
      val providerUrl = request.detailProviderUrl
      val result = if (!providerName.isNullOrBlank() && !providerUrl.isNullOrBlank()) {
        repository.loadProviderDetail(providerName, providerUrl)
      } else {
        repository.loadDetail(MediaType.SERIES, request.mediaId)
      }
      result
        .onSuccess { detail ->
          val eps = detail.episodes
          val next = findNextEpisode(eps, request.episodeId)
          _uiState.update {
            it.copy(
              seriesEpisodes = eps,
              nextEpisode = next,
              isLoadingEpisodes = false
            )
          }
        }
        .onFailure {
          _uiState.update { it.copy(isLoadingEpisodes = false) }
        }
    }
  }

  private fun findNextEpisode(episodes: List<EpisodeItem>, currentEpisodeId: String?): EpisodeItem? {
    if (episodes.isEmpty() || currentEpisodeId.isNullOrBlank()) return null
    val idx = episodes.indexOfFirst { it.id == currentEpisodeId }
    if (idx < 0 || idx + 1 >= episodes.size) return null
    return episodes[idx + 1]
  }

  fun queryStreamsForEpisode(episode: EpisodeItem) {
    val req = _uiState.value.request ?: return
    episodeStreamsJob?.cancel()
    episodeStreamsJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          pendingEpisodeForStreams = episode,
          pendingEpisodeStreams = emptyList(),
          pendingEpisodeErrors = emptyList(),
          isLoadingPendingEpisodeStreams = true,
          pendingEpisodeDone = false
        )
      }
      repository.queryStreamsProgressively(
        type = req.mediaType,
        mediaOrEpisodeId = episode.id,
        title = req.title,
        year = req.releaseYear,
        season = episode.season,
        episode = episode.episode
      ).collect { snapshot ->
        _uiState.update {
          it.copy(
            pendingEpisodeStreams = snapshot.streams,
            pendingEpisodeErrors = snapshot.errors,
            isLoadingPendingEpisodeStreams = !snapshot.finished,
            pendingEpisodeDone = snapshot.finished
          )
        }
      }
    }
  }

  /**
   * Loads the sources for whatever is currently playing, for the in-player
   * drawer. Reuses the same progressive query as the detail picker, so CloudStream
   * providers stream links in as they resolve and cached ones appear instantly.
   *
   * [forceRefresh] bypasses the already-loaded list (the drawer's refresh button);
   * a normal open reuses a finished list for the same media/episode.
   */
  fun openWatchSources(forceRefresh: Boolean = false) {
    val req = _uiState.value.request ?: return
    val targetId = req.episodeId?.takeIf { it.isNotBlank() } ?: req.mediaId
    if (targetId.isBlank()) return
    val key = "$targetId|${req.title}"

    val current = _uiState.value
    if (current.watchStreamsKey == key) {
      if (!forceRefresh && (current.isLoadingWatchStreams || current.watchStreamsDone)) return
      // A cached list that arrived without a matching provider is still worth
      // showing; refreshing is the only way to ask again.
    }

    watchStreamsJob?.cancel()
    watchStreamsJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          watchStreams = if (forceRefresh) emptyList() else it.watchStreams,
          watchStreamErrors = emptyList(),
          isLoadingWatchStreams = true,
          watchStreamsDone = false,
          watchStreamsKey = key
        )
      }
      val episode = current.seriesEpisodes.firstOrNull { it.id == req.episodeId }
      repository.queryStreamsProgressively(
        type = req.mediaType,
        mediaOrEpisodeId = targetId,
        title = req.title,
        year = req.releaseYear,
        season = episode?.season ?: seasonFromEpisodeId(req.episodeId),
        episode = episode?.episode ?: episodeNumberFromEpisodeId(req.episodeId)
      ).collect { snapshot ->
        _uiState.update {
          it.copy(
            watchStreams = snapshot.streams,
            watchStreamErrors = snapshot.errors,
            watchProviderReports = snapshot.providerReports,
            isLoadingWatchStreams = !snapshot.finished,
            watchStreamsDone = snapshot.finished
          )
        }
      }
    }
  }

  /** Drawer refresh button: drops the loaded list and asks every provider again. */
  fun refreshWatchSources() = openWatchSources(forceRefresh = true)

  fun cancelWatchSources() {
    watchStreamsJob?.cancel()
    _uiState.update { it.copy(isLoadingWatchStreams = false) }
  }

  /**
   * Switches playback to [stream] without leaving the player. The current
   * position is passed by the screen, so a source switch keeps the user where
   * they were instead of restarting from the saved resume point.
   */
  fun playStream(stream: StreamSource, startPositionMs: Long = 0L) {
    val currentReq = _uiState.value.request ?: return
    val nextReq = currentReq.copy(
      streamUrl = if (stream.kind == StreamKind.DIRECT_HTTP) stream.url else null,
      magnetUri = if (stream.kind == StreamKind.MAGNET_OR_TORRENT) stream.magnetUri else null,
      fileIdx = stream.fileIdx,
      headers = stream.headers,
      providerName = stream.providerName,
      addonName = stream.addonName,
      container = stream.container,
      startPositionMs = startPositionMs.coerceAtLeast(0L)
    )
    startPlayback(nextReq, activeStreamId = stream.id)
  }

  /** Streamio-style episode ids look like `tt123:1:2`; extract the numbers for providers. */
  private fun seasonFromEpisodeId(episodeId: String?): Int? =
    episodeId?.split(":")?.getOrNull(1)?.toIntOrNull()

  private fun episodeNumberFromEpisodeId(episodeId: String?): Int? =
    episodeId?.split(":")?.getOrNull(2)?.toIntOrNull()

  /**
   * Switches to [episode] using the same source that produced the current
   * stream. The link itself cannot be reused (a torrent's infoHash is per
   * episode), so the episode is re-searched and the best link from the same
   * provider is auto-played. If that provider has nothing, the stream drawer
   * opens with whatever the other sources returned.
   */
  fun playNextEpisode(episode: EpisodeItem) {
    val req = _uiState.value.request ?: return
    val preferredProvider = req.providerName
    val preferredAddon = req.addonName
    episodeStreamsJob?.cancel()
    episodeStreamsJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          pendingEpisodeForStreams = episode,
          pendingEpisodeStreams = emptyList(),
          pendingEpisodeErrors = emptyList(),
          isLoadingPendingEpisodeStreams = true,
          pendingEpisodeDone = false
        )
      }
      var autoPlayed = false
      repository.queryStreamsProgressively(
        type = req.mediaType,
        mediaOrEpisodeId = episode.id,
        title = req.title,
        year = req.releaseYear,
        season = episode.season,
        episode = episode.episode
      ).collect { snapshot ->
        if (autoPlayed) return@collect
        val candidate = snapshot.streams
          .filter { s ->
            (preferredProvider != null && s.providerName == preferredProvider) ||
              (preferredAddon != null && s.addonName == preferredAddon)
          }
          .maxWithOrNull(
            compareBy<StreamSource> { StreamLens.qualityRankOf(it.qualityBadge) }
              .thenBy { it.seeders ?: 0 }
          )
        if (candidate != null) {
          autoPlayed = true
          // Launch outside this collector: startPlayback cancels
          // episodeStreamsJob, which is the job we are currently running in.
          viewModelScope.launch { playEpisodeStream(episode, candidate) }
        } else {
          _uiState.update {
            it.copy(
              pendingEpisodeStreams = snapshot.streams,
              pendingEpisodeErrors = snapshot.errors,
              isLoadingPendingEpisodeStreams = !snapshot.finished,
              pendingEpisodeDone = snapshot.finished
            )
          }
        }
      }
    }
  }

  fun clearPendingEpisodeStreams() {
    episodeStreamsJob?.cancel()
    _uiState.update {
      it.copy(
        pendingEpisodeForStreams = null,
        pendingEpisodeStreams = emptyList(),
        pendingEpisodeErrors = emptyList(),
        isLoadingPendingEpisodeStreams = false,
        pendingEpisodeDone = false
      )
    }
  }

  fun playEpisodeStream(episode: EpisodeItem, stream: StreamSource) {
    val currentReq = _uiState.value.request ?: return
    val nextReq = PlaybackRequest(
      title = currentReq.title,
      subtitle = "S${episode.season}E${episode.episode} • ${episode.title}",
      mediaId = currentReq.mediaId,
      mediaType = MediaType.SERIES,
      episodeId = episode.id,
      posterUrl = currentReq.posterUrl,
      backdropUrl = episode.thumbnailUrl ?: currentReq.backdropUrl,
      logoUrl = currentReq.logoUrl,
      streamUrl = if (stream.kind == StreamKind.DIRECT_HTTP) stream.url else null,
      magnetUri = if (stream.kind == StreamKind.MAGNET_OR_TORRENT) stream.magnetUri else null,
      fileIdx = stream.fileIdx,
      headers = stream.headers,
      providerName = stream.providerName,
      addonName = stream.addonName,
      releaseYear = currentReq.releaseYear,
      container = stream.container,
      startPositionMs = 0L
    )
    startPlayback(nextReq, activeStreamId = stream.id)
  }

  fun loadOnlineSubtitles(request: PlaybackRequest? = _uiState.value.request) {
    val target = request ?: return
    val lookupId = target.episodeId ?: target.mediaId
    if (lookupId.isBlank() || !lookupId.startsWith("tt")) {
      return
    }
    subtitleJob?.cancel()
    subtitleJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoadingSubtitles = true) }
      val tracks = repository.fetchOnlineSubtitles(target.mediaType, lookupId)
      _uiState.update { current ->
        current.copy(
          subtitles = tracks,
          isLoadingSubtitles = false
        )
      }
    }
  }

  fun selectSubtitle(track: SubtitleTrack?) {
    _uiState.update { it.copy(selectedSubtitle = track) }
  }

  fun onTorrentStreamReady(url: String) {
    _uiState.update { current ->
      if (current.resolvedStreamUrl == url) current else current.copy(resolvedStreamUrl = url)
    }
  }

  fun saveProgress(positionMs: Long, durationMs: Long) {
    val req = _uiState.value.request ?: return
    viewModelScope.launch {
      repository.saveWatchProgress(
        mediaId = req.mediaId,
        mediaType = req.mediaType,
        episodeId = req.episodeId,
        title = req.title,
        subtitle = req.subtitle,
        posterUrl = req.posterUrl,
        backdropUrl = req.backdropUrl,
        streamUrl = req.streamUrl,
        magnetUri = req.magnetUri,
        fileIdx = req.fileIdx,
        positionMs = positionMs,
        durationMs = durationMs,
        headers = req.headers
      )
    }
  }

  /**
   * Marks the active title or episode as finished (used when an external player
   * reports playback completion) and triggers Simkl auto-sync when enabled.
   */
  fun markCurrentWatched(durationMs: Long) {
    val req = _uiState.value.request ?: return
    val dur = durationMs.coerceAtLeast(1L)
    val key = req.episodeId ?: req.mediaId.ifBlank {
      (req.magnetUri ?: req.streamUrl).hashCode().toString()
    }
    viewModelScope.launch {
      val entry = WatchHistoryEntity(
        key = key,
        mediaId = req.mediaId,
        mediaType = req.mediaType.apiValue,
        episodeId = req.episodeId,
        title = req.title,
        subtitle = req.subtitle,
        posterUrl = req.posterUrl,
        backdropUrl = req.backdropUrl,
        streamUrl = req.streamUrl,
        magnetUri = req.magnetUri,
        fileIdx = req.fileIdx,
        positionMs = dur,
        durationMs = dur,
        updatedAt = System.currentTimeMillis(),
        headersJson = io.github.askairt.cineratv.data.local.encodeHeadersJson(req.headers)
      )
      repository.upsertWatchHistoryEntry(entry)
      val settings = SimklPrefs.settings.value
      if (settings.isConnected && settings.autoSyncEnabled) {
        val manager = simklSyncManager ?: return@launch
        try {
          manager.pushWatchedEntry(entry)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Throwable) {
          // Local watch state is already persisted.
        }
      }
    }
  }

  fun stopPlayback() {
    subtitleJob?.cancel()
    episodesJob?.cancel()
    episodeStreamsJob?.cancel()
    watchStreamsJob?.cancel()
    xrayJob?.cancel()
    skipSegmentsJob?.cancel()
    torrentEngine.stopStream()
    _uiState.value = PlayerUiState()
  }

  override fun onCleared() {
    super.onCleared()
    subtitleJob?.cancel()
    episodesJob?.cancel()
    episodeStreamsJob?.cancel()
    watchStreamsJob?.cancel()
    xrayJob?.cancel()
    skipSegmentsJob?.cancel()
    torrentEngine.stopStream()
  }
}

class CineraViewModelFactory(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine,
  private val appContext: android.content.Context,
  private val castController: io.github.askairt.cineratv.cast.CastController,
  private val simklClient: SimklClient? = null,
  private val simklSyncManager: SimklSyncManager? = null
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
    modelClass.isAssignableFrom(HomeViewModel::class.java) ->
      HomeViewModel(repository, simklSyncManager) as T
    modelClass.isAssignableFrom(DiscoverViewModel::class.java) ->
      DiscoverViewModel(repository, appContext) as T
    modelClass.isAssignableFrom(DetailViewModel::class.java) ->
      DetailViewModel(repository, simklSyncManager) as T
    modelClass.isAssignableFrom(AddonsAndMagnetViewModel::class.java) ->
      AddonsAndMagnetViewModel(
        repository = repository,
        torrentEngine = torrentEngine,
        appContext = appContext,
        simklClient = simklClient,
        simklSyncManager = simklSyncManager
      ) as T
    modelClass.isAssignableFrom(PlayerViewModel::class.java) ->
      PlayerViewModel(repository, torrentEngine, simklSyncManager) as T
    modelClass.isAssignableFrom(CastViewModel::class.java) ->
      CastViewModel(repository, castController) as T
    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}
