package io.github.askairt.cineratv.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.askairt.cineratv.data.settings.ThemePrefs

private val CineraShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(26.dp)
)

/**
 * Applies the user's palette in the resolved Light/Dark mode.
 *
 * Both choices live in [ThemePrefs] as Compose state, so a change in Settings
 * rebuilds the scheme here and repaints the app. [CineraActiveTokens] is fed the
 * same tokens: the legacy named colours (`ProjectorAmber`, `CinemaObsidian`, ...)
 * read it, which is what keeps the hand-painted TV surfaces in step with
 * Material 3 widgets instead of drifting apart.
 */
@Composable
fun CineraTheme(
  darkTheme: Boolean = ThemePrefs.isDark(LocalContext.current),
  content: @Composable () -> Unit
) {
  val palette = ThemePrefs.palette
  val tokens = remember(palette, darkTheme) { palette.tokens(darkTheme) }
  val colorScheme = remember(tokens) { tokens.toColorScheme() }

  // Before children compose, so the first frame uses the new palette; the side
  // effect afterwards invalidates composables that were skipped.
  CineraActiveTokens.prepare(tokens)

  // Shrinks the whole dp grid one notch on phones before MaterialTheme is built,
  // so every screen inherits the compact scale without per-screen tuning.
  ProvideResponsiveMetrics {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = CineraTypography,
      shapes = CineraShapes
    ) {
      SideEffect { CineraActiveTokens.publish(tokens) }
      content()
    }
  }
}