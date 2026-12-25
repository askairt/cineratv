package io.github.askairt.cineratv.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import io.github.askairt.cineratv.cast.CastPhase
import io.github.askairt.cineratv.cast.CastQueueItem
import io.github.askairt.cineratv.cast.CastSessionState
import io.github.askairt.cineratv.cast.DiscoveredReceiver
import io.github.askairt.cineratv.cast.PairedReceiver
import io.github.askairt.cineratv.cast.protocol.AspectMode
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.SubtitleTrack
import io.github.askairt.cineratv.ui.components.CinemaChip
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.CinemaSurface
import io.github.askairt.cineratv.ui.theme.CinemaSurfaceElevated
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import io.github.askairt.cineratv.ui.theme.StreamReadyEmerald
import io.github.askairt.cineratv.ui.viewmodel.CastViewModel
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pairing and device selection. Discovery starts when the dialog opens and
 * stops when it closes; casting starts from the selected source that is already
 * resolved on this phone.
 */
@Composable
fun CastDeviceDialog(
  viewModel: CastViewModel,
  request: PlaybackRequest?,
  startPositionMs: Long,
  initialSubtitle: SubtitleTrack? = null,
  queue: List<CastQueueItem> = emptyList(),
  onDismiss: () -> Unit,
  onCastStarted: () -> Unit
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val subtitleTracks by viewModel.subtitleTracks.collectAsStateWithLifecycle()
  val isLoadingSubtitles by viewModel.isLoadingSubtitles.collectAsStateWithLifecycle()
  var selectedSubtitle by remember(initialSubtitle?.url) { mutableStateOf(initialSubtitle) }
  var code by remember { mutableStateOf("") }
  var manualHost by remember { mutableStateOf("") }
  var manualPort by remember { mutableStateOf("47800") }
  val context = LocalContext.current
  val notificationPermission = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { }

  LaunchedEffect(Unit) {
    viewModel.refreshReceivers()
    viewModel.startDiscovery()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    ) {
      notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
  }
  LaunchedEffect(request) {
    viewModel.loadSubtitleTracks(request)
  }
  DisposableEffect(Unit) {
    onDispose { viewModel.stopDiscovery() }
  }

  val pairedKeys = state.receivers.map { "${it.host}:${it.port}" }.toSet()
  val pairedIds = state.receivers.map { it.id }.toSet()
  val unpaired = state.discovered.filterNot {
    "${it.host}:${it.port}" in pairedKeys || (it.id != null && it.id in pairedIds)
  }

  val availableSubtitles = remember(subtitleTracks, initialSubtitle) {
    (listOfNotNull(initialSubtitle) + subtitleTracks).distinctBy { it.url }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Surface(
      modifier = Modifier
        .padding(16.dp)
        .fillMaxWidth(0.96f)
        .widthIn(max = 600.dp)
        .heightIn(max = 680.dp),
      shape = MaterialTheme.shapes.extraLarge,
      color = CinemaSurface,
      border = BorderStroke(1.dp, CinemaOutline)
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Icon(Icons.Filled.Tv, contentDescription = null, tint = ProjectorAmber)
          Column(modifier = Modifier.weight(1f)) {
            Text(
              if (request == null) "Pair a TV" else "Play on TV",
              style = MaterialTheme.typography.headlineSmall
            )
            Text(
              request?.title ?: "Cinera TV Receiver",
              style = MaterialTheme.typography.bodySmall,
              color = ProjectorAmber,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = "Close")
          }
        }

        Text(
          if (request == null) {
            "Pair a TV once. Casting starts from the player's Cast button or a source picker."
          } else {
            "The phone resolves the stream and the TV only plays it. Keep the " +
              "Cinera TV Receiver app open on the TV."
          },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedTextField(
          value = code,
          onValueChange = { code = it.filter(Char::isDigit).take(6) },
          label = { Text("Pairing code shown on the TV") },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          modifier = Modifier.fillMaxWidth()
        )

        state.pairMessage?.let { message ->
          Text(
            message,
            color = if (state.pairError) MaterialTheme.colorScheme.error else StreamReadyEmerald,
            style = MaterialTheme.typography.bodySmall
          )
        }

        if (request != null) {
          SectionLabel("Subtitles")
          when {
            isLoadingSubtitles && availableSubtitles.isEmpty() -> Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = ProjectorAmber
              )
              Text(
                "Finding subtitles…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            availableSubtitles.isEmpty() -> Text(
              "No subtitles found for this title. The TV will play without them.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              item(key = "cast_subtitle_off") {
                CinemaChip(
                  label = "Off",
                  selected = selectedSubtitle == null,
                  onClick = { selectedSubtitle = null },
                  tag = "cast_subtitle_off",
                  compact = true
                )
              }
              items(availableSubtitles, key = { "cast_sub_${it.url}" }) { track ->
                CinemaChip(
                  label = track.displayLanguage.ifBlank { track.langCode },
                  selected = selectedSubtitle?.url == track.url,
                  onClick = { selectedSubtitle = track },
                  tag = "cast_subtitle_${track.langCode}",
                  compact = true
                )
              }
            }
          }
        }

        SectionLabel("Paired TVs")
        if (state.receivers.isEmpty()) {
          Text(
            "No paired TV yet. Enter the code above, then pair a TV found below.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        state.receivers.forEach { receiver ->
          PairedReceiverRow(
            receiver = receiver,
            enabled = !state.isPairing,
            canCast = request != null,
            onCast = {
              if (request != null) {
                viewModel.cast(
                  request,
                  receiver,
                  startPositionMs,
                  selectedSubtitle,
                  availableSubtitles,
                  queue
                )
                onDismiss()
                onCastStarted()
              }
            },
            onUnpair = { viewModel.unpair(receiver) }
          )
        }

        SectionLabel("Found on this network")
        if (state.isDiscovering) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = ProjectorAmber
            )
            Text(
              "Searching for Cinera TV receivers…",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
        state.discoveryError?.let {
          Text(
            "$it. Add the TV manually below.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
        if (!state.isDiscovering && unpaired.isEmpty()) {
          Text(
            "No receivers found. Open Cinera TV Receiver on the TV and refresh.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        unpaired.forEach { receiver ->
          FoundReceiverRow(
            receiver = receiver,
            enabled = code.length == 6 && !state.isPairing,
            onPair = { viewModel.pair(receiver, code) }
          )
        }
        if (state.isPairing) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp,
              color = ProjectorAmber
            )
            Text("Pairing…", style = MaterialTheme.typography.bodySmall)
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(
            onClick = {
              viewModel.stopDiscovery()
              viewModel.startDiscovery()
              viewModel.refreshReceivers()
            }
          ) {
            Text("Refresh")
          }
          TextButton(onClick = onDismiss) { Text("Close") }
        }

        SectionLabel("Add TV manually")
        Text(
          "The receiver shows its IP address and port on the TV screen. Use this " +
            "when the TV network blocks mDNS.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = manualHost,
            onValueChange = { manualHost = it.trim() },
            label = { Text("TV IP") },
            singleLine = true,
            modifier = Modifier.weight(1.4f)
          )
          OutlinedTextField(
            value = manualPort,
            onValueChange = { manualPort = it.filter(Char::isDigit).take(5) },
            label = { Text("Port") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(0.8f)
          )
        }
        Button(
          onClick = { viewModel.pairManual(manualHost, manualPort, code) },
          enabled = manualHost.isNotBlank() && code.length == 6 && !state.isPairing,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text("Pair manually")
        }
      }
    }
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text.uppercase(),
    style = MaterialTheme.typography.labelMedium,
    color = ProjectorAmber
  )
}

@Composable
private fun PairedReceiverRow(
  receiver: PairedReceiver,
  enabled: Boolean,
  canCast: Boolean,
  onCast: () -> Unit,
  onUnpair: () -> Unit
) {
  Surface(
    color = CinemaSurfaceElevated,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(receiver.name, style = MaterialTheme.typography.titleMedium)
        Text(
          "${receiver.host}:${receiver.port}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      if (canCast) {
        Button(onClick = onCast, enabled = enabled) { Text("Cast") }
      }
      TextButton(onClick = onUnpair) { Text("Unpair") }
    }
  }
}

@Composable
private fun FoundReceiverRow(
  receiver: DiscoveredReceiver,
  enabled: Boolean,
  onPair: () -> Unit
) {
  Surface(
    color = CinemaSurfaceElevated,
    shape = MaterialTheme.shapes.medium,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(receiver.name, style = MaterialTheme.typography.titleMedium)
        Text(
          "${receiver.host}:${receiver.port}",
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Button(onClick = onPair, enabled = enabled) { Text("Pair") }
    }
  }
}

@Composable
fun CastRemoteScreen(
  viewModel: CastViewModel,
  onBack: () -> Unit
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val session = state.session
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(CinemaObsidian)
      .padding(16.dp),
    contentAlignment = Alignment.Center
  ) {
    if (session == null) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Text("Nothing is playing on the TV", style = MaterialTheme.typography.headlineSmall)
        Text(
          "Start from a title's source picker or the player's Cast button.",
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onBack) { Text("Close") }
      }
    } else {
      RemoteControls(
        session = session,
        viewModel = viewModel,
        onBack = onBack
      )
    }
  }
}

@Composable
private fun RemoteControls(
  session: CastSessionState,
  viewModel: CastViewModel,
  onBack: () -> Unit
) {
  val controlsEnabled = session.phase == CastPhase.PLAYING ||
    session.phase == CastPhase.PAUSED ||
    session.phase == CastPhase.BUFFERING
  val duration = session.durationMs.coerceAtLeast(0L)
  val maxSlider = duration.coerceAtLeast(1L).toFloat()

  var scrubbing by remember { mutableStateOf(false) }
  var scrubMs by remember(session.sessionId) { mutableStateOf(session.positionMs) }
  LaunchedEffect(session.positionMs) {
    if (!scrubbing) scrubMs = session.positionMs
  }
  var volumeDraft by remember(session.sessionId) { mutableStateOf(session.volume) }
  var volumeDragging by remember { mutableStateOf(false) }
  LaunchedEffect(session.volume) {
    if (!session.muted) volumeDraft = session.volume
  }
  val displayPosition = if (scrubbing) scrubMs else session.positionMs

  Surface(
    modifier = Modifier
      .fillMaxWidth(0.96f)
      .widthIn(max = 680.dp),
    shape = MaterialTheme.shapes.extraLarge,
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Column(
      modifier = Modifier
        .verticalScroll(rememberScrollState())
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      session.backdropUrl?.takeIf { it.isNotBlank() }?.let { url ->
        AsyncImage(
          model = url,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
        )
      }
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          Icons.Filled.Tv,
          contentDescription = null,
          tint = ProjectorAmber,
          modifier = Modifier.size(30.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            session.title,
            style = MaterialTheme.typography.headlineSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
          if (session.subtitleLabel.isNotBlank()) {
            Text(
              session.subtitleLabel,
              style = MaterialTheme.typography.bodySmall,
              color = ProjectorAmber,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
          }
          Text(
            "On ${session.receiverName}",
            color = ProjectorAmber,
            style = MaterialTheme.typography.labelMedium
          )
        }
        IconButton(onClick = onBack) {
          Icon(Icons.Filled.Close, contentDescription = "Close controls")
        }
      }
      Text(
        phaseLabel(session),
        color = if (session.phase == CastPhase.ERROR) {
          MaterialTheme.colorScheme.error
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
        style = MaterialTheme.typography.bodyMedium
      )
      if (session.phase == CastPhase.CONNECTING ||
        session.phase == CastPhase.PREPARING ||
        session.phase == CastPhase.BUFFERING ||
        session.phase == CastPhase.RECONNECTING
      ) {
        CircularProgressIndicator(
          color = ProjectorAmber,
          modifier = Modifier.size(24.dp),
          strokeWidth = 3.dp
        )
      }
      session.error?.let {
        Text(
          it,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall
        )
      }

      session.nextTitle?.takeIf { it.isNotBlank() }?.let { next ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(
            text = "Up next: $next",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          TextButton(
            onClick = { viewModel.skipToNext() },
            enabled = controlsEnabled
          ) { Text("Next episode") }
        }
      }

      if (session.isLive) {
        Text(
          text = "LIVE",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier
            .align(Alignment.Start)
            .testTag("cast_remote_live")
        )
      } else if (duration > 0L) {
        Slider(
          value = displayPosition.coerceIn(0L, duration).toFloat(),
          onValueChange = {
            scrubbing = true
            scrubMs = it.toLong()
          },
          onValueChangeFinished = {
            viewModel.seek(scrubMs)
            scrubbing = false
          },
          valueRange = 0f..maxSlider,
          enabled = controlsEnabled,
          modifier = Modifier.fillMaxWidth()
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Text(formatTime(displayPosition), style = MaterialTheme.typography.labelSmall)
          Text(formatTime(duration), style = MaterialTheme.typography.labelSmall)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
      ) {
        TextButton(
          onClick = { viewModel.seekBy(-30_000L) },
          enabled = controlsEnabled
        ) { Text("-30s") }
        Button(
          onClick = { viewModel.togglePlayPause() },
          enabled = controlsEnabled
        ) {
          Icon(
            if (session.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = null
          )
          Spacer(Modifier.width(6.dp))
          Text(if (session.isPlaying) "Pause" else "Play")
        }
        TextButton(
          onClick = { viewModel.seekBy(30_000L) },
          enabled = controlsEnabled
        ) { Text("+30s") }
      }

      SectionLabel("Playback")
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SPEED_OPTIONS, key = { "cast_speed_$it" }) { speed ->
          CinemaChip(
            label = formatSpeed(speed),
            selected = abs(session.speed - speed) < 0.01f,
            onClick = { viewModel.setSpeed(speed) },
            tag = "cast_speed_${speed.toString().replace('.', '_')}",
            compact = true
          )
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
      ) {
        IconButton(
          onClick = { viewModel.setMuted(!session.muted) },
          enabled = controlsEnabled
        ) {
          Icon(
            if (session.muted || session.volume <= 0f) {
              Icons.AutoMirrored.Filled.VolumeOff
            } else {
              Icons.AutoMirrored.Filled.VolumeUp
            },
            contentDescription = if (session.muted) "Unmute" else "Mute"
          )
        }
        Slider(
          value = if (session.muted && !volumeDragging) {
            0f
          } else {
            volumeDraft.coerceIn(0f, 1f)
          },
          onValueChange = {
            volumeDragging = true
            volumeDraft = it
          },
          onValueChangeFinished = {
            volumeDragging = false
            if (session.muted) viewModel.setMuted(false)
            viewModel.setVolume(volumeDraft)
          },
          valueRange = 0f..1f,
          enabled = controlsEnabled,
          modifier = Modifier.weight(1f)
        )
        Text(
          "${(volumeDraft * 100f).roundToInt()}%",
          style = MaterialTheme.typography.labelSmall
        )
      }

      SectionLabel("Aspect")
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(AspectMode.entries.toList(), key = { "cast_aspect_${it.name}" }) { mode ->
          CinemaChip(
            label = aspectLabel(mode),
            selected = session.aspect == mode,
            onClick = { viewModel.setAspect(mode) },
            tag = "cast_aspect_${mode.name.lowercase()}",
            compact = true
          )
        }
      }

      SectionLabel("Subtitles")
      if (session.subtitleOptions.isEmpty()) {
        Text(
          "No subtitles available for this title.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item(key = "cast_remote_sub_off") {
            CinemaChip(
              label = "Off",
              selected = session.selectedSubtitleUrl == null,
              onClick = { viewModel.setSubtitle(null) },
              tag = "cast_remote_sub_off",
              compact = true
            )
          }
          items(session.subtitleOptions, key = { "cast_remote_sub_${it.url}" }) { option ->
            CinemaChip(
              label = option.language?.takeIf { it.isNotBlank() }
                ?: option.label?.takeIf { it.isNotBlank() }
                ?: "Subtitle",
              selected = session.selectedSubtitleUrl == option.url,
              onClick = { viewModel.setSubtitle(option) },
              tag = "cast_remote_sub_${option.url.hashCode()}",
              compact = true
            )
          }
        }
      }

      SectionLabel("Audio")
      if (session.audioTracks.isEmpty()) {
        Text(
          "Audio tracks appear once the TV starts playing.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(
            session.audioTracks,
            key = { "cast_audio_${it.groupIndex}_${it.trackIndex}" }
          ) { track ->
            CinemaChip(
              label = track.label,
              selected = track.selected,
              onClick = { viewModel.setAudio(track) },
              tag = "cast_remote_audio_${track.groupIndex}_${track.trackIndex}",
              compact = true
            )
          }
        }
      }

      Button(
        onClick = { viewModel.stop() },
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.error
        )
      ) {
        Text("Stop casting")
      }
      Text(
        "Casting keeps running when you close this screen. Use the notification " +
          "or this screen to stop it.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun formatSpeed(speed: Float): String {
  val text = if (abs(speed - speed.roundToInt()) < 0.01f) {
    speed.roundToInt().toString()
  } else {
    String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')
  }
  return "$text×"
}

private fun aspectLabel(mode: AspectMode): String = when (mode) {
  AspectMode.FIT -> "Fit"
  AspectMode.FILL -> "Fill"
  AspectMode.STRETCH -> "Stretch"
}

private fun phaseLabel(session: CastSessionState): String = when (session.phase) {
  CastPhase.CONNECTING -> "Connecting to the TV…"
  CastPhase.PREPARING -> "Preparing the stream…"
  CastPhase.PLAYING -> "Playing on the TV"
  CastPhase.PAUSED -> "Paused on the TV"
  CastPhase.BUFFERING -> "Buffering on the TV…"
  CastPhase.RECONNECTING -> "Reconnecting to the TV…"
  CastPhase.ERROR -> "Cast stopped"
}

private fun formatTime(ms: Long): String {
  val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
  val hours = totalSeconds / 3600L
  val minutes = (totalSeconds % 3600L) / 60L
  val seconds = totalSeconds % 60L
  return if (hours > 0L) {
    String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(Locale.US, "%d:%02d", minutes, seconds)
  }
}

/** Persistent mini-player shown while a cast session is active outside full-screen cast controls. */
@Composable
fun CastMiniBar(
  session: CastSessionState,
  onOpen: () -> Unit,
  onTogglePlay: () -> Unit,
  onStop: () -> Unit,
  modifier: Modifier = Modifier
) {
  val progress = if (session.durationMs > 0L) {
    (session.positionMs.toFloat() / session.durationMs.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 10.dp, vertical = 6.dp)
      .clickable(onClick = onOpen)
      .testTag("cast_mini_bar"),
    shape = RoundedCornerShape(16.dp),
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Column {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Tv,
          contentDescription = null,
          tint = ProjectorAmber,
          modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = session.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = session.episodeLabel.takeIf { it.isNotBlank() } ?: phaseLabel(session),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
        IconButton(
          onClick = onTogglePlay,
          enabled = session.phase != CastPhase.CONNECTING &&
            session.phase != CastPhase.PREPARING &&
            session.phase != CastPhase.RECONNECTING
        ) {
          Icon(
            imageVector = if (session.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
            contentDescription = if (session.isPlaying) "Pause on TV" else "Play on TV"
          )
        }
        IconButton(onClick = onStop) {
          Icon(Icons.Filled.Close, contentDescription = "Stop casting")
        }
      }
      if (session.durationMs > 0L) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(2.dp),
          color = ProjectorAmber,
          trackColor = CinemaOutline
        )
      }
    }
  }
}
