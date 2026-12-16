package io.github.askairt.cineratv.ui.screens

import android.net.Uri
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.askairt.cineratv.R
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.SubtitleTrack
import io.github.askairt.cineratv.player.TorrentStreamState
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.components.StreamFilterSortBar
import io.github.askairt.cineratv.ui.components.StreamSortOption
import io.github.askairt.cineratv.ui.components.StreamSourceMetadataRow
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.components.TvFocusableSurface
import io.github.askairt.cineratv.ui.components.filterAndSortStreams
import java.util.Locale
import io.github.askairt.cineratv.ui.components.formatBytes
import io.github.askairt.cineratv.ui.components.formatDurationMs
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceHigh
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.theme.TerracottaAccent
import io.github.askairt.cineratv.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
  viewModel: PlayerViewModel,
  onExit: () -> Unit,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val torrentState by viewModel.torrentState.collectAsStateWithLifecycle()

  val rootFocusRequester = remember { FocusRequester() }
  var showControls by remember { mutableStateOf(true) }
  var showSubtitlePicker by remember { mutableStateOf(false) }
  var showAudioPicker by remember { mutableStateOf(false) }
  var showEpisodesDrawer by remember { mutableStateOf(false) }
  var audioTracks by remember { mutableStateOf<List<AudioTrackOption>>(emptyList()) }
  var isPlaying by remember { mutableStateOf(true) }
  var isBuffering by remember { mutableStateOf(true) }
  var currentPositionMs by remember { mutableLongStateOf(0L) }
  var durationMs by remember { mutableLongStateOf(0L) }
  var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
  var playerError by remember { mutableStateOf<String?>(null) }
  var lastInteractionTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var loadedUrlKey by remember { mutableStateOf<String?>(null) }

  val exoPlayer = remember(context) {
    ExoPlayer.Builder(context).build().apply {
      playWhenReady = true
    }
  }

  // Forward TorrentStreamState.Ready loopback URL to PlayerViewModel
  LaunchedEffect(torrentState) {
    val ready = torrentState as? TorrentStreamState.Ready ?: return@LaunchedEffect
    viewModel.onTorrentStreamReady(ready.localStreamUrl)
  }

  // Load media URL (and seamlessly attach/update selected online subtitle track)
  LaunchedEffect(uiState.resolvedStreamUrl, uiState.selectedSubtitle) {
    val url = uiState.resolvedStreamUrl ?: return@LaunchedEffect
    val isSameVideo = loadedUrlKey == url
    val preservePos = if (isSameVideo) {
      exoPlayer.currentPosition.coerceAtLeast(0L)
    } else {
      uiState.resumePositionMs
    }
    val wasPlaying = if (isSameVideo) exoPlayer.playWhenReady else true

    playerError = null
    isBuffering = true

    val mediaItemBuilder = Media3Item.Builder().setUri(Uri.parse(url))
    val sub = uiState.selectedSubtitle
    if (sub != null) {
      val mimeType = inferSubtitleMimeType(sub.url, sub.label)
      val subtitleConfig = Media3Item.SubtitleConfiguration.Builder(Uri.parse(sub.url))
        .setMimeType(mimeType)
        .setLanguage(sub.langCode)
        .setLabel(sub.displayLanguage)
        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT or C.SELECTION_FLAG_FORCED)
        .build()
      mediaItemBuilder.setSubtitleConfigurations(listOf(subtitleConfig))
    }

    exoPlayer.setMediaItem(mediaItemBuilder.build())
    exoPlayer.prepare()
    if (preservePos > 3_000L) {
      exoPlayer.seekTo(preservePos)
    }
    exoPlayer.setPlaybackSpeed(playbackSpeed)
    exoPlayer.playWhenReady = wasPlaying
    loadedUrlKey = url
  }

  // Attach ExoPlayer listener and ensure clean release + watch-progress persistence
  DisposableEffect(exoPlayer) {
    val listener = object : Player.Listener {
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

      override fun onTracksChanged(tracks: Tracks) {
        audioTracks = extractAudioTracks(tracks)
      }

      override fun onPlayerError(error: PlaybackException) {
        isBuffering = false
        playerError = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
      }
    }
    exoPlayer.addListener(listener)
    onDispose {
      val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration.coerceAtLeast(0L)
      viewModel.saveProgress(pos, dur)
      exoPlayer.removeListener(listener)
      exoPlayer.release()
      viewModel.stopPlayback()
    }
  }

  // Poll playback progress & periodically persist Continue Watching to Room
  LaunchedEffect(exoPlayer) {
    var ticks = 0
    while (true) {
      currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
      val dur = exoPlayer.duration
      if (dur > 0L) durationMs = dur
      ticks++
      if (ticks % 10 == 0 && currentPositionMs > 3_000L) {
        viewModel.saveProgress(currentPositionMs, durationMs)
      }
      delay(1_000L)
    }
  }

  // Auto-hide controls after 5 seconds during active playback
  LaunchedEffect(showControls, showSubtitlePicker, showAudioPicker, showEpisodesDrawer, isPlaying, lastInteractionTick) {
    if (showControls && !showSubtitlePicker && !showAudioPicker && !showEpisodesDrawer && isPlaying && uiState.resolvedStreamUrl != null) {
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

  fun bumpControls() {
    showControls = true
    lastInteractionTick = System.currentTimeMillis()
  }

  fun seekRelative(deltaMs: Long) {
    val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
    exoPlayer.seekTo(if (durationMs > 0L) target.coerceAtMost(durationMs) else target)
    currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
    bumpControls()
  }

  fun togglePlayPause() {
    if (exoPlayer.isPlaying) {
      exoPlayer.pause()
    } else {
      exoPlayer.play()
    }
    bumpControls()
  }

  fun cycleSpeed() {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f)
    val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
    playbackSpeed = next
    exoPlayer.setPlaybackSpeed(next)
    bumpControls()
  }

  fun selectAudioTrack(option: AudioTrackOption) {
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

  val anyModalOpen = showSubtitlePicker || showAudioPicker || showEpisodesDrawer

  BackHandler {
    when {
      showEpisodesDrawer && uiState.pendingEpisodeForStreams != null -> {
        viewModel.clearPendingEpisodeStreams()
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
      else -> onExit()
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
        when (keyEvent.nativeKeyEvent.keyCode) {
          AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
          AndroidKeyEvent.KEYCODE_SPACE -> {
            togglePlayPause()
            true
          }
          AndroidKeyEvent.KEYCODE_DPAD_CENTER,
          AndroidKeyEvent.KEYCODE_ENTER -> {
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
      .clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null
      ) {
        if (!anyModalOpen) {
          if (showControls) showControls = false else bumpControls()
        }
      }
      .testTag("player_screen")
  ) {
    // 1. Media3 Video Surface (renders video + external SRT/VTT subtitles)
    AndroidView(
      factory = { ctx ->
        PlayerView(ctx).apply {
          player = exoPlayer
          useController = false
          keepScreenOn = true
        }
      },
      modifier = Modifier.fillMaxSize()
    )

    // 2. Logo-Fill Buffering Overlay (shown during initial torrent buffering)
    val magnetWaiting = uiState.isMagnetPlayback && uiState.resolvedStreamUrl == null
    if (magnetWaiting) {
      LogoFillBufferingOverlay(
        title = uiState.request?.title ?: "Magnet Stream",
        subtitle = uiState.request?.subtitle.orEmpty(),
        logoUrl = uiState.request?.logoUrl,
        backdropUrl = uiState.request?.backdropUrl ?: uiState.request?.posterUrl,
        torrentState = torrentState,
        onCancel = onExit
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
            Text(
              text = "Playback Interrupted",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = playerError ?: "Unable to decode video stream.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              TvActionButton(
                label = "Retry",
                onClick = {
                  loadedUrlKey = null
                  uiState.request?.let { viewModel.startPlayback(it) }
                },
                tag = "player_error_retry"
              )
              TvActionButton(
                label = "Close Player",
                icon = Icons.Filled.Close,
                onClick = onExit,
                primary = false,
                tag = "player_error_close"
              )
            }
          }
        }
      }
    } else {
      // Center buffering spinner when ExoPlayer buffers mid-stream
      if (isBuffering) {
        CircularProgressIndicator(
          color = ProjectorAmber,
          modifier = Modifier
            .align(Alignment.Center)
            .size(54.dp)
        )
      }

      // 4. Custom Cinema Dark OSD (Top Header + Episodes/Subtitles/Speed + Bottom Timeline)
      AnimatedVisibility(
        visible = showControls && !anyModalOpen,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
      ) {
        val isSeries = uiState.request?.mediaType == MediaType.SERIES && uiState.seriesEpisodes.isNotEmpty()
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  CinemaObsidian.copy(alpha = 0.85f),
                  Color.Transparent,
                  CinemaObsidian.copy(alpha = 0.90f)
                )
              )
            )
            .padding(24.dp)
        ) {
          // Top bar: Back + Title + P2P telemetry + Episodes + Subtitles + Speed
          Row(
            modifier = Modifier
              .align(Alignment.TopStart)
              .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.weight(1f)
            ) {
              TvActionButton(
                label = "Back",
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                onClick = onExit,
                primary = false,
                tag = "player_back_button"
              )
              Column {
                Text(
                  text = uiState.request?.title ?: "Now Playing",
                  style = MaterialTheme.typography.titleLarge,
                  color = MaterialTheme.colorScheme.onBackground,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
                val sub = uiState.request?.subtitle.orEmpty()
                if (sub.isNotBlank()) {
                  Text(
                    text = sub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                  )
                }
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              val readyTorrent = torrentState as? TorrentStreamState.Ready
              if (readyTorrent != null) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = CinemaSurface.copy(alpha = 0.85f),
                  border = BorderStroke(1.dp, StreamReadyEmerald.copy(alpha = 0.5f))
                ) {
                  Text(
                    text = "P2P • ${readyTorrent.peers} peers • ${formatBytes(readyTorrent.downloadRateBps)}/s",
                    style = MaterialTheme.typography.labelMedium,
                    color = StreamReadyEmerald,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                  )
                }
              }

              if (isSeries) {
                TvActionButton(
                  label = "Episodes",
                  icon = Icons.Filled.QueuePlayNext,
                  onClick = {
                    viewModel.clearPendingEpisodeStreams()
                    showEpisodesDrawer = true
                  },
                  primary = false,
                  tag = "player_episodes_button"
                )
              }

              val activeAudio = audioTracks.firstOrNull { it.isSelected }
              TvActionButton(
                label = activeAudio?.languageCode?.takeIf { it != "UND" }?.let { "Audio: $it" } ?: "Audio",
                icon = Icons.Filled.Audiotrack,
                onClick = {
                  audioTracks = extractAudioTracks(exoPlayer.currentTracks)
                  showAudioPicker = true
                },
                primary = audioTracks.size > 1,
                tag = "player_audio_button"
              )

              TvActionButton(
                label = uiState.selectedSubtitle?.langCode?.uppercase() ?: "Subtitles",
                icon = Icons.Filled.Subtitles,
                onClick = {
                  showSubtitlePicker = true
                  if (uiState.subtitles.isEmpty() && !uiState.isLoadingSubtitles) {
                    viewModel.loadOnlineSubtitles()
                  }
                },
                primary = uiState.selectedSubtitle != null,
                tag = "player_subtitles_button"
              )

              TvActionButton(
                label = "${playbackSpeed}x",
                icon = Icons.Filled.Speed,
                onClick = ::cycleSpeed,
                primary = false,
                tag = "player_speed_button"
              )
            }
          }

          // Bottom Transport & Seek Bar
          Column(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = formatDurationMs(currentPositionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
              Text(
                text = if (durationMs > 0L) formatDurationMs(durationMs) else "--:--",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }

            Slider(
              value = if (durationMs > 0L) {
                (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
              } else {
                0f
              },
              onValueChange = { fraction ->
                if (durationMs > 0L) {
                  val target = (fraction * durationMs).toLong()
                  exoPlayer.seekTo(target)
                  currentPositionMs = target
                  bumpControls()
                }
              },
              colors = SliderDefaults.colors(
                thumbColor = ProjectorAmber,
                activeTrackColor = ProjectorAmber,
                inactiveTrackColor = CinemaOutline
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("player_seek_slider")
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically
            ) {
              TvActionButton(
                label = "-10s",
                icon = Icons.Filled.Replay10,
                onClick = { seekRelative(-10_000L) },
                primary = false,
                tag = "player_rewind_button"
              )
              Spacer(Modifier.width(14.dp))
              TvActionButton(
                label = if (isPlaying) "Pause" else "Play",
                icon = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                onClick = ::togglePlayPause,
                primary = true,
                tag = "player_play_pause_button"
              )
              Spacer(Modifier.width(14.dp))
              TvActionButton(
                label = "+10s",
                icon = Icons.Filled.Forward10,
                onClick = { seekRelative(10_000L) },
                primary = false,
                tag = "player_forward_button"
              )

              val nextEp = uiState.nextEpisode
              if (nextEp != null) {
                Spacer(Modifier.width(14.dp))
                TvActionButton(
                  label = "Next: S${nextEp.season}E${nextEp.episode}",
                  icon = Icons.Filled.SkipNext,
                  onClick = {
                    showEpisodesDrawer = true
                    viewModel.queryStreamsForEpisode(nextEp)
                  },
                  primary = false,
                  tag = "player_next_episode_button"
                )
              }
            }
          }
        }
      }

      // 5. Online Subtitles Picker Overlay
      if (showSubtitlePicker) {
        SubtitlePickerOverlay(
          subtitles = uiState.subtitles,
          selectedSubtitle = uiState.selectedSubtitle,
          isLoading = uiState.isLoadingSubtitles,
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
      }

      // 5b. Audio Track Picker Overlay
      if (showAudioPicker) {
        AudioTrackPickerOverlay(
          audioTracks = audioTracks,
          onSelect = { option ->
            selectAudioTrack(option)
            showAudioPicker = false
          },
          onDismiss = {
            showAudioPicker = false
            bumpControls()
          }
        )
      }

      // 6. Series Up-Next & Episodes Drawer Overlay
      if (showEpisodesDrawer) {
        PlayerEpisodesOverlay(
          seriesTitle = uiState.request?.title ?: "Episodes",
          currentEpisodeId = uiState.request?.episodeId,
          nextEpisodeId = uiState.nextEpisode?.id,
          episodes = uiState.seriesEpisodes,
          pendingEpisode = uiState.pendingEpisodeForStreams,
          pendingStreams = uiState.pendingEpisodeStreams,
          pendingErrors = uiState.pendingEpisodeErrors,
          isLoadingPendingStreams = uiState.isLoadingPendingEpisodeStreams,
          onSelectEpisode = { ep -> viewModel.queryStreamsForEpisode(ep) },
          onBackToEpisodes = { viewModel.clearPendingEpisodeStreams() },
          onSelectStream = { ep, stream ->
            viewModel.saveProgress(
              exoPlayer.currentPosition.coerceAtLeast(0L),
              exoPlayer.duration.coerceAtLeast(0L)
            )
            loadedUrlKey = null
            showEpisodesDrawer = false
            viewModel.playEpisodeStream(ep, stream)
          },
          onDismiss = {
            viewModel.clearPendingEpisodeStreams()
            showEpisodesDrawer = false
            bumpControls()
          }
        )
      }
    }
  }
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
  onCancel: () -> Unit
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

  val rawProgress = when (torrentState) {
    is TorrentStreamState.Buffering -> (torrentState.progressPercent / 100f).coerceIn(0.05f, 1f)
    is TorrentStreamState.Ready -> 1f
    is TorrentStreamState.Error -> 0f
    else -> pulseFill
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

      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }

      when (torrentState) {
        is TorrentStreamState.Error -> {
          Text(
            text = torrentState.message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
          )
        }
        is TorrentStreamState.Buffering -> {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Text(
              text = "BUFFERING ${torrentState.progressPercent}%  •  ${torrentState.peers} PEERS  •  ${formatBytes(torrentState.downloadRateBps)}/s",
              style = MaterialTheme.typography.labelMedium,
              color = ProjectorAmber,
              textAlign = TextAlign.Center
            )
            Text(
              text = "${torrentState.fileName} (${formatBytes(torrentState.totalSizeBytes)})",
              style = MaterialTheme.typography.labelSmall,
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
          )
        }
      }

      Spacer(Modifier.height(6.dp))

      TvActionButton(
        label = "Cancel",
        icon = Icons.Filled.Close,
        onClick = onCancel,
        primary = false,
        tag = "magnet_cancel_button"
      )
    }
  }
}

@Composable
private fun PlayerEpisodesOverlay(
  seriesTitle: String,
  currentEpisodeId: String?,
  nextEpisodeId: String?,
  episodes: List<EpisodeItem>,
  pendingEpisode: EpisodeItem?,
  pendingStreams: List<StreamSource>,
  pendingErrors: List<String>,
  isLoadingPendingStreams: Boolean,
  onSelectEpisode: (EpisodeItem) -> Unit,
  onBackToEpisodes: () -> Unit,
  onSelectStream: (EpisodeItem, StreamSource) -> Unit,
  onDismiss: () -> Unit
) {
  val seasons = remember(episodes) {
    episodes.map { it.season }.distinct().sorted()
  }
  val currentEpSeason = remember(episodes, currentEpisodeId) {
    episodes.firstOrNull { it.id == currentEpisodeId }?.season
      ?: seasons.firstOrNull { it > 0 }
      ?: seasons.firstOrNull()
      ?: 1
  }
  var selectedSeason by remember(currentEpSeason) { mutableIntStateOf(currentEpSeason) }

  val visibleEpisodes = remember(episodes, selectedSeason) {
    val currentIdx = episodes.indexOfFirst { it.id == currentEpisodeId }
    val seasonList = episodes.filter { it.season == selectedSeason }
    if (selectedSeason == currentEpSeason && currentIdx >= 0) {
      // Show upcoming episodes first (from current episode onward), then earlier ones in the season
      val seasonCurIdx = seasonList.indexOfFirst { it.id == currentEpisodeId }
      if (seasonCurIdx > 0) {
        seasonList.subList(seasonCurIdx, seasonList.size) + seasonList.subList(0, seasonCurIdx)
      } else {
        seasonList
      }
    } else {
      seasonList
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian.copy(alpha = 0.84f))
      .padding(24.dp)
      .testTag("player_episodes_overlay"),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      modifier = Modifier
        .widthIn(max = 740.dp)
        .fillMaxWidth()
        .fillMaxHeight(0.84f),
      shape = RoundedCornerShape(22.dp),
      color = CinemaSurface,
      border = BorderStroke(1.5.dp, ProjectorAmber.copy(alpha = 0.65f))
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(22.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
          ) {
            if (pendingEpisode != null) {
              IconButton(
                onClick = onBackToEpisodes,
                modifier = Modifier.size(48.dp)
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                  contentDescription = "Back to episodes",
                  tint = ProjectorAmber
                )
              }
            }
            Column {
              Text(
                text = if (pendingEpisode != null) {
                  "Select Stream • S${pendingEpisode.season}E${pendingEpisode.episode}"
                } else {
                  "Up Next & Episodes"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
              )
              Text(
                text = pendingEpisode?.title ?: seriesTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = ProjectorAmber,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .size(48.dp)
              .testTag("player_episodes_close")
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close episodes drawer",
              tint = MaterialTheme.colorScheme.onSurface
            )
          }
        }

        Spacer(Modifier.height(12.dp))

        if (pendingEpisode != null) {
          // Inline stream picker for the chosen next episode
          when {
            isLoadingPendingStreams -> {
              Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                  CircularProgressIndicator(color = ProjectorAmber)
                  Spacer(Modifier.height(12.dp))
                  Text(
                    text = "Finding streams for S${pendingEpisode.season}E${pendingEpisode.episode}…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
            pendingStreams.isEmpty() -> {
              Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                  Text(
                    text = "No streams returned for this episode.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                  )
                  if (pendingErrors.isNotEmpty()) {
                    Text(
                      text = pendingErrors.joinToString("\n"),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.error
                    )
                  }
                  TvActionButton(
                    label = "Back to Episodes",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    onClick = onBackToEpisodes,
                    primary = false,
                    tag = "player_episode_streams_back"
                  )
                }
              }
            }
            else -> {
              var qualityFilter by remember { mutableStateOf("All") }
              var sortOption by remember { mutableStateOf(StreamSortOption.SEEDERS) }
              val visiblePendingStreams = remember(pendingStreams, qualityFilter, sortOption) {
                filterAndSortStreams(pendingStreams, qualityFilter, sortOption)
              }

              StreamFilterSortBar(
                streams = pendingStreams,
                qualityFilter = qualityFilter,
                onQualityFilterChange = { qualityFilter = it },
                sortOption = sortOption,
                onSortOptionChange = { sortOption = it }
              )
              Spacer(Modifier.height(10.dp))

              LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
              ) {
                items(visiblePendingStreams, key = { it.id }) { stream ->
                  TvFocusableSurface(
                    onClick = { onSelectStream(pendingEpisode, stream) },
                    modifier = Modifier
                      .fillMaxWidth()
                      .testTag("player_ep_stream_${stream.id}"),
                    shape = RoundedCornerShape(14.dp),
                    focusedScale = 1.02f
                  ) { isFocused ->
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                      Box(
                        modifier = Modifier
                          .clip(RoundedCornerShape(8.dp))
                          .background(
                            if (stream.kind == StreamKind.MAGNET_OR_TORRENT) {
                              TerracottaAccent.copy(alpha = 0.22f)
                            } else {
                              StreamReadyEmerald.copy(alpha = 0.22f)
                            }
                          )
                          .padding(horizontal = 8.dp, vertical = 4.dp)
                      ) {
                        Text(
                          text = stream.qualityBadge,
                          style = MaterialTheme.typography.labelMedium,
                          color = if (stream.kind == StreamKind.MAGNET_OR_TORRENT) {
                            TerracottaAccent
                          } else {
                            StreamReadyEmerald
                          }
                        )
                      }
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = stream.title,
                          style = MaterialTheme.typography.titleSmall,
                          color = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis
                        )
                        Text(
                          text = stream.description,
                          style = MaterialTheme.typography.bodyMedium,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        StreamSourceMetadataRow(stream = stream)
                      }
                      Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Play episode stream",
                        tint = if (isFocused) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                  }
                }
              }
            }
          }
        } else {
          // Season selector chips
          if (seasons.size > 1) {
            LazyRow(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(bottom = 12.dp)
            ) {
              items(seasons, key = { it }) { sNum ->
                CinemaChip(
                  label = if (sNum == 0) "Specials" else "Season $sNum",
                  selected = selectedSeason == sNum,
                  onClick = { selectedSeason = sNum },
                  tag = "player_season_chip_$sNum"
                )
              }
            }
          }

          // Episodes list (Current + Up Next at top!)
          LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
          ) {
            items(visibleEpisodes, key = { it.id }) { ep ->
              val isCurrent = ep.id == currentEpisodeId
              val isUpNext = ep.id == nextEpisodeId
              TvFocusableSurface(
                onClick = { onSelectEpisode(ep) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("player_episode_row_${ep.id}"),
                shape = RoundedCornerShape(14.dp),
                focusedScale = 1.02f
              ) { isFocused ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .width(124.dp)
                      .aspectRatio(16f / 9f)
                      .clip(RoundedCornerShape(8.dp))
                      .background(CinemaSurfaceHigh)
                  ) {
                    if (!ep.thumbnailUrl.isNullOrBlank()) {
                      AsyncImage(
                        model = ep.thumbnailUrl,
                        contentDescription = ep.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                      )
                    }
                    Box(
                      modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(CinemaObsidian.copy(alpha = 0.85f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                      Text(
                        text = "S${ep.season}E${ep.episode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ProjectorAmber
                      )
                    }
                  }

                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                      if (isCurrent) {
                        Surface(
                          shape = RoundedCornerShape(6.dp),
                          color = ProjectorAmber.copy(alpha = 0.22f)
                        ) {
                          Text(
                            text = "NOW PLAYING",
                            style = MaterialTheme.typography.labelSmall,
                            color = ProjectorAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                      } else if (isUpNext) {
                        Surface(
                          shape = RoundedCornerShape(6.dp),
                          color = StreamReadyEmerald.copy(alpha = 0.22f)
                        ) {
                          Text(
                            text = "UP NEXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = StreamReadyEmerald,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                          )
                        }
                      }
                      if (ep.released.isNotBlank()) {
                        Text(
                          text = ep.released,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                      }
                    }

                    Text(
                      text = "${ep.episode}. ${ep.title}",
                      style = MaterialTheme.typography.titleSmall,
                      color = if (isFocused || isCurrent) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    if (ep.overview.isNotBlank()) {
                      Text(
                        text = ep.overview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                  }

                  Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Watch episode",
                    tint = if (isFocused || isUpNext) ProjectorAmber else MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SubtitlePickerOverlay(
  subtitles: List<SubtitleTrack>,
  selectedSubtitle: SubtitleTrack?,
  isLoading: Boolean,
  onSelect: (SubtitleTrack?) -> Unit,
  onRefresh: () -> Unit,
  onDismiss: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian.copy(alpha = 0.82f))
      .padding(24.dp)
      .testTag("subtitle_picker_overlay"),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      modifier = Modifier
        .widthIn(max = 600.dp)
        .fillMaxWidth()
        .fillMaxHeight(0.80f),
      shape = RoundedCornerShape(22.dp),
      color = CinemaSurface,
      border = BorderStroke(1.5.dp, ProjectorAmber.copy(alpha = 0.65f))
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(22.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Online Subtitles",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = "OpenSubtitles v3 (No API Key) & Enabled Subtitle Addons",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = onRefresh,
              modifier = Modifier
                .size(48.dp)
                .testTag("subtitle_refresh_button")
            ) {
              Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = "Refresh online subtitles",
                tint = ProjectorAmber
              )
            }
            IconButton(
              onClick = onDismiss,
              modifier = Modifier
                .size(48.dp)
                .testTag("subtitle_picker_close")
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close subtitles",
                tint = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }

        Spacer(Modifier.height(14.dp))

        if (isLoading) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            contentAlignment = Alignment.Center
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              CircularProgressIndicator(color = ProjectorAmber)
              Spacer(Modifier.height(12.dp))
              Text(
                text = "Searching online subtitles…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
          ) {
            item(key = "subtitle_off") {
              val isOff = selectedSubtitle == null
              TvFocusableSurface(
                onClick = { onSelect(null) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("subtitle_option_off"),
                shape = RoundedCornerShape(12.dp),
                focusedScale = 1.02f
              ) { isFocused ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Text(
                    text = "Off (Disable Subtitles)",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isFocused || isOff) ProjectorAmber else MaterialTheme.colorScheme.onSurface
                  )
                  if (isOff) {
                    Icon(
                      imageVector = Icons.Filled.Check,
                      contentDescription = "Selected",
                      tint = ProjectorAmber
                    )
                  }
                }
              }
            }

            if (subtitles.isEmpty()) {
              item(key = "subtitle_empty") {
                Surface(
                  modifier = Modifier.fillMaxWidth(),
                  shape = RoundedCornerShape(12.dp),
                  color = CinemaSurfaceHigh
                ) {
                  Text(
                    text = "No online subtitles found for this video. Subtitles require a movie or episode selected from the catalog (with an IMDb ID).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                  )
                }
              }
            } else {
              items(subtitles, key = { it.id + it.url }) { track ->
                val isSelected = selectedSubtitle?.url == track.url
                TvFocusableSurface(
                  onClick = { onSelect(track) },
                  modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_option_${track.id}"),
                  shape = RoundedCornerShape(12.dp),
                  focusedScale = 1.02f
                ) { isFocused ->
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                  ) {
                    Box(
                      modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ProjectorAmber.copy(alpha = 0.2f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                      Text(
                        text = track.langCode.uppercase().take(3),
                        style = MaterialTheme.typography.labelSmall,
                        color = ProjectorAmber
                      )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = track.displayLanguage,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isFocused || isSelected) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = "${track.label} • ${track.sourceName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                    if (isSelected) {
                      Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Selected subtitle",
                        tint = StreamReadyEmerald
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private data class AudioTrackOption(
  val groupIndex: Int,
  val trackIndex: Int,
  val label: String,
  val languageCode: String,
  val details: String,
  val isSelected: Boolean
)

@OptIn(UnstableApi::class)
private fun extractAudioTracks(tracks: Tracks): List<AudioTrackOption> {
  val audioGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }
  val out = mutableListOf<AudioTrackOption>()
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
        AudioTrackOption(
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

@Composable
private fun AudioTrackPickerOverlay(
  audioTracks: List<AudioTrackOption>,
  onSelect: (AudioTrackOption) -> Unit,
  onDismiss: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian.copy(alpha = 0.82f))
      .padding(24.dp)
      .testTag("audio_picker_overlay"),
    contentAlignment = Alignment.Center
  ) {
    Surface(
      modifier = Modifier
        .widthIn(max = 560.dp)
        .fillMaxWidth()
        .fillMaxHeight(0.75f),
      shape = RoundedCornerShape(22.dp),
      color = CinemaSurface,
      border = BorderStroke(1.5.dp, ProjectorAmber.copy(alpha = 0.65f))
    ) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(22.dp)
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Audio Tracks",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground
            )
            Text(
              text = "Switch embedded audio language or surround track",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          IconButton(
            onClick = onDismiss,
            modifier = Modifier
              .size(48.dp)
              .testTag("audio_picker_close")
          ) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Close audio tracks",
              tint = MaterialTheme.colorScheme.onSurface
            )
          }
        }

        Spacer(Modifier.height(14.dp))

        if (audioTracks.isEmpty()) {
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            contentAlignment = Alignment.Center
          ) {
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = RoundedCornerShape(12.dp),
              color = CinemaSurfaceHigh
            ) {
              Text(
                text = "No selectable audio tracks detected yet. Wait for playback to start or this stream may only have a single default track.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
              )
            }
          }
        } else {
          LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp)
          ) {
            items(
              items = audioTracks,
              key = { "${it.groupIndex}_${it.trackIndex}" }
            ) { option ->
              TvFocusableSurface(
                onClick = { onSelect(option) },
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("audio_option_${option.groupIndex}_${option.trackIndex}"),
                shape = RoundedCornerShape(12.dp),
                focusedScale = 1.02f
              ) { isFocused ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  Box(
                    modifier = Modifier
                      .clip(RoundedCornerShape(6.dp))
                      .background(ProjectorAmber.copy(alpha = 0.2f))
                      .padding(horizontal = 8.dp, vertical = 4.dp)
                  ) {
                    Text(
                      text = option.languageCode,
                      style = MaterialTheme.typography.labelSmall,
                      color = ProjectorAmber
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = option.label,
                      style = MaterialTheme.typography.titleSmall,
                      color = if (isFocused || option.isSelected) ProjectorAmber else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                    Text(
                      text = option.details,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  if (option.isSelected) {
                    Icon(
                      imageVector = Icons.Filled.Check,
                      contentDescription = "Selected audio track",
                      tint = StreamReadyEmerald
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun inferSubtitleMimeType(url: String, label: String): String {
  val lower = "${url.lowercase()} ${label.lowercase()}"
  return when {
    lower.contains(".vtt") -> MimeTypes.TEXT_VTT
    lower.contains(".ass") || lower.contains(".ssa") -> MimeTypes.TEXT_SSA
    lower.contains(".ttml") || lower.contains(".xml") -> MimeTypes.APPLICATION_TTML
    else -> MimeTypes.APPLICATION_SUBRIP
  }
}
