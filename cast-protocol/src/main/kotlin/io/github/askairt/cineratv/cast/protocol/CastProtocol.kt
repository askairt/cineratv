package io.github.askairt.cineratv.cast.protocol

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The LAN cast protocol shared by the phone and the TV receiver.
 *
 * Transport is a WebSocket opened by the phone to the receiver. The receiver
 * always hosts the control socket because it displays the pairing code that the
 * phone has to enter; media still flows from the phone to the receiver.
 */
object CastProtocol {
  const val VERSION = 1
  const val SERVICE_TYPE = "_cineratv._tcp."
  const val CONTROL_PATH = "/cast"

  val json: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    isLenient = true
    classDiscriminator = "type"
  }

  fun encode(message: CastMessage): String = json.encodeToString(CastMessage.serializer(), message)

  fun decode(text: String): CastMessage? =
    runCatching { json.decodeFromString(CastMessage.serializer(), text) }.getOrNull()
}

@Serializable
sealed interface CastMessage

@Serializable
enum class CastFormat {
  PROGRESSIVE,
  HLS,
  DASH
}

@Serializable
enum class AspectMode {
  FIT,
  FILL,
  STRETCH
}

/** One subtitle the TV may switch to during a cast (phone-local URL). */
@Serializable
data class CastSubtitleOption(
  val url: String,
  val mime: String,
  val language: String? = null,
  val label: String? = null
)

/** One audio rendition the receiver can switch to, reported after prepare(). */
@Serializable
data class CastAudioTrack(
  val groupIndex: Int,
  val trackIndex: Int,
  val label: String,
  val language: String? = null,
  val selected: Boolean = false
)

/** Sent by the receiver as soon as the phone opens the control socket. */
@Serializable
@SerialName("hello")
data class Hello(
  val receiverId: String,
  val receiverName: String,
  val protocolVersion: Int = CastProtocol.VERSION,
  val requiresPairing: Boolean = false,
  val pairedDeviceName: String? = null
) : CastMessage

@Serializable
@SerialName("pair_request")
data class PairRequest(
  val code: String,
  val phoneId: String,
  val phoneName: String
) : CastMessage

@Serializable
@SerialName("pair_response")
data class PairResponse(
  val ok: Boolean,
  val token: String? = null,
  val receiverId: String? = null,
  val receiverName: String? = null,
  val error: String? = null
) : CastMessage

@Serializable
@SerialName("auth_request")
data class AuthRequest(
  val token: String,
  val phoneId: String,
  val phoneName: String
) : CastMessage

@Serializable
@SerialName("auth_response")
data class AuthResponse(
  val ok: Boolean,
  val receiverId: String? = null,
  val receiverName: String? = null,
  val error: String? = null
) : CastMessage

@Serializable
@SerialName("play")
data class Play(
  val sessionId: String,
  val url: String,
  val title: String,
  val format: CastFormat,
  val startPositionMs: Long = 0L,
  val durationMs: Long = 0L,
  val mediaId: String = "",
  val episodeId: String? = null,
  val subtitleUrl: String? = null,
  val subtitleMime: String? = null,
  val subtitleLanguage: String? = null,
  val subtitleOptions: List<CastSubtitleOption> = emptyList(),
  /** Human-readable label of the queued next episode, for the TV's Up Next hint. */
  val nextTitle: String? = null
) : CastMessage

@Serializable
@SerialName("pause")
data class Pause(val sessionId: String) : CastMessage

@Serializable
@SerialName("resume")
data class Resume(val sessionId: String) : CastMessage

@Serializable
@SerialName("seek")
data class Seek(val sessionId: String, val positionMs: Long) : CastMessage

@Serializable
@SerialName("set_speed")
data class SetSpeed(val sessionId: String, val speed: Float) : CastMessage

@Serializable
@SerialName("set_volume")
data class SetVolume(
  val sessionId: String,
  val volume: Float,
  val muted: Boolean = false
) : CastMessage

@Serializable
@SerialName("set_aspect")
data class SetAspect(val sessionId: String, val mode: AspectMode) : CastMessage

@Serializable
@SerialName("set_subtitle")
data class SetSubtitle(
  val sessionId: String,
  val subtitleUrl: String? = null,
  val subtitleMime: String? = null,
  val subtitleLanguage: String? = null
) : CastMessage

@Serializable
@SerialName("set_audio")
data class SetAudio(
  val sessionId: String,
  val groupIndex: Int,
  val trackIndex: Int
) : CastMessage

@Serializable
@SerialName("stop")
data class Stop(val sessionId: String? = null) : CastMessage

@Serializable
@SerialName("playback_state")
data class PlaybackState(
  val sessionId: String? = null,
  val positionMs: Long = 0L,
  val durationMs: Long = 0L,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val error: String? = null,
  val speed: Float = 1f,
  val volume: Float = 1f,
  val muted: Boolean = false,
  val aspect: AspectMode = AspectMode.FIT,
  val subtitleUrl: String? = null,
  val isLive: Boolean = false
) : CastMessage

/** Audio renditions the TV currently exposes, sent after tracks change. */
@Serializable
@SerialName("tracks_state")
data class TracksState(
  val sessionId: String? = null,
  val audioTracks: List<CastAudioTrack> = emptyList()
) : CastMessage

/** Sent by the receiver when playback ends or the TV remote stops it. */
@Serializable
@SerialName("playback_ended")
data class PlaybackEnded(
  val sessionId: String? = null,
  val reason: String? = null
) : CastMessage

@Serializable
@SerialName("unpair")
data class Unpair(val token: String? = null) : CastMessage

@Serializable
@SerialName("unpair_response")
data class UnpairResponse(val ok: Boolean) : CastMessage
