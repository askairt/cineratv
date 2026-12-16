package io.github.askairt.cineratv.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.askairt.cineratv.data.local.InstalledAddonEntity
import io.github.askairt.cineratv.data.local.RecentStreamEntity
import io.github.askairt.cineratv.data.local.WatchHistoryEntity
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.model.AddonDirectoryItem
import io.github.askairt.cineratv.model.CatalogShelf
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.SubtitleTrack
import io.github.askairt.cineratv.player.TorrentStreamEngine
import io.github.askairt.cineratv.player.TorrentStreamState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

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

  init {
    refresh()
  }

  fun refresh() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      try {
        val shelves = repository.loadHomeShelves()
        val initialFeatured = shelves.firstOrNull()?.items?.firstOrNull()
        _uiState.update {
          it.copy(
            isLoading = false,
            shelves = shelves,
            featuredItem = it.featuredItem ?: initialFeatured,
            errorMessage = if (shelves.isEmpty()) "Unable to load catalogs. Check your internet connection." else null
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
    _uiState.update { it.copy(featuredItem = item) }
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
}

data class DiscoverUiState(
  val selectedType: MediaType = MediaType.MOVIE,
  val query: String = "",
  val selectedGenre: String = "All",
  val isLoading: Boolean = true,
  val items: List<MediaItem> = emptyList(),
  val errorMessage: String? = null
)

class DiscoverViewModel(private val repository: CineraRepository) : ViewModel() {
  val genres = listOf(
    "All", "Action", "Adventure", "Animation", "Comedy",
    "Crime", "Documentary", "Drama", "Fantasy", "Horror", "Sci-Fi", "Thriller"
  )

  private val _uiState = MutableStateFlow(DiscoverUiState())
  val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

  private var searchJob: Job? = null

  init {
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
        genre = state.selectedGenre.takeIf { it != "All" }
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
  val isLoadingStreams: Boolean = false,
  val streams: List<StreamSource> = emptyList(),
  val streamAddonErrors: List<String> = emptyList()
)

class DetailViewModel(private val repository: CineraRepository) : ViewModel() {
  private val _uiState = MutableStateFlow(DetailUiState())
  val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

  private val _isInLibrary = MutableStateFlow(false)
  val isInLibrary: StateFlow<Boolean> = _isInLibrary.asStateFlow()

  private var libraryCollectJob: Job? = null

  fun load(type: MediaType, id: String) {
    libraryCollectJob?.cancel()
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
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load details")
          }
        }
    }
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

  private fun fetchStreams(
    type: MediaType,
    targetId: String,
    targetLabel: String,
    episode: EpisodeItem?
  ) {
    viewModelScope.launch {
      _uiState.update {
        it.copy(
          showStreamSheet = true,
          streamTargetLabel = targetLabel,
          streamTargetEpisode = episode,
          isLoadingStreams = true,
          streams = emptyList(),
          streamAddonErrors = emptyList()
        )
      }
      val (streams, errors) = repository.queryAllStreams(type, targetId)
      _uiState.update {
        it.copy(
          isLoadingStreams = false,
          streams = streams,
          streamAddonErrors = errors
        )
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
      fileIdx = stream.fileIdx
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
  val cacheSizeBytes: Long = 0L
)

class AddonsAndMagnetViewModel(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine
) : ViewModel() {

  val installedAddons: StateFlow<List<InstalledAddonEntity>> = repository.installedAddons
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentStreams: StateFlow<List<RecentStreamEntity>> = repository.recentStreams
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _uiState = MutableStateFlow(
    AddonsUiState(curatedDirectory = repository.getCuratedLegalAddonDirectory())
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
  val pendingEpisodeErrors: List<String> = emptyList()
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

  fun startPlayback(request: PlaybackRequest) {
    torrentEngine.stopStream()
    subtitleJob?.cancel()
    episodeStreamsJob?.cancel()

    val existingSeriesEpisodes = if (
      request.mediaType == MediaType.SERIES &&
      _uiState.value.request?.mediaId == request.mediaId &&
      _uiState.value.seriesEpisodes.isNotEmpty()
    ) {
      _uiState.value.seriesEpisodes
    } else {
      emptyList()
    }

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

      if (!request.magnetUri.isNullOrBlank()) {
        _uiState.value = PlayerUiState(
          request = request,
          resolvedStreamUrl = null,
          resumePositionMs = savedPos,
          isMagnetPlayback = true,
          seriesEpisodes = existingSeriesEpisodes,
          nextEpisode = computedNext
        )
        torrentEngine.startMagnetStream(
          magnetUri = request.magnetUri,
          preferredFileIdx = request.fileIdx,
          label = request.title
        )
      } else {
        _uiState.value = PlayerUiState(
          request = request,
          resolvedStreamUrl = request.streamUrl,
          resumePositionMs = savedPos,
          isMagnetPlayback = false,
          seriesEpisodes = existingSeriesEpisodes,
          nextEpisode = computedNext
        )
      }

      loadOnlineSubtitles(request)
      if (request.mediaType == MediaType.SERIES && existingSeriesEpisodes.isEmpty()) {
        loadSeriesEpisodes(request)
      }
    }
  }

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
          isLoadingPendingEpisodeStreams = true
        )
      }
      val (streams, errors) = repository.queryAllStreams(req.mediaType, episode.id)
      _uiState.update {
        it.copy(
          pendingEpisodeStreams = streams,
          pendingEpisodeErrors = errors,
          isLoadingPendingEpisodeStreams = false
        )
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
        isLoadingPendingEpisodeStreams = false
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
      startPositionMs = 0L
    )
    startPlayback(nextReq)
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
  }

  fun stopPlayback() {
    subtitleJob?.cancel()
    episodesJob?.cancel()
    episodeStreamsJob?.cancel()
    torrentEngine.stopStream()
    _uiState.value = PlayerUiState()
  }

  override fun onCleared() {
    super.onCleared()
    subtitleJob?.cancel()
    episodesJob?.cancel()
    episodeStreamsJob?.cancel()
    torrentEngine.stopStream()
  }
}

class CineraViewModelFactory(
  private val repository: CineraRepository,
  private val torrentEngine: TorrentStreamEngine
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
    modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(repository) as T
    modelClass.isAssignableFrom(DiscoverViewModel::class.java) -> DiscoverViewModel(repository) as T
    modelClass.isAssignableFrom(DetailViewModel::class.java) -> DetailViewModel(repository) as T
    modelClass.isAssignableFrom(AddonsAndMagnetViewModel::class.java) ->
      AddonsAndMagnetViewModel(repository, torrentEngine) as T
    modelClass.isAssignableFrom(PlayerViewModel::class.java) ->
      PlayerViewModel(repository, torrentEngine) as T
    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}
