package io.github.askairt.cineratv.ui.viewmodel

import androidx.lifecycle.ViewModel
import io.github.askairt.cineratv.cast.CastController
import io.github.askairt.cineratv.cast.CastUiState
import io.github.askairt.cineratv.cast.DiscoveredReceiver
import io.github.askairt.cineratv.cast.PairedReceiver
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.SubtitleTrack
import kotlinx.coroutines.flow.StateFlow

class CastViewModel(
  private val controller: CastController
) : ViewModel() {

  val uiState: StateFlow<CastUiState> = controller.state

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
    subtitle: SubtitleTrack?
  ) = controller.cast(request, receiver, startPositionMs, subtitle)

  fun pause() = controller.pause()
  fun resume() = controller.resume()
  fun seek(positionMs: Long) = controller.seek(positionMs)
  fun stop() = controller.stopCast()
}
