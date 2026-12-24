package io.github.askairt.cineratv.cast

import io.github.askairt.cineratv.cast.protocol.AspectMode
import io.github.askairt.cineratv.cast.protocol.CastAudioTrack
import io.github.askairt.cineratv.cast.protocol.CastSubtitleOption

enum class CastPhase {
  CONNECTING,
  PREPARING,
  PLAYING,
  PAUSED,
  BUFFERING,
  RECONNECTING,
  ERROR
}

data class CastSessionState(
  val receiverId: String,
  val receiverName: String,
  val title: String,
  val sessionId: String,
  val phase: CastPhase,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val error: String? = null,
  val streamUrl: String? = null,
  val subtitleLabel: String = "",
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val speed: Float = 1f,
  val volume: Float = 1f,
  val muted: Boolean = false,
  val aspect: AspectMode = AspectMode.FIT,
  val subtitleOptions: List<CastSubtitleOption> = emptyList(),
  val selectedSubtitleUrl: String? = null,
  val audioTracks: List<CastAudioTrack> = emptyList(),
  val isLive: Boolean = false,
  val nextTitle: String? = null,
  val episodeLabel: String = ""
)

data class CastUiState(
  val receivers: List<PairedReceiver> = emptyList(),
  val discovered: List<DiscoveredReceiver> = emptyList(),
  val isDiscovering: Boolean = false,
  val discoveryError: String? = null,
  val isPairing: Boolean = false,
  val pairMessage: String? = null,
  val pairError: Boolean = false,
  val session: CastSessionState? = null
)
