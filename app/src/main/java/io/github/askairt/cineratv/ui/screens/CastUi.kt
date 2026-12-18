package io.github.askairt.cineratv.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.content.ContextCompat
import io.github.askairt.cineratv.cast.CastPhase
import io.github.askairt.cineratv.cast.CastSessionState
import io.github.askairt.cineratv.cast.DiscoveredReceiver
import io.github.askairt.cineratv.cast.PairedReceiver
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
                viewModel.cast(request, receiver, startPositionMs, selectedSubtitle)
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
      .padding(24.dp),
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
        onPause = { viewModel.pause() },
        onResume = { viewModel.resume() },
        onSeekBy = { delta ->
          val target = (session.positionMs + delta).coerceAtLeast(0L)
          viewModel.seek(target)
        },
        onStop = { viewModel.stop() },
        onBack = onBack
      )
    }
  }
}

@Composable
private fun RemoteControls(
  session: CastSessionState,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onSeekBy: (Long) -> Unit,
  onStop: () -> Unit,
  onBack: () -> Unit
) {
  Surface(
    modifier = Modifier
      .fillMaxWidth(0.96f)
      .widthIn(max = 620.dp),
    shape = MaterialTheme.shapes.extraLarge,
    color = CinemaSurface,
    border = BorderStroke(1.dp, CinemaOutline)
  ) {
    Column(
      modifier = Modifier.padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Icon(Icons.Filled.Tv, contentDescription = null, tint = ProjectorAmber, modifier = Modifier.size(38.dp))
      Text(
        session.title,
        style = MaterialTheme.typography.headlineSmall,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
      Text(
        "On ${session.receiverName}",
        color = ProjectorAmber,
        style = MaterialTheme.typography.titleMedium
      )
      Text(
        phaseLabel(session),
        color = if (session.phase == CastPhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium
      )
      if (session.phase == CastPhase.CONNECTING ||
        session.phase == CastPhase.PREPARING ||
        session.phase == CastPhase.BUFFERING
      ) {
        CircularProgressIndicator(color = ProjectorAmber, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
      }
      if (session.durationMs > 0L) {
        Text(
          "${formatTime(session.positionMs)} / ${formatTime(session.durationMs)}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      session.error?.let {
        Text(
          it,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall
        )
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        val controlsEnabled = session.phase == CastPhase.PLAYING ||
          session.phase == CastPhase.PAUSED ||
          session.phase == CastPhase.BUFFERING
        TextButton(onClick = { onSeekBy(-10_000L) }, enabled = controlsEnabled) { Text("-10s") }
        Button(
          onClick = { if (session.isPlaying) onPause() else onResume() },
          enabled = controlsEnabled
        ) {
          Text(if (session.isPlaying) "Pause" else "Play")
        }
        TextButton(onClick = { onSeekBy(10_000L) }, enabled = controlsEnabled) { Text("+10s") }
      }
      Button(
        onClick = onStop,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.error
        )
      ) {
        Text("Stop casting")
      }
      TextButton(onClick = onBack) { Text("Close controls") }
      Text(
        "Casting keeps running when you close this screen. Use the notification " +
          "or this screen to stop it.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

private fun phaseLabel(session: CastSessionState): String = when (session.phase) {
  CastPhase.CONNECTING -> "Connecting to the TV…"
  CastPhase.PREPARING -> "Preparing the stream…"
  CastPhase.PLAYING -> "Playing on the TV"
  CastPhase.PAUSED -> "Paused on the TV"
  CastPhase.BUFFERING -> "Buffering on the TV…"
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
