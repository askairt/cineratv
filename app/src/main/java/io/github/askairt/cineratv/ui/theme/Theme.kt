package io.github.askairt.cineratv.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CinemaDarkColorScheme = darkColorScheme(
  primary = ProjectorAmber,
  onPrimary = CinemaObsidian,
  primaryContainer = ProjectorAmberContainer,
  onPrimaryContainer = ProjectorAmberBright,
  secondary = TerracottaAccent,
  onSecondary = CinemaObsidian,
  secondaryContainer = CinemaSurfaceElevated,
  onSecondaryContainer = AlabasterText,
  tertiary = StreamReadyEmerald,
  onTertiary = CinemaObsidian,
  background = CinemaObsidian,
  onBackground = AlabasterText,
  surface = CinemaSurface,
  onSurface = AlabasterText,
  surfaceVariant = CinemaSurfaceHigh,
  onSurfaceVariant = PewterText,
  surfaceContainerLowest = CinemaObsidian,
  surfaceContainerLow = CinemaSurface,
  surfaceContainer = CinemaSurfaceHigh,
  surfaceContainerHigh = CinemaSurfaceElevated,
  outline = CinemaOutline,
  outlineVariant = CinemaSurfaceElevated,
  error = AlertCrimson,
  onError = AlabasterText
)

private val CineraShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(14.dp),
  large = RoundedCornerShape(20.dp),
  extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun CineraTheme(content: @Composable () -> Unit) {
  // Shrinks the whole dp grid one notch on phones before MaterialTheme is built,
  // so every screen inherits the compact scale without per-screen tuning.
  ProvideResponsiveMetrics {
    MaterialTheme(
      colorScheme = CinemaDarkColorScheme,
      typography = CineraTypography,
      shapes = CineraShapes,
      content = content
    )
  }
}
