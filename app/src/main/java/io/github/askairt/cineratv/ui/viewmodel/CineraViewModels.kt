package io.github.askairt.cineratv.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.askairt.cineratv.BuildConfig
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.provider.CloudStreamHost
import io.github.askairt.cineratv.data.provider.CloudStreamResolver
import io.github.askairt.cineratv.data.provider.LinkCache
import io.github.askairt.cineratv.data.provider.ProviderCatalog
import io.github.askairt.cineratv.data.provider.ProviderEntry
import io.github.askairt.cineratv.data.provider.ProviderPrefs
import io.github.askairt.cineratv.data.provider.ProviderRepo
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.data.settings.HeroMode
import io.github.askairt.cineratv.data.settings.HomePrefs
import io.github.askairt.cineratv.data.stream.StreamLens
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.data.stream.StreamSortOrder
import io.github.askairt.cineratv.data.trakt.TraktClient
import io.github.askairt.cineratv.data.trakt.TraktDeviceCode
import io.github.askairt.cineratv.data.trakt.TraktHistoryItem
import io.github.askairt.cineratv.data.trakt.TraktPrefs
import io.github.askairt.cineratv.data.update.AppUpdateManager
import io.github.askairt.cineratv.data.update.AppUpdateParser
import io.github.askairt.cineratv.data.update.UpdateInfo
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.model.CatalogShelf
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamQueryState
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.SubtitleTrack
import io.github.askairt.cineratv.player.TorrentStreamEngine
import io.github.askairt.cineratv.player.TorrentStreamState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class HomeUiState(
  val isLoading: Boolean = true,
  val shelves: List<CatalogShelf> = emptyList(),
  val featuredItem: MediaItem? = null,
  val errorMessage: String? = null
)

class HomeViewModel(private val repository: CineraRepository) : ViewModel() {
  private val _uiState = MutableStateFlow(HomeUiState())
  val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

  val continueWatching: StateFlow<List<WatchHistoryEntity>> = repository.continueWatching
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val libraryItems: StateFlow<List<MediaItem>> = repository.libraryItems
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private var trendingCandidates: List<MediaItem> = emptyList()
  private var allCandidates: List<MediaItem> = emptyList()
  private var heroIndex = 0
  private var refreshJob: Job? = null
  @Volatile private var heroPinnedAtMs = 0L

  init {
    refresh()
    viewModelScope.launch {
      HomePrefs.settings.drop(1).collect { refresh() }
    }
    startHeroRotation()
  }

  fun refresh() {
    refreshJob?.cancel()
    refreshJob = viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      try {
        val shelves = repository.loadHomeShelves()
        val settings = HomePrefs.settings.value
        trendingCandidates = shelves
          .filter { it.id == "popular_movies" || it.id == "popular_series" }
          .flatMap { it.items }
          .distinctBy { it.id }
        allCandidates = shelves
          .filter { it.id != "open_cinema" }
          .flatMap { it.items }
          .distinctBy { it.id }
        val initialFeatured = pickHero(settings.heroMode)
        val anyShelfEnabled = settings.showTrending || settings.showTopRated ||
          settings.showNewReleases || settings.showGenreShelves ||
          settings.showKids || settings.showOpenCinema
        _uiState.update {
          it.copy(
            isLoading = false,
            shelves = shelves,
            featuredItem = initialFeatured ?: it.featuredItem,
            errorMessage = if (shelves.isEmpty() && anyShelfEnabled) {
              "Unable to load catalogs. Check your internet connection."
            } else {
              null
            }
          )
        }
      } catch (e: Throwable) {
        _uiState.update {
          it.copy(isLoading = false, errorMessage = e.message ?: "Failed to load home catalogs")
        }
      }
    }
  }

  fun onItemFocused(item: MediaItem) {
    heroPinnedAtMs = System.currentTimeMillis()
    _uiState.update { it.copy(featuredItem = item) }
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

  private fun startHeroRotation() {
    viewModelScope.launch {
      while (isActive) {
        delay(HERO_ROTATE_MS)
        if (System.currentTimeMillis() - heroPinnedAtMs < HERO_PIN_MS) continue
        if (_uiState.value.isLoading) continue
        val mode = HomePrefs.settings.value.heroMode
        val pool = when (mode) {
          HeroMode.RANDOM -> allCandidates
          HeroMode.TRENDING -> trendingCandidates.ifEmpty { allCandidates }
        }
        if (pool.isEmpty()) continue
        val current = _uiState.value.featuredItem
        val next = if (mode == HeroMode.RANDOM) {
          if (pool.size == 1) {
            pool[0]
          } else {
            var candidate = pool[Random.nextInt(pool.size)]
            while (candidate.id == current?.id) {
              candidate = pool[Random.nextInt(pool.size)]
            }
            candidate
          }
        } else {
          heroIndex = (heroIndex + 1) % pool.size
          pool[heroIndex]
        }
        if (next.id != current?.id) {
          _uiState.update { it.copy(featuredItem = next) }
        }
      }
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

  private companion object {
    const val HERO_ROTATE_MS = 10_000L
    const val HERO_PIN_MS = 25_000L
  }
}

data class DiscoverUiState(
  val selectedType: MediaType = MediaType.MOVIE,
  val query: String = "",
  val selectedGenre: String = "All",
  val selectedProvider: String? = null,
  val providerFilters: List<String> = emptyList(),
  val isLoading: Boolean = true,
  val items: List<MediaItem> = emptyList(),
  val errorMessage: String? = null
)

class DiscoverViewModel(
  private val repository: CineraRepository,
  private val appContext: android.content.Context
) : ViewModel() {
  val genres = listOf(
    "All", "Kids", "Action", "Adventure", "Animation", "Comedy",
    "Crime", "Documentary", "Drama", "Fantasy", "Horror", "Sci-Fi", "Thriller"
  )

  private val _uiState = MutableStateFlow(DiscoverUiState())
  val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null

  init {
    refreshProviderFilters()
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

  fun selectProvider(provider: String?) {
    _uiState.update { it.copy(selectedProvider = provider) }
    loadCatalog()
  }

  /** Installed CloudStream plugins can be used as a Discover filter. */
  fun refreshProviderFilters() {
    viewModelScope.launch {
      runCatching {
        if (CloudStreamResolver.enabledProviders().isEmpty()) {
          CloudStreamHost.boot(appContext)
          CloudStreamHost.loadInstalled(appContext)
        }
      }
      val filters = repository.providerFilters()
      _uiState.update { state ->
        state.copy(
          providerFilters = filters,
          selectedProvider = state.selectedProvider?.takeIf { it in filters }
        )
      }
    }
  }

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
    searchJob = viewModelScope.launch {
      val state = _uiState.value
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val result = repository.discoverCatalog(
        type = state.selectedType,
        query = state.query,
        genre = state.selectedGenre.takeIf { it != "All" },
        provider = state.selectedProvider
      )
      result.onSuccess { items ->
        _uiState.update { it.copy(isLoading = false, items = items) }
      }.onFailure { err ->
        _uiState.update {
          it.copy(isLoading = false, errorMessage = err.message ?: "Unable to fetch catalog")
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
  val isLoadingWatchLinks: Boolean = false
) {
  val isLoadingStreams: Boolean get() = streamQuery.isSearching && streamQuery.streams.isEmpty()
}

class DetailViewModel(private val repository: CineraRepository) : ViewModel() {
  private val _uiState = MutableStateFlow(DetailUiState())
  val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

  private val _isInLibrary = MutableStateFlow(false)
  val isInLibrary: StateFlow<Boolean> = _isInLibrary.asStateFlow()

  private var libraryCollectJob: Job? = null
  private var watchLinksJob: Job? = null

  fun load(type: MediaType, id: String) {
    libraryCollectJob?.cancel()
    watchLinksJob?.cancel()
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
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load details")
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

  override fun onCleared() {
    super.onCleared()
    watchLinksJob?.cancel()
  }

  fun selectSeason(season: Int) {
    _uiState.update { it.copy(selectedSeason = season) }
  }

  fun toggleLibrary() {
    val detail = _uiState.value.detail ?: return
    viewModelScope.launch {
      repository.toggleLibrary(detail, _isInLibrary.value)
    }
  }

  fun openStreamPickerForMovie() {
    val detail = _uiState.value.detail ?: return
    fetchStreams(detail.type, detail.id, detail.title, null)
  }

  fun openStreamPickerForEpisode(episode: EpisodeItem) {
    val detail = _uiState.value.detail ?: return
    val label = "S${episode.season}E${episode.episode} • ${episode.title}"
    fetchStreams(detail.type, episode.id, label, episode)
  }

  fun dismissStreamPicker() {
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

  fun buildPlaybackRequest(stream: StreamSource): PlaybackRequest? {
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
  val isDownloadingUpdate: Boolean = false,
  val updateBytesDone: Long = 0L,
  val updateBytesTotal: Long = 0L,
  /** True once an APK is downloaded and can be handed to the installer. */
  val updateReadyToInstall: Boolean = false,
  val updateMessage: String? = null,
  val updateError: Boolean = false,
  // Trakt account and watched history
  val traktClientId: String = TraktPrefs.clientId(),
  val traktClientSecret: String = TraktPrefs.clientSecret(),
  val traktLoggedIn: Boolean = TraktPrefs.isLoggedIn(),
  val traktUsername: String? = null,
  val traktHistory: List<TraktHistoryItem> = emptyList(),
  val traktDeviceCode: TraktDeviceCode? = null,
  val traktIsLoggingIn: Boolean = false,
  val traktIsLoadingHistory: Boolean = false,
  val traktMessage: String? = null,
  val traktError: Boolean = false
)

class AddonsAndMagnetViewModel(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine,
  private val appContext: android.content.Context
) : ViewModel() {

  val installedAddons: StateFlow<List<InstalledAddonEntity>> = repository.installedAddons
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentStreams: StateFlow<List<RecentStreamEntity>> = repository.recentStreams
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _uiState = MutableStateFlow(
    AddonsUiState(
      curatedDirectory = repository.getCuratedLegalAddonDirectory(),
      allowedQualities = StreamPrefs.allowedQualities() ?: emptySet(),
      maxPerQuality = StreamPrefs.maxPerQuality(),
      streamSortOrder = StreamPrefs.sortOrder()
    )
  )
  val uiState: StateFlow<AddonsUiState> = _uiState.asStateFlow()

  init {
    refreshCacheSize()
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

  // --- In-app update from GitHub releases ---

  private val updateManager: AppUpdateManager by lazy { AppUpdateManager(appContext) }
  private var downloadedUpdateFile: java.io.File? = null
  private var updateChecked = false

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
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              updateInfo = info,
              updateAvailable = available,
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

  // --- Trakt account ---

  private var traktLoginJob: Job? = null

  fun updateTraktClientId(value: String) {
    _uiState.update { it.copy(traktClientId = value, traktMessage = null, traktError = false) }
  }

  fun updateTraktClientSecret(value: String) {
    _uiState.update { it.copy(traktClientSecret = value, traktMessage = null, traktError = false) }
  }

  /** Starts Trakt's device-code login and waits for the user to approve it online. */
  fun loginWithTrakt() {
    val state = _uiState.value
    val clientId = state.traktClientId.trim()
    val clientSecret = state.traktClientSecret.trim()
    if (clientId.isBlank() || clientSecret.isBlank()) {
      _uiState.update {
        it.copy(
          traktMessage = "Enter your Trakt Client ID and Client Secret first.",
          traktError = true
        )
      }
      return
    }
    TraktPrefs.saveCredentials(clientId, clientSecret)
    traktLoginJob?.cancel()
    traktLoginJob = viewModelScope.launch {
      _uiState.update {
        it.copy(
          traktIsLoggingIn = true,
          traktDeviceCode = null,
          traktMessage = "Requesting a Trakt login code…",
          traktError = false
        )
      }
      val device = TraktClient.requestDeviceCode(clientId).fold(
        onSuccess = { it },
        onFailure = { err ->
          if (err is CancellationException) throw err
          _uiState.update {
            it.copy(
              traktIsLoggingIn = false,
              traktDeviceCode = null,
              traktMessage = "Trakt login failed: ${err.message ?: "Network error"}",
              traktError = true
            )
          }
          return@launch
        }
      )
      _uiState.update {
        it.copy(
          traktDeviceCode = device,
          traktMessage = "Enter the code on the Trakt activate page."
        )
      }
      TraktClient.pollDeviceToken(device, clientId, clientSecret).fold(
        onSuccess = { tokens ->
          TraktPrefs.saveTokens(tokens)
          val username = TraktClient.fetchProfile().getOrNull()
          _uiState.update {
            it.copy(
              traktIsLoggingIn = false,
              traktDeviceCode = null,
              traktLoggedIn = true,
              traktUsername = username,
              traktMessage = if (username != null) {
                "Signed in to Trakt as $username."
              } else {
                "Signed in to Trakt."
              },
              traktError = false
            )
          }
          refreshTraktHistory()
        },
        onFailure = { err ->
          if (err is CancellationException) throw err
          _uiState.update {
            it.copy(
              traktIsLoggingIn = false,
              traktDeviceCode = null,
              traktMessage = "Trakt login failed: ${err.message ?: "Network error"}",
              traktError = true
            )
          }
        }
      )
    }
  }

  fun cancelTraktLogin() {
    traktLoginJob?.cancel()
    traktLoginJob = null
    _uiState.update {
      it.copy(
        traktIsLoggingIn = false,
        traktDeviceCode = null,
        traktMessage = "Trakt login cancelled.",
        traktError = false
      )
    }
  }

  fun logoutTrakt() {
    traktLoginJob?.cancel()
    traktLoginJob = null
    _uiState.update {
      it.copy(
        traktLoggedIn = false,
        traktUsername = null,
        traktHistory = emptyList(),
        traktDeviceCode = null,
        traktIsLoggingIn = false,
        traktIsLoadingHistory = false,
        traktMessage = "Signing out of Trakt…",
        traktError = false
      )
    }
    viewModelScope.launch {
      TraktClient.logout()
      _uiState.update {
        it.copy(traktMessage = "Signed out of Trakt.", traktError = false)
      }
    }
  }

  fun refreshTraktHistory() {
    if (!TraktPrefs.isLoggedIn()) return
    if (_uiState.value.traktIsLoadingHistory) return
    viewModelScope.launch {
      _uiState.update { it.copy(traktIsLoadingHistory = true) }
      val username = _uiState.value.traktUsername
        ?: TraktClient.fetchProfile().getOrNull()
      TraktClient.fetchHistory(20).fold(
        onSuccess = { items ->
          _uiState.update {
            it.copy(
              traktIsLoadingHistory = false,
              traktHistory = items,
              traktUsername = username ?: it.traktUsername,
              traktMessage = if (items.isEmpty()) {
                "No watched history on Trakt yet."
              } else {
                "Loaded ${items.size} Trakt history item(s)."
              },
              traktError = false
            )
          }
        },
        onFailure = { err ->
          if (err is CancellationException) throw err
          val loggedOut = !TraktPrefs.isLoggedIn()
          _uiState.update {
            it.copy(
              traktIsLoadingHistory = false,
              traktLoggedIn = !loggedOut,
              traktUsername = if (loggedOut) null else it.traktUsername,
              traktHistory = if (loggedOut) emptyList() else it.traktHistory,
              traktMessage = if (loggedOut) {
                "Trakt session expired. Sign in again."
              } else {
                "Could not load Trakt history: ${err.message ?: "Network error"}"
              },
              traktError = true
            )
          }
        }
      )
    }
  }

  /** Loads history once when Settings opens while signed in. */
  fun checkTraktIfNeeded() {
    if (TraktPrefs.isLoggedIn() &&
      _uiState.value.traktHistory.isEmpty() &&
      !_uiState.value.traktIsLoadingHistory
    ) {
      refreshTraktHistory()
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
        CloudStreamHost.loadInstalled(appContext)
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

  // --- Stream picker limits ---

  /**
   * An empty allow-list means "everything", so turning every chip off would
   * hide every quality from both torrents and CloudStream providers with no way
   * back. Refuse the last removal instead.
   */
  fun toggleQuality(quality: String, enabled: Boolean) {
    val current = _uiState.value.allowedQualities.ifEmpty { StreamPrefs.ALL_QUALITIES.toSet() }
    val next = if (enabled) current + quality else current - quality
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
  val isLoadingWatchStreams: Boolean = false,
  val watchStreamsDone: Boolean = false,
  /** Media/episode id the drawer list belongs to, so a new title starts clean. */
  val watchStreamsKey: String? = null,
  /** The stream currently being played, so the drawer can mark it. */
  val activeStreamId: String? = null
)

class PlayerViewModel(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine
) : ViewModel() {

  private val _uiState = MutableStateFlow(PlayerUiState())
  val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

  val torrentState: StateFlow<TorrentStreamState> = torrentEngine.state

  private var subtitleJob: Job? = null
  private var episodesJob: Job? = null
  private var episodeStreamsJob: Job? = null
  private var watchStreamsJob: Job? = null
  private val traktMarkedKeys = mutableSetOf<String>()

  private companion object {
    const val TRAKT_WATCHED_FRACTION = 0.85
  }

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
        activeStreamId = resolvedActive
      )

      // Merge instead of overwriting: while this coroutine was suspended on the
      // saved position, the source drawer may have received more links. Only a
      // switch to a different title/episode starts the drawer list over.
      _uiState.update { current ->
        base.copy(
          watchStreams = if (sameTarget) current.watchStreams else emptyList(),
          watchStreamsKey = if (sameTarget) current.watchStreamsKey else null,
          watchStreamsDone = sameTarget && current.watchStreamsDone,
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
      repository.loadDetail(MediaType.SERIES, request.mediaId)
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
    if (lookupId.isBlank() || lookupId.startsWith("direct_") || lookupId.startsWith("intent_") || lookupId.startsWith("open_")) {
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
        durationMs = durationMs
      )
    }
    maybeMarkWatchedOnTrakt(req, positionMs, durationMs)
  }

  /**
   * Marks a title or episode watched on Trakt once playback reaches
   * [TRAKT_WATCHED_FRACTION] of its duration. Runs at most once per play
   * session for each item.
   */
  private fun maybeMarkWatchedOnTrakt(req: PlaybackRequest, positionMs: Long, durationMs: Long) {
    if (durationMs <= 0L || !TraktPrefs.isLoggedIn()) return
    val fraction = positionMs.toDouble() / durationMs.toDouble()
    if (fraction < TRAKT_WATCHED_FRACTION) return
    val imdbId = req.mediaId.substringBefore(':').trim()
    if (!imdbId.startsWith("tt")) return
    val isEpisode = req.mediaType == MediaType.SERIES && !req.episodeId.isNullOrBlank()
    val season: Int?
    val episodeNumber: Int?
    if (isEpisode) {
      val id = req.episodeId.orEmpty()
      val fromList = _uiState.value.seriesEpisodes.firstOrNull { it.id == id }
      val parts = id.split(":")
      season = fromList?.season ?: parts.getOrNull(1)?.toIntOrNull()
      episodeNumber = fromList?.episode ?: parts.getOrNull(2)?.toIntOrNull()
      if (season == null || episodeNumber == null) return
    } else {
      season = null
      episodeNumber = null
    }
    val key = if (isEpisode) req.episodeId.orEmpty() else imdbId
    if (key.isBlank() || !traktMarkedKeys.add(key)) return
    val progress = (fraction * 100.0).coerceIn(0.0, 100.0)
    viewModelScope.launch(Dispatchers.IO) {
      TraktClient.scrobbleStop(
        imdbId = imdbId,
        progressPercent = progress,
        season = season,
        episode = episodeNumber
      )
    }
  }

  fun stopPlayback() {
    subtitleJob?.cancel()
    episodesJob?.cancel()
    episodeStreamsJob?.cancel()
    watchStreamsJob?.cancel()
    traktMarkedKeys.clear()
    torrentEngine.stopStream()
    _uiState.value = PlayerUiState()
  }

  override fun onCleared() {
    super.onCleared()
    subtitleJob?.cancel()
    episodesJob?.cancel()
    episodeStreamsJob?.cancel()
    watchStreamsJob?.cancel()
    torrentEngine.stopStream()
  }
}

class CineraViewModelFactory(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine,
  private val appContext: android.content.Context,
  private val castController: io.github.askairt.cineratv.cast.CastController
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
    modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(repository) as T
    modelClass.isAssignableFrom(DiscoverViewModel::class.java) ->
      DiscoverViewModel(repository, appContext) as T
    modelClass.isAssignableFrom(DetailViewModel::class.java) -> DetailViewModel(repository) as T
    modelClass.isAssignableFrom(AddonsAndMagnetViewModel::class.java) ->
      AddonsAndMagnetViewModel(repository, torrentEngine, appContext) as T
    modelClass.isAssignableFrom(PlayerViewModel::class.java) ->
      PlayerViewModel(repository, torrentEngine) as T
    modelClass.isAssignableFrom(CastViewModel::class.java) ->
      CastViewModel(repository, castController) as T
    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}
