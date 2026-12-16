package io.github.askairt.cineratv.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Hides or restores the status and navigation bars.
 *
 * Used by the player: on a phone in portrait the system bars plus the OSD ate
 * about a fifth of the frame, and on TV they are permanently unnecessary. The
 * bars come back temporarily on a swipe from the edge
 * ([WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE]) and are
 * restored as soon as the player leaves composition.
 */
@Composable
fun ImmersiveSystemBars(enabled: Boolean) {
  val view = LocalView.current
  val context = LocalContext.current

  DisposableEffect(enabled, view, context) {
    val window = context.findActivity()?.window
    if (window == null) {
      onDispose { }
    } else {
      val controller = WindowCompat.getInsetsController(window, view)
      controller.systemBarsBehavior =
        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      if (enabled) {
        controller.hide(WindowInsetsCompat.Type.systemBars())
      } else {
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
      onDispose {
        // Leaving the player (or toggling immersive off) must never strand the
        // user without a status bar.
        controller.show(WindowInsetsCompat.Type.systemBars())
      }
    }
  }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

/**
 * Picture-in-Picture state of the activity, mirrored into Compose state.
 *
 * The PiP window renders the same composition as the full-screen player, only
 * scaled into a thumbnail. Any OSD or drawer left visible would cover the whole
 * thumbnail, so the player hides its chrome while this is true.
 */
object PipMode {
  var isActive by mutableStateOf(false)
}

/**
 * Forces the activity into landscape while [enabled].
 *
 * The player is laid out for a wide frame (centre transport, bottom settings
 * rail, side drawers). On a phone held upright that layout collapses, so the
 * player always takes landscape and releases the lock when it leaves.
 */
@Composable
fun LockLandscape(enabled: Boolean) {
  val context = LocalContext.current
  val activity = context.findActivity()
  DisposableEffect(enabled, activity) {
    if (activity == null) {
      onDispose { }
    } else {
      if (enabled) {
        activity.requestedOrientation =
          android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
      }
      onDispose {
        activity.requestedOrientation =
          android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
      }
    }
  }
}
