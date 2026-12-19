package io.github.askairt.cineratv.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.askairt.cineratv.cast.CastController
import io.github.askairt.cineratv.cast.CastQueueItem
import io.github.askairt.cineratv.cast.CastUiState
import io.github.askairt.cineratv.cast.DiscoveredReceiver
import io.github.askairt.cineratv.cast.PairedReceiver
import io.github.askairt.cineratv.cast.protocol.AspectMode
import io.github.askairt.cineratv.cast.protocol.CastAudioTrack
import io.github.askairt.cineratv.cast.protocol.CastSubtitleOption
import io.github.askairt.cineratv.data.repository.CineraRepository
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.SubtitleTrack
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CastViewModel(
  private val repository: CineraRepository,
  private val controller: CastController
) : ViewModel() {

  val uiState: StateFlow<CastUiState> = controller.state

  private val _subtitleTracks = MutableStateFlow<List<SubtitleTrack>>(emptyList())
  val subtitleTracks: StateFlow<List<SubtitleTrack>> = _subtitleTracks.asStateFlow()

  private val _isLoadingSubtitles = MutableStateFlow(false)
  val isLoadingSubtitles: StateFlow<Boolean> = _isLoadingSubtitles.asStateFlow()

  private var subtitleJob: Job? = null

  /**
   * Loads the subtitle list for the title that is about to be cast. The cast
   * dialog needs this because a source picked on the detail page never passed
   * through the player, so there was no selected subtitle to forward.
   */
  fun loadSubtitleTracks(request: PlaybackRequest?) {
    subtitleJob?.cancel()
    _subtitleTracks.value = emptyList()
    _isLoadingSubtitles.value = false
    if (request == null) return
    val lookupId = request.episodeId?.takeIf { it.isNotBlank() } ?: request.mediaId
    if (lookupId.isBlank() || !lookupId.startsWith("tt")) {
      return
    }
    subtitleJob = viewModelScope.launch {
      _isLoadingSubtitles.value = true
      val tracks = runCatching {
        repository.fetchOnlineSubtitles(request.mediaType, lookupId)
      }.getOrDefault(emptyList())
      _subtitleTracks.value = tracks
      _isLoadingSubtitles.value = false
    }
  }

  override fun onCleared() {
    subtitleJob?.cancel()
    super.onCleared()
  }

  fun refreshReceivers() = controller.refreshReceivers()
  fun startDiscovery() = controller.startDiscovery()
  fun stopDiscovery() = controller.stopDiscovery()

  fun pair(discovered: DiscoveredReceiver, code: String) =
    controller.pair(discovered, code)

  fun pairManual(host: String, port: String, code: String) =
    controller.pairManual(host, port, code)

  fun unpair(receiver: PairedReceiver) = controller.unpair(receiver)

  fun cast(
    request: PlaybackRequest,
    receiver: PairedReceiver,
    startPositionMs: Long,
    subtitle: SubtitleTrack?,
    subtitleOptions: List<SubtitleTrack> = emptyList(),
    queue: List<CastQueueItem> = emptyList()
  ) = controller.cast(request, receiver, startPositionMs, subtitle, subtitleOptions, queue)

  fun pause() = controller.pause()
  fun resume() = controller.resume()
  fun togglePlayPause() = controller.togglePlayPause()
  fun seek(positionMs: Long) = controller.seek(positionMs)
  fun seekBy(deltaMs: Long) = controller.seekBy(deltaMs)
  fun setSpeed(speed: Float) = controller.setSpeed(speed)
  fun setVolume(volume: Float) = controller.setVolume(volume)
  fun setMuted(muted: Boolean) = controller.setMuted(muted)
  fun setAspect(aspect: AspectMode) = controller.setAspect(aspect)
  fun setSubtitle(option: CastSubtitleOption?) = controller.setSubtitle(option)
  fun setAudio(track: CastAudioTrack) = controller.setAudio(track)
  fun skipToNext() = controller.skipToNextEpisode()
  fun stop() = controller.stopCast()
}
