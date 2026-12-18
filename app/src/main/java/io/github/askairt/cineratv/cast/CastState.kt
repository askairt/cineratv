package io.github.askairt.cineratv.cast

enum class CastPhase {
  CONNECTING,
  PREPARING,
  PLAYING,
  PAUSED,
  BUFFERING,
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
  val streamUrl: String? = null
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
