package io.github.askairt.cineratv.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.askairt.cineratv.ui.theme.CinemaObsidian
import io.github.askairt.cineratv.ui.theme.CinemaOutline
import io.github.askairt.cineratv.ui.theme.ProjectorAmber
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private sealed interface GestureHud {
  data object SeekBackward : GestureHud
  data object SeekForward : GestureHud
  data class PlayPause(val playing: Boolean) : GestureHud
  data class Brightness(val fraction: Float) : GestureHud
  data class Volume(val fraction: Float) : GestureHud
}

private enum class VerticalLane { VOLUME, BRIGHTNESS }

/**
 * Full-screen touch layer for the player:
 * - single tap toggles the OSD;
 * - double tap left/right/middle seeks -10s/+10s or toggles play/pause;
 * - vertical swipe on the left half changes media volume, right half brightness.
 *
 * Disabled while a drawer or dialog is open or while in PiP. The TV remote path
 * stays in PlayerScreen's key handler.
 */
@Composable
fun PlayerGestureSurface(
  enabled: Boolean,
  onTap: () -> Unit,
  onSeekBy: (Long) -> Unit,
  onTogglePlayPause: () -> Boolean,
  currentBrightness: () -> Float,
  onBrightnessChange: (Float) -> Unit,
  currentVolume: () -> Float,
  onVolumeChange: (Float) -> Unit,
  modifier: Modifier = Modifier
) {
  var hud by remember { mutableStateOf<GestureHud?>(null) }
  var hudTick by remember { mutableIntStateOf(0) }
  var lane by remember { mutableStateOf(VerticalLane.BRIGHTNESS) }
  var dragStartFraction by remember { mutableStateOf(0f) }
  var dragAccumulated by remember { mutableStateOf(0f) }

  val tapHandler by rememberUpdatedState(onTap)
  val seekHandler by rememberUpdatedState(onSeekBy)
  val toggleHandler by rememberUpdatedState(onTogglePlayPause)
  val brightnessReader by rememberUpdatedState(currentBrightness)
  val brightnessWriter by rememberUpdatedState(onBrightnessChange)
  val volumeReader by rememberUpdatedState(currentVolume)
  val volumeWriter by rememberUpdatedState(onVolumeChange)

  LaunchedEffect(hud, hudTick) {
    val current = hud ?: return@LaunchedEffect
    delay(if (current is GestureHud.Brightness || current is GestureHud.Volume) 900L else 650L)
    hud = null
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .pointerInput(enabled) {
        if (!enabled) return@pointerInput
        detectTapGestures(
          onTap = { tapHandler() },
          onDoubleTap = { offset ->
            val width = size.width.toFloat().coerceAtLeast(1f)
            when {
              offset.x < width * 0.4f -> {
                seekHandler(-10_000L)
                hud = GestureHud.SeekBackward
              }
              offset.x > width * 0.6f -> {
                seekHandler(10_000L)
                hud = GestureHud.SeekForward
              }
              else -> {
                val playing = toggleHandler()
                hud = GestureHud.PlayPause(playing)
              }
            }
            hudTick++
          }
        )
      }
      .pointerInput(enabled) {
        if (!enabled) return@pointerInput
        detectVerticalDragGestures(
          onDragStart = { offset ->
            val width = size.width.toFloat().coerceAtLeast(1f)
            lane = if (offset.x < width / 2f) VerticalLane.VOLUME else VerticalLane.BRIGHTNESS
            dragAccumulated = 0f
            dragStartFraction = if (lane == VerticalLane.VOLUME) {
              volumeReader()
            } else {
              brightnessReader()
            }
          },
          onVerticalDrag = { change, dragAmount ->
            change.consume()
            dragAccumulated += dragAmount
            val span = size.height.toFloat().coerceAtLeast(1f) * 0.7f
            val delta = -dragAccumulated / span
            val fraction = (dragStartFraction + delta).coerceIn(0f, 1f)
            if (lane == VerticalLane.VOLUME) {
              volumeWriter(fraction)
              hud = GestureHud.Volume(fraction)
            } else {
              val clamped = fraction.coerceAtLeast(0.01f)
              brightnessWriter(clamped)
              hud = GestureHud.Brightness(clamped)
            }
            hudTick++
          },
          onDragEnd = { hudTick++ },
          onDragCancel = { hudTick++ }
        )
      }
      .testTag("player_gesture_surface"),
    contentAlignment = Alignment.Center
  ) {
    hud?.let { current -> PlayerGestureHud(current) }
  }
}

@Composable
private fun PlayerGestureHud(hud: GestureHud) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = CinemaObsidian.copy(alpha = 0.84f),
    border = BorderStroke(1.dp, CinemaOutline.copy(alpha = 0.5f)),
    modifier = Modifier.testTag("player_gesture_hud")
  ) {
    when (hud) {
      GestureHud.SeekBackward -> HudPill(Icons.Filled.Replay10, "-10s")
      GestureHud.SeekForward -> HudPill(Icons.Filled.Forward10, "+10s")
      is GestureHud.PlayPause -> HudPill(
        icon = if (hud.playing) Icons.Filled.PlayArrow else Icons.Filled.Pause,
        label = if (hud.playing) "Play" else "Pause"
      )
      is GestureHud.Brightness -> HudLevel(Icons.Filled.BrightnessHigh, "Brightness", hud.fraction)
      is GestureHud.Volume -> HudLevel(
        icon = if (hud.fraction <= 0.01f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
        label = "Volume",
        fraction = hud.fraction
      )
    }
  }
}

@Composable
private fun HudPill(icon: ImageVector, label: String) {
  Row(
    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp)
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = ProjectorAmber,
      modifier = Modifier.size(28.dp)
    )
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      color = Color.White
    )
  }
}

@Composable
private fun HudLevel(icon: ImageVector, label: String, fraction: Float) {
  val clamped = fraction.coerceIn(0f, 1f)
  Column(
    modifier = Modifier
      .width(180.dp)
      .padding(horizontal = 18.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = ProjectorAmber,
        modifier = Modifier.size(22.dp)
      )
      Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        modifier = Modifier.weight(1f)
      )
      Text(
        text = "${(clamped * 100f).roundToInt()}%",
        style = MaterialTheme.typography.labelMedium,
        color = ProjectorAmber
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(5.dp)
        .background(Color.White.copy(alpha = 0.18f), RoundedCornerShape(3.dp))
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(clamped)
          .height(5.dp)
          .background(ProjectorAmber, RoundedCornerShape(3.dp))
      )
    }
  }
}
