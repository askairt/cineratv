@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.askairt.cineratv.ui.screens

import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Rational
import android.view.KeyEvent as AndroidKeyEvent
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueuePlayNext
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecDecoderException
import androidx.media3.exoplayer.mediacodec.MediaCodecRenderer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.FfmpegLibrary
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.cast.buildCastQueue
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.SubtitleTrack
import io.github.askairt.cineratv.data.settings.DecoderMode
import io.github.askairt.cineratv.data.settings.PlayerPrefs
import io.github.askairt.cineratv.data.settings.XRayDisplayMode
import io.github.askairt.cineratv.player.TorrentStreamState
import io.github.askairt.cineratv.cast.SubtitleMime
import io.github.askairt.cineratv.ui.components.PipMode
import io.github.askairt.cineratv.ui.components.PlayerTriviaSnippetChip
import io.github.askairt.cineratv.ui.components.PlayerXRayOverlay
import io.github.askairt.cineratv.ui.components.PlayerXRayTab
import io.github.askairt.cineratv.ui.components.findActivity
import io.github.askairt.cineratv.ui.player.ExternalPlayerHelper
import io.github.askairt.cineratv.ui.player.PlayerAudioOption
import io.github.askairt.cineratv.ui.player.PlayerAudioPanel
import io.github.askairt.cineratv.ui.player.PlayerEnhancePanel
import io.github.askairt.cineratv.ui.player.PlayerEpisodeStreamPanel
import io.github.askairt.cineratv.ui.player.PlayerEpisodesPanel
import io.github.askairt.cineratv.ui.player.PlayerGestureSurface
import io.github.askairt.cineratv.ui.player.PlayerOverlay
import io.github.askairt.cineratv.ui.player.PlayerScreenMode
import io.github.askairt.cineratv.ui.player.PlayerSourcePanel
import io.github.askairt.cineratv.ui.player.PlayerSubtitleOverlay
import io.github.askairt.cineratv.ui.player.PlayerSubtitlePanel
import io.github.askairt.cineratv.ui.player.SubtitleOffsetParserFactory
import io.github.askairt.cineratv.ui.player.SubtitleStyle
import io.github.askairt.cineratv.ui.player.smoothmotion.InterpolationTelemetry
import io.github.askairt.cineratv.ui.player.smoothmotion.SmoothMotionSurface
import io.github.askairt.cineratv.ui.player.smoothmotion.VideoColorMetadata
import io.github.askairt.cineratv.ui.player.smoothmotion.VideoColorRange
import io.github.askairt.cineratv.ui.player.smoothmotion.VideoColorSpace
import io.github.askairt.cineratv.ui.player.smoothmotion.VideoColorTransfer
import io.github.askairt.cineratv.ui.player.smoothmotion.VideoScaleMode
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.StreamSourceMetadataRow
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import io.github.askairt.cineratv.ui.components.formatBytes
import io.github.askairt.cineratv.ui.components.formatDurationMs
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.JetBrainsMonoFontFamily
import io.github.askairt.cineratv.ui.theme.LocalUiMetrics
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel
import io.github.askairt.cineratv.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  viewModel: PlayerViewModel,
  castViewModel: CastViewModel,
  onExit: () -> Unit,
  onCastStarted: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val torrentState by viewModel.torrentState.collectAsStateWithLifecycle()
  val watchedEpisodeIds by viewModel.watchedEpisodeIds.collectAsStateWithLifecycle()

  val rootFocusRequester = remember { FocusRequester() }
  val playPauseFocusRequester = remember { FocusRequester() }
  val activity = context.findActivity()
  var showControls by remember { mutableStateOf(true) }
  var showSubtitlePicker by remember { mutableStateOf(false) }
  var showAudioPicker by remember { mutableStateOf(false) }
  var showEpisodesDrawer by remember { mutableStateOf(false) }
  var showSourcesDrawer by remember { mutableStateOf(false) }
  var showCastDialog by remember { mutableStateOf(false) }
  var showXRay by remember { mutableStateOf(false) }
  var showEnhancePanel by remember { mutableStateOf(false) }
  var xrayInitialTab by remember { mutableStateOf(PlayerXRayTab.CAST) }
  var videoWidth by remember { mutableIntStateOf(0) }
  var videoHeight by remember { mutableIntStateOf(0) }
  var sourceFrameRate by remember { mutableFloatStateOf(0f) }
  var videoColorMetadata by remember { mutableStateOf(VideoColorMetadata.empty()) }
  var motionTelemetry by remember { mutableStateOf(InterpolationTelemetry()) }
  var audioTracks by remember { mutableStateOf<List<PlayerAudioOption>>(emptyList()) }
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(true) }
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
  var playerError by remember { mutableStateOf<String?>(null) }
  var playerErrorHttpCode by remember { mutableStateOf<Int?>(null) }
  var playerErrorIsCodecUnsupported by remember { mutableStateOf(false) }
  var externalCompleted by remember { mutableStateOf(false) }
  var lastExternalPositionMs by remember { mutableStateOf<Long?>(null) }
  var lastExternalDurationMs by remember { mutableLongStateOf(0L) }
  var lastInteractionTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var loadedUrlKey by remember { mutableStateOf<String?>(null) }
  var hasRenderedFirstFrame by remember(loadedUrlKey) { mutableStateOf(false) }
  var directBufferProgress by remember(loadedUrlKey) { mutableFloatStateOf(0f) }
  var directBufferedAheadMs by remember(loadedUrlKey) { mutableLongStateOf(0L) }
  var directBufferTargetMs by remember(loadedUrlKey) { mutableLongStateOf(DIRECT_BUFFER_FALLBACK_MS) }
  var directBufferReady by remember(loadedUrlKey) { mutableStateOf(false) }
  var directOverlayReleased by remember(loadedUrlKey) { mutableStateOf(false) }
  var embeddedSubAutoAppliedForUrl by remember { mutableStateOf<String?>(null) }
  var onlineSubAutoAppliedForUrl by remember { mutableStateOf<String?>(null) }
  // P2P telemetry/overlay is opt-in: keep peer-to-peer status hidden (off) by
  // default so playback starts without P2P badges or peer traffic chrome.
  var telemetryEnabled by remember { mutableStateOf(false) }
  var screenMode by remember { mutableStateOf(PlayerScreenMode.FIT) }
  var exiting by remember { mutableStateOf(false) }
  var autoFallbackCount by remember(uiState.request?.mediaId, uiState.request?.episodeId) {
    mutableIntStateOf(0)
  }
  val playerViewRef = remember { mutableStateOf<PlayerView?>(null) }
  val inPip = PipMode.isActive

  val prefs = remember(context) {
    context.getSharedPreferences("cinera_prefs", Context.MODE_PRIVATE)
  }
  var subtitleStyle by remember { mutableStateOf(SubtitleStyle.load(prefs)) }
  // Read at parse time by SubtitleOffsetParserFactory; initialized from the
  // persisted style before ExoPlayer builds its first media source.
  val subtitleOffsetMs = remember { AtomicInteger(subtitleStyle.subtitleOffsetMs) }
  val subtitleParserFactory = remember {
    SubtitleOffsetParserFactory(subtitleOffsetMs)
  }
  val playerSettings by PlayerPrefs.settings.collectAsStateWithLifecycle()
  val svpConfig = playerSettings.svpConfig
  val useGlSurface = svpConfig.requiresGlPipeline && !inPip && !exiting
  val (displayRefreshRates, maxDisplayHz) = remember(context) {
    val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      context.display
    } else {
      @Suppress("DEPRECATION")
      activity?.windowManager?.defaultDisplay
    }
    val rates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && display != null) {
      display.supportedModes.map { it.refreshRate }.filter { it >= 24f }.distinct().sorted()
    } else {
      emptyList()
    }
    val maxHz = rates.maxOrNull() ?: display?.refreshRate?.takeIf { it >= 24f } ?: 60f
    (if (rates.isEmpty()) listOf(maxHz) else rates) to maxHz
  }
  var subtitleCues by remember { mutableStateOf<List<String>>(emptyList()) }
  val audioManager = remember(context) {
    context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  }
  var brightnessLevel by remember {
    mutableFloatStateOf(readInitialBrightness(activity, context))
  }

  // Extension providers are useless without their request headers: most CDNs
  // answer 403 when the Referer/Origin the extractor negotiated is missing.
  // The factory reads the latest headers from a holder, so switching sources never
  // rebuilds (and never re-buffers) the player.
  val headerHolder = remember {
    java.util.concurrent.atomic.AtomicReference<Map<String, String>>(emptyMap())
  }
  val switchingDecoderRef = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
  var pendingDecoderSwitchPosMs by remember { mutableStateOf<Long?>(null) }
  var pendingDecoderSwitchWasPlaying by remember { mutableStateOf(true) }
  var activeVideoDecoderName by remember { mutableStateOf<String?>(null) }
  val isSoftwareVideoDecoder = activeVideoDecoderName?.let { name ->
    name.contains("ffmpeg", ignoreCase = true) ||
      name.contains("c2.android.", ignoreCase = true) ||
      name.contains("OMX.google.", ignoreCase = true)
  } ?: false
  val decoderBadge = activeVideoDecoderName?.let { if (isSoftwareVideoDecoder) "SW" else "HW" }
    ?: if (playerSettings.activeDecoderMode == DecoderMode.SOFTWARE) "SW" else null

  val exoPlayer = remember(context, playerSettings.decoderMode) {
    val httpFactory = object : DataSource.Factory {
      override fun createDataSource(): DataSource =
        DefaultHttpDataSource.Factory()
          .setDefaultRequestProperties(headerHolder.get())
          .setAllowCrossProtocolRedirects(true)
          .setUserAgent(
            "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) " +
              "Chrome/120.0.0.0 Safari/537.36"
          )
          .createDataSource()
    }
    val loadControl = DefaultLoadControl.Builder()
      .setBufferDurationsMs(
        /* minBufferMs = */ 30_000,
        /* maxBufferMs = */ 90_000,
        /* bufferForPlaybackMs = */ 3_000,
        /* bufferForPlaybackAfterRebufferMs = */ 5_000
      )
      .setTargetBufferBytes(DIRECT_MAX_BUFFER_BYTES)
      .setPrioritizeTimeOverSizeThresholds(false)
      .build()
    val audioAttributes = AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
      .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_NEVER)
      .build()
    val extMode = if (playerSettings.activeDecoderMode == DecoderMode.SOFTWARE) {
      DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
    } else {
      DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
    }
    val renderersFactory = NextRenderersFactory(context)
      // Prefer hardware MediaCodec in AUTO mode; automatically fall back to bundled FFmpeg
      // software decode (e.g., 10-bit HEVC) when hardware cannot handle it.
      .setExtensionRendererMode(extMode)
      .setEnableDecoderFallback(true)
    android.util.Log.i(
      "CineraPlayer",
      "NextLib FFmpeg available=${FfmpegLibrary.isAvailable()} version=${FfmpegLibrary.getVersion()} mode=${playerSettings.activeDecoderMode.name}"
    )
    ExoPlayer.Builder(context, renderersFactory)
      .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
      .setLoadControl(loadControl)
      .setMediaSourceFactory(
        DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpFactory))
          .setSubtitleParserFactory(subtitleParserFactory)
      )
      .build()
      .apply {
        playWhenReady = true
        addAnalyticsListener(object : AnalyticsListener {
          override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
          ) {
            activeVideoDecoderName = decoderName
            android.util.Log.i(
              "CineraPlayer",
              "Video decoder initialized: $decoderName (${initializationDurationMs}ms)"
            )
          }
        })
      }
  }

  // Detach the video surface before navigating away. Navigation Compose keeps
  // the outgoing screen composed for its exit transition; without this the
  // PlayerView's SurfaceView keeps drawing the last decoded frame over the
  // destination until onDispose runs at the end of that transition.
  val hidePlayerForExit: () -> Unit = {
    if (!exiting) {
      exiting = true
      runCatching { exoPlayer.pause() }
      runCatching { exoPlayer.clearVideoSurface() }
      playerViewRef.value?.let { view ->
        runCatching { view.player = null }
        view.visibility = View.GONE
      }
    }
  }
  val exitPlayer: () -> Unit = {
    hidePlayerForExit()
    onExit()
  }

  // Subtitle timing is baked into parsed cues, so a non-zero offset change
  // re-prepares the current MediaItem at the same position. Re-setting the
  // same item lets embedded and side-loaded text tracks run through the
  // offset parser again while keeping play state, track selection, the
  // torrent loopback source, cast state and PiP untouched.
  fun applySubtitleStyleChange(next: SubtitleStyle) {
    val clampedOffsetMs = SubtitleOffsetParserFactory.clampOffsetMs(next.subtitleOffsetMs)
    val normalized = next.copy(subtitleOffsetMs = clampedOffsetMs)
    val offsetChanged = clampedOffsetMs != subtitleOffsetMs.get()
    subtitleStyle = normalized
    normalized.save(prefs)
    if (!offsetChanged) return
    subtitleOffsetMs.set(clampedOffsetMs)

    val currentItem = exoPlayer.currentMediaItem ?: return
    if (loadedUrlKey == null) return
    val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
    val wasPlaying = exoPlayer.playWhenReady
    val trackSelection = exoPlayer.trackSelectionParameters
    val playbackParameters = exoPlayer.playbackParameters
    subtitleCues = emptyList()
    playerError = null
    playerErrorHttpCode = null
    playerErrorIsCodecUnsupported = false
    // Let onTracksChanged resolve the preferred embedded track again for the
    // fresh track groups, the same way the initial prepare does.
    embeddedSubAutoAppliedForUrl = null
    exoPlayer.setMediaItem(currentItem, positionMs)
    exoPlayer.prepare()
    exoPlayer.trackSelectionParameters = trackSelection
    exoPlayer.setPlaybackParameters(playbackParameters)
    exoPlayer.playWhenReady = wasPlaying
  }

  // Forward TorrentStreamState.Ready loopback URL to PlayerViewModel
  LaunchedEffect(torrentState) {
    val ready = torrentState as? TorrentStreamState.Ready ?: return@LaunchedEffect
    viewModel.onTorrentStreamReady(ready.localStreamUrl)
  }

  // Load media URL (and seamlessly attach/update selected online subtitle track)
  LaunchedEffect(exoPlayer, uiState.resolvedStreamUrl, uiState.selectedSubtitle, uiState.request?.headers) {
    val url = uiState.resolvedStreamUrl ?: return@LaunchedEffect
    // Set before prepare(): the data source factory is consulted when the media
    // source is built, which happens on the line below.
    headerHolder.set(uiState.request?.headers.orEmpty())
    val decoderSwitchPos = pendingDecoderSwitchPosMs
    val isDecoderSwitch = decoderSwitchPos != null
    val isSameVideo = loadedUrlKey == url
    val preservePos = when {
      isDecoderSwitch -> decoderSwitchPos
      isSameVideo -> exoPlayer.currentPosition.coerceAtLeast(0L)
      else -> uiState.resumePositionMs
    }
    val wasPlaying = when {
      isDecoderSwitch -> pendingDecoderSwitchWasPlaying
      isSameVideo -> exoPlayer.playWhenReady
      else -> true
    }
    if (isDecoderSwitch) {
      pendingDecoderSwitchPosMs = null
      activeVideoDecoderName = null
    }

    playerError = null
    playerErrorHttpCode = null
    playerErrorIsCodecUnsupported = false
    if (!isSameVideo && !isDecoderSwitch) {
      externalCompleted = false
      lastExternalPositionMs = null
      lastExternalDurationMs = 0L
      activeVideoDecoderName = null
    }
    isBuffering = true

    subtitleCues = emptyList()
    val mediaItemBuilder = Media3Item.Builder().setUri(Uri.parse(url))
    val sub = uiState.selectedSubtitle
    if (sub != null) {
      val mimeType = SubtitleMime.infer(sub.url, sub.label)
      val subtitleConfig = Media3Item.SubtitleConfiguration.Builder(Uri.parse(sub.url))
        .setMimeType(mimeType)
        .setLanguage(sub.langCode)
        .setLabel(sub.displayLanguage)
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
        .build()
      mediaItemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))
    }

    exoPlayer.setMediaItem(mediaItemBuilder.build())
    // Default audio/subtitle language preferences drive track selection.
    // "Off" must also silence subtitles embedded in the container (many MKV/HLS
    // streams auto-select one from the device language). Text tracks stay
    // enabled when the user picks an online subtitle or chooses a language.
    applyTrackPreferences(
      player = exoPlayer,
      audioCode = playerSettings.audioCode,
      subtitleCode = playerSettings.subtitleCode,
      hasOnlineSubtitle = sub != null
    )
    exoPlayer.prepare()
    if (preservePos > 3_000L) {
      exoPlayer.seekTo(preservePos)
    }
    exoPlayer.setPlaybackSpeed(playbackSpeed)
    // Direct / CloudStream streams hold playback until ~3% (clamped 10s–45s) is
    // buffered so the Logo-Fill loader finishes cleanly before the film starts.
    // Magnet streams already pre-buffer inside TorrentStreamEngine.
    val waitForDirectBuffer = !uiState.isMagnetPlayback && !isSameVideo && !isDecoderSwitch
    exoPlayer.playWhenReady = if (waitForDirectBuffer) false else wasPlaying
    if (!isSameVideo && (uiState.isMagnetPlayback || isDecoderSwitch)) {
      directBufferReady = true
      directOverlayReleased = true
    } else if (!isSameVideo) {
      directBufferReady = false
      directOverlayReleased = false
      directBufferProgress = 0f
      directBufferedAheadMs = 0L
      directBufferTargetMs = DIRECT_BUFFER_FALLBACK_MS
    }
    loadedUrlKey = url
  }

  // Language preferences are live: changing them in Settings while a title is
  // loaded (or on the next episode) re-applies track selection without
  // re-preparing the media.
  LaunchedEffect(
    exoPlayer,
    playerSettings.audioLanguage,
    playerSettings.subtitleLanguage,
    uiState.selectedSubtitle,
    loadedUrlKey
  ) {
    if (loadedUrlKey == null) return@LaunchedEffect
    applyTrackPreferences(
      player = exoPlayer,
      audioCode = playerSettings.audioCode,
      subtitleCode = playerSettings.subtitleCode,
      hasOnlineSubtitle = uiState.selectedSubtitle != null
    )
  }

  // Online subtitle fallback: if the user configured a default subtitle
  // language, no embedded track matched, and online subtitles are available,
  // auto-select the first matching online subtitle once per stream.
  LaunchedEffect(
    uiState.subtitles,
    loadedUrlKey,
    playerSettings.subtitleCode,
    uiState.selectedSubtitle
  ) {
    val urlKey = loadedUrlKey ?: return@LaunchedEffect
    val preferredSub = playerSettings.subtitleCode
    if (
      preferredSub.isNullOrBlank() ||
      preferredSub == PlayerPrefs.SUBTITLE_OFF_CODE ||
      uiState.selectedSubtitle != null ||
      onlineSubAutoAppliedForUrl == urlKey ||
      uiState.subtitles.isEmpty()
    ) return@LaunchedEffect

    if (hasSelectedTextTrack(exoPlayer.currentTracks)) return@LaunchedEffect

    val match = uiState.subtitles.firstOrNull { sub ->
      matchesLanguageCode(preferredSub, sub.langCode, sub.displayLanguage.ifBlank { sub.label })
    }
    if (match != null) {
      onlineSubAutoAppliedForUrl = urlKey
      viewModel.selectSubtitle(match)
    }
  }

  // Attach ExoPlayer listener and ensure clean release + watch-progress persistence
  DisposableEffect(exoPlayer) {
    val listener = object : Player.Listener {
      override fun onRenderedFirstFrame() {
        hasRenderedFirstFrame = true
      }

      override fun onIsPlayingChanged(playing: Boolean) {
        isPlaying = playing
      }

      override fun onPlaybackStateChanged(playbackState: Int) {
        isBuffering = playbackState == Player.STATE_BUFFERING
        if (playbackState == Player.STATE_READY) {
          durationMs = exoPlayer.duration.coerceAtLeast(0L)
          audioTracks = extractAudioTracks(exoPlayer.currentTracks)
        }
      }

      override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.width > 0 && videoSize.height > 0) {
          videoWidth = videoSize.width
          videoHeight = videoSize.height
        }
      }

      override fun onTracksChanged(tracks: Tracks) {
        audioTracks = extractAudioTracks(tracks)
        extractSelectedVideoMetadata(tracks)?.let { (fps, meta) ->
          if (fps > 1f) sourceFrameRate = fps
          videoColorMetadata = meta
        }
        val urlKey = loadedUrlKey
        val preferredSub = playerSettings.subtitleCode
        if (
          urlKey != null &&
          embeddedSubAutoAppliedForUrl != urlKey &&
          uiState.selectedSubtitle == null &&
          !preferredSub.isNullOrBlank() &&
          preferredSub != PlayerPrefs.SUBTITLE_OFF_CODE
        ) {
          if (autoSelectEmbeddedSubtitle(exoPlayer, tracks, preferredSub)) {
            embeddedSubAutoAppliedForUrl = urlKey
          }
        }
      }

      override fun onCues(cueGroup: CueGroup) {
        subtitleCues = cueGroup.cues.mapNotNull { cue ->
          cue.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        }
      }

      override fun onPlayerError(error: PlaybackException) {
        isBuffering = false
        val httpError = error.cause as? HttpDataSource.InvalidResponseCodeException
        playerErrorHttpCode = httpError?.responseCode
        val codecUnsupported = isCodecUnsupportedError(error)
        playerErrorIsCodecUnsupported = codecUnsupported
        playerError = when {
          httpError != null -> "Source error (HTTP ${httpError.responseCode})"
          codecUnsupported -> formatCodecErrorMessage(error)
          else -> error.localizedMessage ?: "Playback error (${error.errorCodeName})"
        }
      }
    }
    exoPlayer.addListener(listener)
    onDispose {
      val isDecoderSwitch = switchingDecoderRef.getAndSet(false)
      if (!externalCompleted) {
        val exoPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val extPos = lastExternalPositionMs ?: 0L
        val pos = if (playerError != null && extPos > 0L) extPos else maxOf(exoPos, extPos)
        val dur = maxOf(exoPlayer.duration.coerceAtLeast(0L), lastExternalDurationMs)
        viewModel.saveProgress(pos, dur)
      }
      exoPlayer.removeListener(listener)
      exoPlayer.release()
      if (!isDecoderSwitch) {
        viewModel.stopPlayback()
      }
    }
  }

  // Poll playback progress & periodically persist Continue Watching to Room
  LaunchedEffect(exoPlayer, loadedUrlKey, uiState.isMagnetPlayback) {
    var ticks = 0
    var readyWaitMs = 0L
    var postBufferWaitMs = 0L
    while (true) {
      currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration
      if (dur > 0L) durationMs = dur

      val waitingDirect =
        loadedUrlKey != null &&
          !uiState.isMagnetPlayback &&
          !directBufferReady &&
          playerError == null

      if (waitingDirect) {
        if (exoPlayer.isCurrentMediaItemLive) {
          // A live playlist has no fixed duration to pre-buffer; start as soon
          // as the player has a live window instead of waiting for a target.
          directBufferProgress = 1f
          directBufferReady = true
          exoPlayer.playWhenReady = true
          delay(DIRECT_BUFFER_POLL_MS)
          continue
        }
        val targetMs = computeDirectBufferTargetMs(durationMs)
        directBufferTargetMs = targetMs
        val bufferedAheadMs = (exoPlayer.bufferedPosition - currentPositionMs).coerceAtLeast(0L)
        directBufferedAheadMs = bufferedAheadMs
        directBufferProgress = (bufferedAheadMs.toFloat() / targetMs.toFloat()).coerceIn(0f, 1f)

        val pbState = exoPlayer.playbackState
        if (pbState == Player.STATE_READY) {
          readyWaitMs += DIRECT_BUFFER_POLL_MS
        }
        val reachedTarget = bufferedAheadMs >= targetMs
        val streamEnded = pbState == Player.STATE_ENDED
        val timedOutAfterReady = readyWaitMs >= DIRECT_BUFFER_MAX_WAIT_MS
        if (reachedTarget || streamEnded || timedOutAfterReady) {
          directBufferProgress = 1f
          directBufferReady = true
          exoPlayer.playWhenReady = true
        }
        delay(DIRECT_BUFFER_POLL_MS)
        continue
      }

      if (loadedUrlKey != null && !uiState.isMagnetPlayback && directBufferReady && !directOverlayReleased) {
        if (hasRenderedFirstFrame) {
          directOverlayReleased = true
        } else {
          postBufferWaitMs += DIRECT_BUFFER_POLL_MS
          if (postBufferWaitMs >= 2_000L) {
            directOverlayReleased = true
          }
          delay(DIRECT_BUFFER_POLL_MS)
          continue
        }
      }

      ticks++
      if (ticks % 10 == 0 && currentPositionMs > 3_000L) {
        viewModel.saveProgress(currentPositionMs, durationMs)
      }
      delay(1_000L)
    }
  }

  // Auto-hide controls after 5 seconds during active playback
  LaunchedEffect(showControls, showSubtitlePicker, showAudioPicker, showEpisodesDrawer, showSourcesDrawer, isPlaying, lastInteractionTick) {
    if (showControls && !showSubtitlePicker && !showAudioPicker && !showEpisodesDrawer && !showSourcesDrawer && isPlaying && uiState.resolvedStreamUrl != null) {
      delay(5_000L)
      showControls = false
    }
  }

  LaunchedEffect(Unit) {
    try {
      rootFocusRequester.requestFocus()
    } catch (_: Throwable) {
    }
  }

  // When a source fails to start, fetch the alternatives once and try the next
  // playable one automatically. A second failure stops and leaves the error
  // card, so a broken title cannot loop forever.
  LaunchedEffect(playerError) {
    if (playerError != null && autoFallbackCount < 1) {
      viewModel.openWatchSources()
    }
  }
  LaunchedEffect(
    playerError,
    uiState.watchStreams,
    uiState.isLoadingWatchStreams,
    uiState.watchStreamsDone
  ) {
    if (playerError == null || autoFallbackCount >= 1) return@LaunchedEffect
    if (uiState.isLoadingWatchStreams || !uiState.watchStreamsDone) return@LaunchedEffect
    val activeId = uiState.activeStreamId
    val next = uiState.watchStreams.firstOrNull { stream ->
      stream.id != activeId &&
        stream.kind != StreamKind.EXTERNAL_LINK &&
        (!stream.url.isNullOrBlank() || !stream.magnetUri.isNullOrBlank())
    } ?: return@LaunchedEffect
    autoFallbackCount++
    val position = maxOf(
      exoPlayer.currentPosition.coerceAtLeast(0L),
      uiState.resumePositionMs
    )
    viewModel.saveProgress(position, exoPlayer.duration.coerceAtLeast(0L))
    playerError = null
    playerErrorHttpCode = null
    playerErrorIsCodecUnsupported = false
    loadedUrlKey = null
    viewModel.playStream(next, startPositionMs = position)
  }

  fun bumpControls() {
    showControls = true
    lastInteractionTick = System.currentTimeMillis()
  }

  fun seekRelative(deltaMs: Long, bump: Boolean = true) {
    val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
    exoPlayer.seekTo(if (durationMs > 0L) target.coerceAtMost(durationMs) else target)
    currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
    if (bump) bumpControls()
  }

  fun togglePlayPause(bump: Boolean = true): Boolean {
    val willPlay = !exoPlayer.playWhenReady
    if (willPlay) exoPlayer.play() else exoPlayer.pause()
    if (bump) bumpControls()
    return willPlay
  }

  fun readVolumeFraction(): Float {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
    return (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
  }

  fun applyVolumeFraction(fraction: Float) {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val index = (fraction.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
    runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0) }
  }

  fun applyBrightnessFraction(fraction: Float) {
    val clamped = fraction.coerceIn(0.01f, 1f)
    brightnessLevel = clamped
    val window = activity?.window ?: return
    runCatching {
      val attributes = window.attributes
      attributes.screenBrightness = clamped
      window.attributes = attributes
    }
  }

  fun cycleSpeed() {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
    val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
    playbackSpeed = next
    exoPlayer.setPlaybackSpeed(next)
    bumpControls()
  }

  fun selectAudioTrack(option: PlayerAudioOption) {
    val audioGroups = exoPlayer.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
    val targetGroup = audioGroups.getOrNull(option.groupIndex) ?: return
    val override = TrackSelectionOverride(targetGroup.mediaTrackGroup, listOf(option.trackIndex))
    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
      .buildUpon()
      .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
      .addOverride(override)
      .build()
    audioTracks = extractAudioTracks(exoPlayer.currentTracks)
    bumpControls()
  }

  val externalPlayerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    val parsed = ExternalPlayerHelper.parseResult(result.data) ?: return@rememberLauncherForActivityResult
    val resolvedDur = maxOf(parsed.durationMs ?: 0L, durationMs, lastExternalDurationMs)
    if (parsed.completed) {
      val finalDur = resolvedDur.coerceAtLeast(1L)
      externalCompleted = true
      lastExternalPositionMs = finalDur
      lastExternalDurationMs = finalDur
      currentPositionMs = finalDur
      viewModel.markCurrentWatched(finalDur)
      Toast.makeText(context, "Marked watched from external player", Toast.LENGTH_SHORT).show()
    } else if ((parsed.positionMs ?: 0L) > 3_000L) {
      val pos = parsed.positionMs!!
      externalCompleted = false
      lastExternalPositionMs = pos
      lastExternalDurationMs = resolvedDur
      currentPositionMs = pos
      viewModel.saveProgress(pos, resolvedDur)
      if (playerError == null) {
        exoPlayer.seekTo(if (resolvedDur > 0L) pos.coerceAtMost(resolvedDur) else pos)
      }
      Toast.makeText(context, "Synced progress (${formatDurationMs(pos)})", Toast.LENGTH_SHORT).show()
    }
  }

  fun openExternalPlayer() {
    val request = uiState.request ?: return
    val streamUrl = uiState.resolvedStreamUrl
    if (streamUrl.isNullOrBlank()) {
      Toast.makeText(context, "Stream is still loading…", Toast.LENGTH_SHORT).show()
      return
    }
    exoPlayer.pause()
    val startPosMs = maxOf(
      exoPlayer.currentPosition.coerceAtLeast(0L),
      uiState.resumePositionMs.coerceAtLeast(0L),
      lastExternalPositionMs ?: 0L
    )
    val intent = ExternalPlayerHelper.buildIntent(
      streamUrl = streamUrl,
      request = request,
      positionMs = startPosMs,
      selectedSubtitle = uiState.selectedSubtitle,
      headers = request.headers
    )
    try {
      externalPlayerLauncher.launch(Intent.createChooser(intent, "Open with"))
    } catch (_: ActivityNotFoundException) {
      Toast.makeText(context, "No external video player found", Toast.LENGTH_SHORT).show()
    } catch (_: Throwable) {
      Toast.makeText(context, "Could not launch external player", Toast.LENGTH_SHORT).show()
    }
  }

  fun enterPictureInPicture() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
      // Match the decoded video's aspect ratio so an ultrawide film is not
      // letterboxed inside a 16:9 thumbnail. Fall back to 16:9 before the
      // first frame reports its size.
      val videoSize = exoPlayer.videoSize
      val ratio = if (videoSize.width > 0 && videoSize.height > 0) {
        val value = videoSize.width.toFloat() / videoSize.height.toFloat()
        // The system throws IllegalArgumentException outside 0.418..2.39,
        // and scope films sit right at or past the upper edge (2.40:1).
        when {
          value > 2.38f -> Rational(238, 100)
          value < 0.42f -> Rational(42, 100)
          else -> Rational(videoSize.width, videoSize.height)
        }
      } else {
        Rational(16, 9)
      }
      val params = PictureInPictureParams.Builder()
        .setAspectRatio(ratio)
        .setSeamlessResizeEnabled(true)
        .build()
      runCatching { activity.enterPictureInPictureMode(params) }
        .onFailure {
          Toast.makeText(context, "Picture-in-Picture is not available right now.", Toast.LENGTH_SHORT).show()
        }
    } else {
      Toast.makeText(
        context,
        "Picture-in-Picture needs Android 8 or newer.",
        Toast.LENGTH_SHORT
      ).show()
    }
    bumpControls()
  }

  fun openCastDialog() {
    if (uiState.request == null) return
    showCastDialog = true
    bumpControls()
  }

  val episodeStreamVisible = uiState.pendingEpisodeForStreams != null &&
    (uiState.pendingEpisodeStreams.isNotEmpty() || uiState.pendingEpisodeDone)

  val anyModalOpen = showSubtitlePicker || showAudioPicker || showEpisodesDrawer ||
    showSourcesDrawer || episodeStreamVisible || showCastDialog || showXRay || showEnhancePanel

  // Keep the PlayerView's fit mode in sync with the Screen chip.
  LaunchedEffect(screenMode) {
    playerViewRef.value?.resizeMode = screenMode.resizeMode
  }

  // Entering PiP shrinks the whole composition into the thumbnail; every
  // overlay must be gone before that happens, or the OSD covers the video.
  LaunchedEffect(inPip) {
    if (inPip) {
      showControls = false
      showSubtitlePicker = false
      showAudioPicker = false
      showEpisodesDrawer = false
      showSourcesDrawer = false
      showXRay = false
      showEnhancePanel = false
      viewModel.clearPendingEpisodeStreams()
      viewModel.cancelWatchSources()
    }
  }

  BackHandler {
    when {
      showXRay -> {
        showXRay = false
        bumpControls()
      }
      showEnhancePanel -> {
        showEnhancePanel = false
        bumpControls()
      }
      episodeStreamVisible -> {
        viewModel.clearPendingEpisodeStreams()
        showEpisodesDrawer = true
        bumpControls()
      }
      showSourcesDrawer -> {
        showSourcesDrawer = false
        bumpControls()
      }
      showEpisodesDrawer -> {
        showEpisodesDrawer = false
        bumpControls()
      }
      showAudioPicker -> {
        showAudioPicker = false
        bumpControls()
      }
      showSubtitlePicker -> {
        showSubtitlePicker = false
        bumpControls()
      }
      else -> exitPlayer()
    }
  }

  var isBufferingCancelFocused by remember { mutableStateOf(false) }
  val magnetWaiting = uiState.isMagnetPlayback && uiState.resolvedStreamUrl == null
  val directInitialBuffering =
    !uiState.isMagnetPlayback &&
      playerError == null &&
      (uiState.resolvedStreamUrl == null || !directBufferReady || (!hasRenderedFirstFrame && !directOverlayReleased))
  val showLogoBuffering = (magnetWaiting || directInitialBuffering) && !inPip

  LaunchedEffect(showControls, anyModalOpen, inPip, showLogoBuffering, playerError) {
    if (showLogoBuffering && !anyModalOpen && !inPip) {
      isBufferingCancelFocused = false
      runCatching { rootFocusRequester.requestFocus() }
    } else if (!anyModalOpen && !inPip && !showLogoBuffering && playerError == null) {
      if (showControls) {
        delay(60L)
        runCatching { playPauseFocusRequester.requestFocus() }
      } else {
        runCatching { rootFocusRequester.requestFocus() }
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(Color.Black)
      .focusRequester(rootFocusRequester)
      .focusable()
      .onPreviewKeyEvent { keyEvent ->
        if (anyModalOpen) return@onPreviewKeyEvent false
        if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        if (showLogoBuffering) {
          return@onPreviewKeyEvent when (keyEvent.nativeKeyEvent.keyCode) {
            AndroidKeyEvent.KEYCODE_DPAD_CENTER,
            AndroidKeyEvent.KEYCODE_ENTER,
            AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> !isBufferingCancelFocused
            else -> false
          }
        }
        when (keyEvent.nativeKeyEvent.keyCode) {
          AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
          AndroidKeyEvent.KEYCODE_SPACE -> {
            togglePlayPause()
            true
          }
          AndroidKeyEvent.KEYCODE_DPAD_CENTER,
          AndroidKeyEvent.KEYCODE_ENTER,
          AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
            if (!showControls) {
              togglePlayPause()
              true
            } else {
              bumpControls()
              false
            }
          }
          AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
            seekRelative(-10_000L)
            true
          }
          AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
            seekRelative(10_000L)
            true
          }
          AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
            if (!showControls) {
              seekRelative(-10_000L)
              true
            } else {
              bumpControls()
              false
            }
          }
          AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
            if (!showControls) {
              seekRelative(10_000L)
              true
            } else {
              bumpControls()
              false
            }
          }
          AndroidKeyEvent.KEYCODE_DPAD_UP,
          AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
            bumpControls()
            false
          }
          else -> false
        }
      }
      .testTag("player_screen")
  ) {
    // 1. Video Surface: SmoothMotion + GPU Enhance GLSurfaceView when active, else PlayerView
    val keepScreenAwake = isPlaying || isBuffering
    if (useGlSurface) {
      val glScaleMode = when (screenMode) {
        PlayerScreenMode.FIT, PlayerScreenMode.ORIGINAL -> VideoScaleMode.FIT
        PlayerScreenMode.FILL -> VideoScaleMode.CROP
        PlayerScreenMode.STRETCH -> VideoScaleMode.STRETCH
      }
      SmoothMotionSurface(
        config = svpConfig,
        scaleMode = glScaleMode,
        videoWidth = videoWidth,
        videoHeight = videoHeight,
        sourceFrameRate = sourceFrameRate,
        hdrSource = videoColorMetadata.isHdr,
        videoColorMetadata = videoColorMetadata,
        isPlaying = isPlaying,
        keepScreenAwake = keepScreenAwake,
        streamResetToken = loadedUrlKey,
        displayRefreshRates = displayRefreshRates,
        maxDisplayHz = maxDisplayHz,
        onDecoderSurfaceReady = { surface ->
          playerViewRef.value?.let { it.player = null }
          playerViewRef.value = null
          exoPlayer.setVideoSurface(surface)
        },
        onDecoderSurfaceReleased = { surface ->
          if (surface != null) {
            runCatching { exoPlayer.clearVideoSurface(surface) }
          } else {
            runCatching { exoPlayer.clearVideoSurface() }
          }
        },
        onTelemetryUpdate = { motionTelemetry = it },
        modifier = Modifier.fillMaxSize()
      )
    } else {
      AndroidView(
        factory = { ctx ->
          PlayerView(ctx).apply {
            player = exoPlayer
            useController = false
            keepScreenOn = keepScreenAwake
            resizeMode = screenMode.resizeMode
            // Captions are drawn by PlayerSubtitleOverlay in Compose; hiding the
            // built-in SubtitleView stops it being zoomed/cropped in Fill mode.
            subtitleView?.visibility = View.GONE
            playerViewRef.value = this
          }
        },
        update = { view ->
          if (view.player !== exoPlayer) {
            view.player = exoPlayer
          }
          view.keepScreenOn = keepScreenAwake
          view.resizeMode = screenMode.resizeMode
        },
        onRelease = { view ->
          runCatching { view.player = null }
          if (playerViewRef.value === view) {
            playerViewRef.value = null
          }
        },
        modifier = Modifier.fillMaxSize()
      )
    }

    // 2. Logo-Fill Buffering Overlay (shown during initial torrent AND CloudStream / Direct HTTP buffering)
    if (showLogoBuffering) {
      LogoFillBufferingOverlay(
        title = uiState.request?.title ?: if (uiState.isMagnetPlayback) "Magnet Stream" else "Loading Stream",
        subtitle = uiState.request?.subtitle.orEmpty(),
        logoUrl = uiState.request?.logoUrl,
        backdropUrl = uiState.request?.backdropUrl ?: uiState.request?.posterUrl,
        torrentState = torrentState,
        isMagnet = uiState.isMagnetPlayback,
        directBufferProgress = directBufferProgress,
        directBufferedAheadMs = directBufferedAheadMs,
        directBufferTargetMs = directBufferTargetMs,
        showBufferInfo = playerSettings.showBufferInfo,
        onCancel = exitPlayer,
        onCancelFocusChanged = { isBufferingCancelFocused = it }
      )
    } else if (playerError != null) {
      // 3. Playback Error Card
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(CinemaObsidian.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
      ) {
        Surface(
          modifier = Modifier
            .widthIn(max = 520.dp)
            .padding(24.dp),
          shape = RoundedCornerShape(18.dp),
          color = CinemaSurface,
          border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.error)
        ) {
          Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            val canOpenExternal = !uiState.resolvedStreamUrl.isNullOrBlank()
            Text(
              text = if (playerErrorIsCodecUnsupported) "Codec Not Supported" else "Playback Interrupted",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground,
              textAlign = TextAlign.Center
            )
            Text(
              text = playerError ?: "Unable to decode video stream.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center
            )
            if (playerErrorIsCodecUnsupported) {
              Text(
                text = "This device's ExoPlayer decoder cannot play this format (often 10-bit HEVC or HDR). Tap Open External for VLC, mpv, or MX Player, or Pick Source for an x264 / 8-bit stream.",
                style = MaterialTheme.typography.bodySmall,
                color = ProjectorAmber.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("player_error_codec_hint")
              )
            } else if (playerErrorHttpCode in setOf(403, 404, 410)) {
              Text(
                text = "This stream link may have expired or requires refreshed headers. Pick another source to resume from your saved position.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
              )
            }
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
              verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              if (canOpenExternal) {
                TvActionButton(
                  label = "Open External",
                  icon = Icons.AutoMirrored.Filled.OpenInNew,
                  onClick = ::openExternalPlayer,
                  primary = playerErrorIsCodecUnsupported,
                  tag = "player_error_open_external"
                )
              }
              TvActionButton(
                label = "Pick Source",
                onClick = {
                  playerError = null
                  playerErrorHttpCode = null
                  playerErrorIsCodecUnsupported = false
                  viewModel.openWatchSources()
                  showSourcesDrawer = true
                  bumpControls()
                },
                primary = !playerErrorIsCodecUnsupported || !canOpenExternal,
                tag = "player_error_pick_source"
              )
              TvActionButton(
                label = "Retry",
                onClick = {
                  playerError = null
                  playerErrorHttpCode = null
                  playerErrorIsCodecUnsupported = false
                  loadedUrlKey = null
                  uiState.request?.let { viewModel.startPlayback(it) }
                },
                primary = false,
                tag = "player_error_retry"
              )
              TvActionButton(
                label = "Close Player",
                icon = Icons.Filled.Close,
                onClick = exitPlayer,
                primary = false,
                tag = "player_error_close"
              )
            }
          }
        }
      }
    } else {
      // 0. Touch gestures on the video surface: single tap toggles the OSD,
      // double tap seeks -10s/+10s or plays/pauses, vertical swipe on the left
      // adjusts volume and on the right adjusts brightness.
      PlayerGestureSurface(
        enabled = !anyModalOpen && !inPip,
        onTap = {
          if (showControls) showControls = false else bumpControls()
        },
        onSeekBy = { delta -> seekRelative(delta, bump = false) },
        onTogglePlayPause = { togglePlayPause(bump = false) },
        currentBrightness = { brightnessLevel },
        onBrightnessChange = ::applyBrightnessFraction,
        currentVolume = ::readVolumeFraction,
        onVolumeChange = ::applyVolumeFraction
      )

      // Compose-drawn subtitles: independent of the PlayerView zoom, and
      // styled by the user's colour/size/background choices.
      if (!inPip && !anyModalOpen && uiState.selectedSubtitle != null && subtitleCues.isNotEmpty()) {
        PlayerSubtitleOverlay(
          cues = subtitleCues,
          style = subtitleStyle,
          bottomPadding = if (showControls) 118.dp else 24.dp,
          modifier = Modifier.align(Alignment.BottomCenter)
        )
      }

      // Center buffering spinner when ExoPlayer buffers mid-stream.
      // Suppressed in PiP: a 54dp spinner fills the thumbnail.
      if (isBuffering && !inPip) {
        CircularProgressIndicator(
          color = ProjectorAmber,
          modifier = Modifier
            .align(Alignment.Center)
            .size(54.dp)
        )
      }

      val isSeries = uiState.request?.mediaType == MediaType.SERIES && uiState.seriesEpisodes.isNotEmpty()

      // 4. Player OSD: top (back / cast / PiP) and the bottom dock (transport + settings rail).
      // Never drawn in PiP — the PiP window shows the video only.
      AnimatedVisibility(
        visible = showControls && !anyModalOpen && !inPip,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
      ) {
        PlayerOverlay(
          title = uiState.request?.title ?: "Now Playing",
          subtitle = uiState.request?.subtitle.orEmpty(),
          isPlaying = isPlaying,
          isBuffering = isBuffering,
          currentPositionMs = currentPositionMs,
          durationMs = durationMs,
          playbackSpeed = playbackSpeed,
          screenMode = screenMode,
          telemetryEnabled = telemetryEnabled,
          torrentState = torrentState,
          isSeries = isSeries,
          audioTrackCount = audioTracks.size,
          subtitleLabel = uiState.selectedSubtitle?.displayLanguage,
          onBack = exitPlayer,
          onCast = ::openCastDialog,
          onPictureInPicture = ::enterPictureInPicture,
          onTogglePlay = { togglePlayPause() },
          onSeek = { target ->
            exoPlayer.seekTo(target)
            currentPositionMs = target
            bumpControls()
          },
          onSeekRelative = { delta -> seekRelative(delta) },
          onOpenAudio = {
            audioTracks = extractAudioTracks(exoPlayer.currentTracks)
            showAudioPicker = true
            bumpControls()
          },
          onOpenSubtitles = {
            showSubtitlePicker = true
            if (uiState.subtitles.isEmpty() && !uiState.isLoadingSubtitles) {
              viewModel.loadOnlineSubtitles()
            }
            bumpControls()
          },
          onToggleTelemetry = {
            telemetryEnabled = !telemetryEnabled
            bumpControls()
          },
          onCycleScreenMode = {
            screenMode = screenMode.next()
            bumpControls()
          },
          onCycleSpeed = ::cycleSpeed,
          onOpenEpisodes = {
            viewModel.clearPendingEpisodeStreams()
            showEpisodesDrawer = true
            bumpControls()
          },
          onOpenSources = {
            // Loads from the resolver's cache when the same title was opened
            // recently, so the drawer can be populated before it slides in.
            viewModel.openWatchSources()
            showSourcesDrawer = true
            bumpControls()
          },
          xrayActive = showXRay,
          onOpenXRay = {
            xrayInitialTab = PlayerXRayTab.CAST
            showXRay = true
            bumpControls()
          },
          onOpenExternalPlayer = if (!uiState.resolvedStreamUrl.isNullOrBlank()) ::openExternalPlayer else null,
          decoderBadge = decoderBadge,
          decoderMode = playerSettings.activeDecoderMode,
          onSelectDecoderMode = { mode ->
            if (mode != playerSettings.activeDecoderMode) {
              pendingDecoderSwitchPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
              pendingDecoderSwitchWasPlaying = exoPlayer.playWhenReady
              switchingDecoderRef.set(true)
              loadedUrlKey = null
              PlayerPrefs.setDecoderMode(mode)
              Toast.makeText(context, "Decoder: ${mode.label}", Toast.LENGTH_SHORT).show()
            }
          },
          enhanceActive = svpConfig.requiresGlPipeline,
          onOpenEnhance = {
            showEnhancePanel = true
            bumpControls()
          },
          playPauseFocusRequester = playPauseFocusRequester
        )
      }

      // Skip Intro / Recap / Outro CTA pill (IntroDB + AniSkip)
      val activeSkipSegment = remember(uiState.skipSegments, currentPositionMs) {
        uiState.skipSegments.firstOrNull { seg ->
          currentPositionMs in seg.startMs until (seg.endMs - 1_000L)
        }
      }
      AnimatedVisibility(
        visible = activeSkipSegment != null && !anyModalOpen && !inPip,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.BottomEnd)
          .padding(
            end = 24.dp,
            bottom = if (showControls) 118.dp else 32.dp
          )
      ) {
        activeSkipSegment?.let { seg ->
          TvActionButton(
            label = seg.type.label,
            icon = Icons.Filled.SkipNext,
            onClick = {
              val target = if (durationMs > 0L) seg.endMs.coerceAtMost(durationMs) else seg.endMs
              exoPlayer.seekTo(target)
              currentPositionMs = target
            },
            primary = true,
            tag = "player_skip_segment_button"
          )
        }
      }

      // Inline X-Ray trivia snippet aligned beneath Title & Subtitle in the left
      // column. Drawn *after* PlayerOverlay so clicks and D-pad focus are never
      // intercepted when controls are showing. Controlled by PlayerPrefs.xrayMode.
      // Every time the snippet re-opens (false -> true) the next trivia fact is
      // shown, so repeated taps/pauses cycle through the whole list.
      val xrayTriviaList = uiState.xrayTrivia
      val xrayKey = uiState.request?.mediaId to uiState.request?.episodeId
      var xrayFactIndex by remember(xrayKey) { mutableIntStateOf(0) }
      var xrayHasShownOnce by remember(xrayKey) { mutableStateOf(false) }
      var lastXRaySnippetVisible by remember(xrayKey) { mutableStateOf(false) }
      val isCompactViewport = LocalUiMetrics.current.isCompact
      val showXRaySnippet = when (playerSettings.xrayMode) {
        XRayDisplayMode.WITH_CONTROLS -> showControls
        XRayDisplayMode.ON_PAUSE -> !isPlaying
      } && !isBuffering && !anyModalOpen && !inPip && xrayTriviaList.isNotEmpty()
      LaunchedEffect(showXRaySnippet, xrayKey) {
        if (showXRaySnippet && !lastXRaySnippetVisible) {
          if (xrayHasShownOnce && xrayTriviaList.size > 1) {
            xrayFactIndex = (xrayFactIndex + 1) % xrayTriviaList.size
          }
          xrayHasShownOnce = true
        }
        lastXRaySnippetVisible = showXRaySnippet
      }
      val xraySnippetFact = if (xrayTriviaList.isNotEmpty()) {
        xrayTriviaList.getOrNull(xrayFactIndex % xrayTriviaList.size)
      } else {
        null
      }
      AnimatedVisibility(
        visible = showXRaySnippet,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(
            start = if (isCompactViewport) 20.dp else 66.dp,
            top = if (isCompactViewport) 62.dp else 66.dp
          )
      ) {
        Crossfade(
          targetState = xraySnippetFact,
          animationSpec = tween(220),
          label = "player_xray_snippet"
        ) { fact ->
          if (fact != null) {
            PlayerTriviaSnippetChip(
              fact = fact,
              onClick = {
                xrayInitialTab = PlayerXRayTab.TRIVIA
                showXRay = true
                bumpControls()
              }
            )
          }
        }
      }

      // 5. Translucent side drawers: episodes on the left, pickers on the right.
      PlayerEpisodesPanel(
        visible = showEpisodesDrawer && !inPip,
        seriesTitle = uiState.request?.title ?: "Episodes",
        currentEpisodeId = uiState.request?.episodeId,
        nextEpisodeId = uiState.nextEpisode?.id,
        episodes = uiState.seriesEpisodes,
        onSelectEpisode = { ep ->
          // Same-provider auto-play handles the common case; the stream drawer
          // only appears if that provider has nothing for this episode.
          showEpisodesDrawer = false
          viewModel.playNextEpisode(ep)
        },
        onDismiss = {
          showEpisodesDrawer = false
          bumpControls()
        },
        watchedEpisodeIds = watchedEpisodeIds
      )

      PlayerAudioPanel(
        visible = showAudioPicker && !inPip,
        tracks = audioTracks,
        onSelect = { option ->
          selectAudioTrack(option)
          showAudioPicker = false
        },
        onDismiss = {
          showAudioPicker = false
          bumpControls()
        }
      )

      PlayerSubtitlePanel(
        visible = showSubtitlePicker && !inPip,
        subtitles = uiState.subtitles,
        selectedUrl = uiState.selectedSubtitle?.url,
        isLoading = uiState.isLoadingSubtitles,
        style = subtitleStyle,
        onStyleChange = { next ->
          applySubtitleStyleChange(next)
        },
        onSelect = { track ->
          viewModel.selectSubtitle(track)
          showSubtitlePicker = false
          bumpControls()
        },
        onRefresh = { viewModel.loadOnlineSubtitles() },
        onDismiss = {
          showSubtitlePicker = false
          bumpControls()
        }
      )

      PlayerEnhancePanel(
        visible = showEnhancePanel && !inPip,
        targetFpsMode = playerSettings.targetFpsMode,
        svpProfile = playerSettings.svpProfile,
        computeBackend = playerSettings.computeBackend,
        enhance = playerSettings.videoEnhance,
        showEnhanceHud = playerSettings.showEnhanceHud,
        telemetry = motionTelemetry,
        pipelineActive = svpConfig.requiresGlPipeline,
        onApplyPreset = PlayerPrefs::applyEnhancePreset,
        onTargetFpsChange = PlayerPrefs::setSmoothMotionTargetFps,
        onProfileChange = PlayerPrefs::setSmoothMotionProfile,
        onBackendChange = PlayerPrefs::setSmoothMotionBackend,
        onEnhanceChange = PlayerPrefs::setVideoEnhance,
        onShowEnhanceHudChange = PlayerPrefs::setShowEnhanceHud,
        onDismiss = {
          showEnhancePanel = false
          bumpControls()
        }
      )

      if (playerSettings.showEnhanceHud &&
        svpConfig.requiresGlPipeline &&
        !inPip &&
        !isBuffering &&
        !showControls &&
        !anyModalOpen
      ) {
        val effectiveSourceFps = if (motionTelemetry.sourceFps > 1f) {
          motionTelemetry.sourceFps
        } else {
          sourceFrameRate
        }
        val bypassedHighFps =
          playerSettings.targetFpsMode != io.github.askairt.cineratv.ui.player.smoothmotion.TargetFpsMode.OFF &&
            effectiveSourceFps >= io.github.askairt.cineratv.ui.player.smoothmotion.SvpConfig.HIGH_FPS_BYPASS_THRESHOLD
        io.github.askairt.cineratv.ui.player.SmoothMotionHudPill(
          telemetry = motionTelemetry,
          bypassedHighFps = bypassedHighFps,
          modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(top = 14.dp, end = 16.dp)
        )
      }

      PlayerEpisodeStreamPanel(
        visible = episodeStreamVisible && !inPip,
        episode = uiState.pendingEpisodeForStreams,
        streams = uiState.pendingEpisodeStreams,
        errors = uiState.pendingEpisodeErrors,
        isLoading = uiState.isLoadingPendingEpisodeStreams,
        onSelectStream = { ep, stream ->
          viewModel.saveProgress(
            exoPlayer.currentPosition.coerceAtLeast(0L),
            exoPlayer.duration.coerceAtLeast(0L)
          )
          loadedUrlKey = null
          viewModel.playEpisodeStream(ep, stream)
        },
        onBack = {
          viewModel.clearPendingEpisodeStreams()
          showEpisodesDrawer = true
        },
        onDismiss = {
          viewModel.clearPendingEpisodeStreams()
          bumpControls()
        }
      )

      // Watch Sources: switch stream without leaving playback. The player is
      // rebuilt with the new MediaItem only, so position and subtitle stay.
      PlayerSourcePanel(
        visible = showSourcesDrawer && !inPip,
        title = uiState.request?.title ?: "Watch Sources",
        subtitle = uiState.request?.subtitle.orEmpty(),
        streams = uiState.watchStreams,
        errors = uiState.watchStreamErrors,
        providerReports = uiState.watchProviderReports,
        isLoading = uiState.isLoadingWatchStreams,
        finished = uiState.watchStreamsDone,
        activeStreamId = uiState.activeStreamId,
        onSelectStream = { stream ->
          val position = maxOf(
            exoPlayer.currentPosition.coerceAtLeast(0L),
            uiState.resumePositionMs
          )
          viewModel.saveProgress(position, exoPlayer.duration.coerceAtLeast(0L))
          // The URL changes, so the media-item effect must not treat this as a
          // reload of the same video; playStream carries the position across.
          loadedUrlKey = null
          playerError = null
          playerErrorHttpCode = null
          playerErrorIsCodecUnsupported = false
          viewModel.playStream(stream, startPositionMs = position)
          bumpControls()
        },
        onRefresh = { viewModel.refreshWatchSources() },
        onDismiss = {
          showSourcesDrawer = false
          bumpControls()
        }
      )

      if (!inPip) {
        PlayerXRayOverlay(
          visible = showXRay,
          title = uiState.request?.title ?: "Now Playing",
          cast = uiState.xrayCast,
          castLoading = uiState.xrayCastLoading,
          trivia = uiState.xrayTrivia,
          triviaLoading = uiState.xrayTriviaLoading,
          initialTab = xrayInitialTab,
          onDismiss = {
            showXRay = false
            bumpControls()
          },
          modifier = Modifier.fillMaxSize()
        )
      }

      val castRequest = uiState.request
      if (showCastDialog && castRequest != null) {
        val castQueue = buildCastQueue(
          mediaId = castRequest.mediaId,
          mediaType = castRequest.mediaType,
          title = castRequest.title,
          posterUrl = castRequest.posterUrl,
          backdropUrl = castRequest.backdropUrl,
          logoUrl = castRequest.logoUrl,
          releaseYear = castRequest.releaseYear,
          providerName = castRequest.detailProviderName,
          episodes = uiState.seriesEpisodes,
          currentEpisodeId = castRequest.episodeId
        )
        CastDeviceDialog(
          viewModel = castViewModel,
          request = castRequest,
          startPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
          initialSubtitle = uiState.selectedSubtitle,
          queue = castQueue,
          onDismiss = {
            showCastDialog = false
            bumpControls()
          },
          onCastStarted = {
            hidePlayerForExit()
            onCastStarted()
          }
        )
      }
    }

    if (exiting) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(Color.Black)
      )
    }
  }
}

private fun isCodecUnsupportedError(error: PlaybackException): Boolean {
  if (
    error.errorCode in setOf(
      PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FAILED,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
      PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
    )
  ) {
    return true
  }
  return generateSequence<Throwable>(error.cause) { it.cause }
    .take(5)
    .any { cause ->
      cause is MediaCodecDecoderException ||
        cause is MediaCodecRenderer.DecoderInitializationException
    }
}

private fun formatCodecErrorMessage(error: PlaybackException): String {
  val initEx = generateSequence<Throwable>(error.cause) { it.cause }
    .take(5)
    .filterIsInstance<MediaCodecRenderer.DecoderInitializationException>()
    .firstOrNull()
  val decoderEx = generateSequence<Throwable>(error.cause) { it.cause }
    .take(5)
    .filterIsInstance<MediaCodecDecoderException>()
    .firstOrNull()
  val detail = initEx?.mimeType?.takeIf { it.isNotBlank() }
    ?: decoderEx?.codecInfo?.name?.takeIf { it.isNotBlank() }
  return if (detail != null) {
    "Unsupported codec: $detail (${error.errorCodeName})"
  } else {
    error.localizedMessage ?: "Unsupported codec (${error.errorCodeName})"
  }
}

private fun readInitialBrightness(activity: android.app.Activity?, context: Context): Float {
  val windowBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
  if (windowBrightness >= 0f) return windowBrightness.coerceIn(0.01f, 1f)
  val systemBrightness = runCatching {
    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
  }.getOrDefault(128)
  return (systemBrightness / 255f).coerceIn(0.01f, 1f)
}

private const val DIRECT_BUFFER_TARGET_FRACTION = 0.03
private const val DIRECT_BUFFER_MIN_MS = 10_000L
private const val DIRECT_BUFFER_MAX_MS = 45_000L
private const val DIRECT_BUFFER_FALLBACK_MS = 15_000L
private const val DIRECT_BUFFER_POLL_MS = 250L
private const val DIRECT_BUFFER_MAX_WAIT_MS = 20_000L
private const val DIRECT_MAX_BUFFER_BYTES = 64 * 1024 * 1024

internal fun computeDirectBufferTargetMs(durationMs: Long): Long =
  if (durationMs > 0L) {
    (durationMs * DIRECT_BUFFER_TARGET_FRACTION)
      .toLong()
      .coerceIn(DIRECT_BUFFER_MIN_MS, DIRECT_BUFFER_MAX_MS)
  } else {
    DIRECT_BUFFER_FALLBACK_MS
  }

/**
 * First-buffer torrent loading screen featuring the selected movie/series Logo Title
 * rendered semi-transparently while the live torrent buffer progress fills the logo to 100%.
 */
@Composable
private fun LogoFillBufferingOverlay(
  title: String,
  subtitle: String,
  logoUrl: String?,
  backdropUrl: String?,
  torrentState: TorrentStreamState,
  isMagnet: Boolean = true,
  directBufferProgress: Float = 0f,
  directBufferedAheadMs: Long = 0L,
  directBufferTargetMs: Long = DIRECT_BUFFER_FALLBACK_MS,
  showBufferInfo: Boolean = true,
  onCancel: () -> Unit,
  onCancelFocusChanged: (Boolean) -> Unit = {}
) {
  var logoLoadFailed by remember(logoUrl) { mutableStateOf(false) }

  val infiniteTransition = rememberInfiniteTransition(label = "metadata_pulse")
  val pulseFill by infiniteTransition.animateFloat(
    initialValue = 0.08f,
    targetValue = 0.24f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse
    ),
    label = "metadata_pulse_value"
  )

  val rawProgress = if (!isMagnet) {
    maxOf(pulseFill, directBufferProgress).coerceIn(0.10f, 1f)
  } else {
    when (torrentState) {
      is TorrentStreamState.Buffering -> (torrentState.progressPercent / 100f).coerceIn(0.05f, 1f)
      is TorrentStreamState.Ready -> 1f
      is TorrentStreamState.Error -> 0f
      else -> pulseFill
    }
  }

  val animatedFill by animateFloatAsState(
    targetValue = rawProgress,
    animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
    label = "logo_buffer_fill"
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian)
      .testTag("magnet_buffering_overlay")
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_hero_fallback),
      contentDescription = null,
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
      alpha = 0.30f
    )
    if (!backdropUrl.isNullOrBlank()) {
      AsyncImage(
        model = backdropUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        alpha = 0.26f
      )
    }
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.radialGradient(
            colors = listOf(
              CinemaObsidian.copy(alpha = 0.62f),
              CinemaObsidian.copy(alpha = 0.94f)
            )
          )
        )
    )

    Column(
      modifier = Modifier
        .align(Alignment.Center)
        .widthIn(max = 680.dp)
        .padding(horizontal = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
      val showLogoImage = !logoUrl.isNullOrBlank() && !logoLoadFailed
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(150.dp),
        contentAlignment = Alignment.Center
      ) {
        if (showLogoImage) {
          AsyncImage(
            model = logoUrl,
            contentDescription = title,
            contentScale = ContentScale.Fit,
            onError = { logoLoadFailed = true },
            modifier = Modifier
              .fillMaxWidth(0.85f)
              .height(132.dp)
              .alpha(0.24f)
          )
          AsyncImage(
            model = logoUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxWidth(0.85f)
              .height(132.dp)
              .drawWithContent {
                clipRect(right = size.width * animatedFill) {
                  this@drawWithContent.drawContent()
                }
              }
          )
        } else {
          Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
          )
          Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.displayLarge,
            color = ProjectorAmber,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
              .padding(horizontal = 12.dp)
              .drawWithContent {
                clipRect(right = size.width * animatedFill) {
                  this@drawWithContent.drawContent()
                }
              }
          )
        }
      }

      if (showBufferInfo && subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      if (isMagnet && torrentState is TorrentStreamState.Error) {
        Text(
          text = torrentState.message,
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.error,
          textAlign = TextAlign.Center
        )
      } else if (showBufferInfo) {
        if (!isMagnet) {
          val pct = (directBufferProgress * 100).toInt().coerceIn(0, 100)
          val bufferedSec = (directBufferedAheadMs / 1_000L).coerceAtLeast(0L)
          val targetSec = (directBufferTargetMs / 1_000L).coerceAtLeast(1L)
          Text(
            text = if (directBufferProgress < 0.02f) {
              "CONNECTING TO STREAM…"
            } else {
              "BUFFERING STREAM $pct%  •  ${bufferedSec}s / ${targetSec}s"
            },
            style = MaterialTheme.typography.labelMedium,
            fontFamily = JetBrainsMonoFontFamily,
            color = if (directBufferProgress < 0.02f) MaterialTheme.colorScheme.onSurfaceVariant else ProjectorAmber,
            textAlign = TextAlign.Center
          )
        } else {
          when (torrentState) {
            is TorrentStreamState.Buffering -> {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Text(
                  text = "BUFFERING ${torrentState.progressPercent}%  •  ${torrentState.peers} PEERS  •  ${formatBytes(torrentState.downloadRateBps)}/s",
                  style = MaterialTheme.typography.labelMedium,
                  fontFamily = JetBrainsMonoFontFamily,
                  color = ProjectorAmber,
                  textAlign = TextAlign.Center
                )
                Text(
                  text = "${torrentState.fileName} (${formatBytes(torrentState.totalSizeBytes)})",
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = JetBrainsMonoFontFamily,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  textAlign = TextAlign.Center
                )
              }
            }
            else -> {
              Text(
                text = "CONNECTING TO SWARM & RESOLVING MAGNET METADATA…",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
              )
            }
          }
        }
      }

      Spacer(Modifier.height(6.dp))

      TvActionButton(
        label = "Cancel",
        icon = Icons.Filled.Close,
        onClick = onCancel,
        primary = false,
        tag = "magnet_cancel_button",
        modifier = Modifier.onFocusChanged { onCancelFocusChanged(it.hasFocus) }
      )
    }
  }
}

@OptIn(UnstableApi::class)
private fun extractAudioTracks(tracks: Tracks): List<PlayerAudioOption> {
  val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
  val out = mutableListOf<PlayerAudioOption>()
  audioGroups.forEachIndexed { groupIdx, group ->
    for (trackIdx in 0 until group.length) {
      if (!group.isTrackSupported(trackIdx)) continue
      val format = group.getTrackFormat(trackIdx)
      val rawLang = format.language?.trim().orEmpty()
      val langCode = when (rawLang.lowercase()) {
        "ind", "id" -> "ID"
        "jpn", "ja" -> "JP"
        "eng", "en" -> "EN"
        "kor", "ko" -> "KO"
        "zho", "chi", "zh" -> "ZH"
        "" -> "UND"
        else -> rawLang.uppercase().take(3)
      }
      val displayLang = if (rawLang.isNotBlank() && !rawLang.equals("und", ignoreCase = true)) {
        Locale.forLanguageTag(rawLang).getDisplayLanguage(Locale.ENGLISH)
          .takeIf { it.isNotBlank() && !it.equals(rawLang, ignoreCase = true) }
          ?.replaceFirstChar { it.uppercase() }
          ?: langCode
      } else {
        "Track ${out.size + 1}"
      }
      val label = format.label?.takeIf { it.isNotBlank() } ?: displayLang
      val channels = when (format.channelCount) {
        1 -> "Mono"
        2 -> "Stereo"
        6 -> "5.1"
        8 -> "7.1"
        in 3..16 -> "${format.channelCount}ch"
        else -> null
      }
      val codec = when (format.sampleMimeType?.lowercase()) {
        MimeTypes.AUDIO_AAC -> "AAC"
        MimeTypes.AUDIO_AC3 -> "AC3"
        MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "EAC3"
        MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD -> "DTS"
        MimeTypes.AUDIO_TRUEHD -> "TrueHD"
        MimeTypes.AUDIO_OPUS -> "Opus"
        MimeTypes.AUDIO_VORBIS -> "Vorbis"
        MimeTypes.AUDIO_FLAC -> "FLAC"
        MimeTypes.AUDIO_MPEG -> "MP3"
        else -> null
      }
      val details = listOfNotNull(
        displayLang.takeIf { it != label },
        channels,
        codec
      ).joinToString(" • ").ifBlank { "Embedded Audio" }

      out.add(
        PlayerAudioOption(
          groupIndex = groupIdx,
          trackIndex = trackIdx,
          label = label,
          languageCode = langCode,
          details = details,
          isSelected = group.isTrackSelected(trackIdx)
        )
      )
    }
  }
  return out
}

/**
 * Applies the default audio and subtitle language preferences to ExoPlayer's
 * track selection.
 *
 * - [audioCode]: null = Auto / device default, otherwise an ISO-639 code.
 * - [subtitleCode]: "off" disables embedded text tracks, null = Auto / device
 *   default, otherwise an ISO-639 code to prefer.
 * - [hasOnlineSubtitle]: an explicitly chosen online subtitle carries
 *   DEFAULT|FORCED flags and must stay visible even when the default is Off.
 */
private fun applyTrackPreferences(
  player: ExoPlayer,
  audioCode: String?,
  subtitleCode: String?,
  hasOnlineSubtitle: Boolean
) {
  val builder = player.trackSelectionParameters.buildUpon()
    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
    .setPreferredAudioLanguage(audioCode)

  val subtitleOff = subtitleCode == PlayerPrefs.SUBTITLE_OFF_CODE
  when {
    hasOnlineSubtitle -> {
      // An explicit online pick wins over the language default: its
      // SubtitleConfiguration carries DEFAULT|FORCED selection flags, so clear
      // the preferred language rather than letting the default outrank it.
      builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
      builder.setPreferredTextLanguage(null)
    }
    subtitleOff -> {
      builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
      builder.setPreferredTextLanguage(null)
    }
    else -> {
      builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
      builder.setPreferredTextLanguage(subtitleCode)
    }
  }
  player.trackSelectionParameters = builder.build()
}

private fun hasSelectedTextTrack(tracks: Tracks): Boolean {
  return tracks.groups.any { group ->
    group.type == C.TRACK_TYPE_TEXT && group.isSelected
  }
}

/**
 * Forces an embedded subtitle track matching [preferredCode] (embedded-first),
 * preferring full non-forced tracks when multiple tracks share the same language.
 */
private fun autoSelectEmbeddedSubtitle(
  player: ExoPlayer,
  tracks: Tracks,
  preferredCode: String
): Boolean {
  var bestGroup: Tracks.Group? = null
  var bestTrackIndex = -1
  var bestScore = Int.MIN_VALUE

  for (group in tracks.groups) {
    if (group.type != C.TRACK_TYPE_TEXT) continue
    for (i in 0 until group.length) {
      if (!group.isTrackSupported(i)) continue
      val format = group.getTrackFormat(i)
      if (!matchesLanguageCode(preferredCode, format.language, format.label)) continue
      val isForced = (format.selectionFlags and C.SELECTION_FLAG_FORCED) != 0 ||
        format.label?.contains("forced", ignoreCase = true) == true
      val isDefault = (format.selectionFlags and C.SELECTION_FLAG_DEFAULT) != 0
      val score = (if (!isForced) 10 else 0) + (if (isDefault) 2 else 0)
      if (score > bestScore) {
        bestScore = score
        bestGroup = group
        bestTrackIndex = i
      }
    }
  }

  val targetGroup = bestGroup ?: return false
  if (targetGroup.isTrackSelected(bestTrackIndex)) return true

  val override = TrackSelectionOverride(targetGroup.mediaTrackGroup, listOf(bestTrackIndex))
  player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
    .addOverride(override)
    .build()
  return true
}

private fun matchesLanguageCode(
  preferredCode: String,
  trackLanguage: String?,
  trackLabel: String?
): Boolean {
  val pref = preferredCode.trim().lowercase()
  if (pref.isBlank()) return false
  val aliases = when (pref) {
    "en" -> setOf("en", "eng", "english")
    "id" -> setOf("id", "ind", "in", "indonesian", "bahasa")
    "ja" -> setOf("ja", "jpn", "japanese")
    "ko" -> setOf("ko", "kor", "korean")
    "es" -> setOf("es", "spa", "spanish", "español")
    "fr" -> setOf("fr", "fra", "fre", "french", "français")
    "de" -> setOf("de", "deu", "ger", "german", "deutsch")
    "zh" -> setOf("zh", "zho", "chi", "chinese")
    "ar" -> setOf("ar", "ara", "arabic")
    "hi" -> setOf("hi", "hin", "hindi")
    else -> setOf(pref)
  }
  val lang = trackLanguage?.trim()?.lowercase().orEmpty()
  if (lang.isNotEmpty()) {
    val primary = lang.substringBefore('-').substringBefore('_')
    if (primary in aliases || lang in aliases) return true
  }
  val label = trackLabel?.trim()?.lowercase().orEmpty()
  if (label.isNotEmpty()) {
    if (aliases.any { alias -> alias.length >= 3 && label.contains(alias) }) return true
  }
  return false
}

@OptIn(androidx.media3.common.util.UnstableApi::class)
private fun extractSelectedVideoMetadata(tracks: Tracks): Pair<Float, VideoColorMetadata>? {
  for (group in tracks.groups) {
    if (group.type != C.TRACK_TYPE_VIDEO || !group.isSelected) continue
    for (i in 0 until group.length) {
      if (!group.isTrackSelected(i)) continue
      val format = group.getTrackFormat(i)
      val ci = format.colorInfo
      val transfer = when (ci?.colorTransfer) {
        C.COLOR_TRANSFER_ST2084 -> VideoColorTransfer.PQ_HDR10
        C.COLOR_TRANSFER_HLG -> VideoColorTransfer.HLG
        else -> VideoColorTransfer.SDR
      }
      val space = when (ci?.colorSpace) {
        C.COLOR_SPACE_BT2020 -> VideoColorSpace.BT2020
        C.COLOR_SPACE_BT601 -> VideoColorSpace.BT601
        else -> VideoColorSpace.BT709
      }
      val range = if (ci?.colorRange == C.COLOR_RANGE_FULL) {
        VideoColorRange.FULL
      } else {
        VideoColorRange.LIMITED
      }
      val meta = VideoColorMetadata.fromCodecAndColor(
        codecMime = format.sampleMimeType,
        codecs = format.codecs,
        bitDepth = ci?.lumaBitdepth?.takeIf { it > 0 },
        colorTransfer = transfer,
        colorSpace = space,
        colorRange = range
      ) ?: VideoColorMetadata.empty()
      return format.frameRate to meta
    }
  }
  return null
}
