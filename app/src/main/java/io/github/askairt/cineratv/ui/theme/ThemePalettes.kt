package io.github.askairt.cineratv.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Curated non-neon architectural cinema palettes, each with a complete Dark
 * and Light variant.
 *
 * Enum identifiers are intentionally preserved (`MIDNIGHT`, `CRIMSON`, ...) so
 * persisted user selections in [io.github.askairt.cineratv.data.settings.ThemePrefs]
 * migrate cleanly without resetting preferences.
 */
enum class CineraPaletteId(val label: String, val description: String) {
  MIDNIGHT("Criterion Brass", "Warm obsidian & muted champagne, built for dark rooms"),
  CRIMSON("Velvet Matinee", "Boutique arthouse plum charcoal & muted rosewood"),
  OCEAN("Nordic Hi-Fi", "Brushed slate charcoal & desaturated steel fog"),
  EMERALD("Botanical Slate", "Matte ceramic charcoal & calm desaturated sage"),
  AMBER("Swiss Terracotta", "Editorial warm ink & tactile matte clay"),
  VIOLET("Leica Monochrome", "Pure OLED black & warm alabaster minimalism");

  fun tokens(dark: Boolean): CineraTokens = when (this) {
    MIDNIGHT -> if (dark) CriterionBrassDark else CriterionBrassLight
    CRIMSON -> if (dark) VelvetMatineeDark else VelvetMatineeLight
    OCEAN -> if (dark) NordicHiFiDark else NordicHiFiLight
    EMERALD -> if (dark) BotanicalSlateDark else BotanicalSlateLight
    AMBER -> if (dark) SwissTerracottaDark else SwissTerracottaLight
    VIOLET -> if (dark) LeicaMonoDark else LeicaMonoLight
  }

  /** Swatches for the settings picker: accent, secondary, success, then the base. */
  fun preview(dark: Boolean): List<Color> = tokens(dark).let {
    listOf(it.primary, it.secondary, it.success, it.background)
  }
}

data class CineraTokens(
  val dark: Boolean,
  val background: Color,
  val surface: Color,
  val surfaceHigh: Color,
  val surfaceElevated: Color,
  val outline: Color,
  val primary: Color,
  val primaryBright: Color,
  val primaryContainer: Color,
  val secondary: Color,
  val onBackground: Color,
  val onSurfaceVariant: Color,
  val muted: Color,
  val success: Color,
  val error: Color
) {
  fun toColorScheme(): ColorScheme {
    val onAccent = if (dark) background else Color.White
    val container = error.copy(alpha = if (dark) 0.22f else 0.14f)

    return if (dark) {
      darkColorScheme(
        primary = primary,
        onPrimary = onAccent,
        primaryContainer = primaryContainer,
        onPrimaryContainer = primaryBright,
        inversePrimary = secondary,
        secondary = secondary,
        onSecondary = onAccent,
        secondaryContainer = surfaceElevated,
        onSecondaryContainer = onBackground,
        tertiary = success,
        onTertiary = onAccent,
        tertiaryContainer = surfaceElevated,
        onTertiaryContainer = onBackground,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onBackground,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = Color.Transparent,
        surfaceBright = surfaceHigh,
        surfaceDim = background,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surfaceHigh,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceElevated,
        inverseSurface = onBackground,
        inverseOnSurface = background,
        outline = outline,
        outlineVariant = surfaceElevated,
        scrim = Color.Black,
        error = error,
        onError = onAccent,
        errorContainer = container,
        onErrorContainer = onBackground
      )
    } else {
      lightColorScheme(
        primary = primary,
        onPrimary = onAccent,
        primaryContainer = primaryContainer,
        onPrimaryContainer = primary,
        inversePrimary = primaryBright,
        secondary = secondary,
        onSecondary = onAccent,
        secondaryContainer = surfaceHigh,
        onSecondaryContainer = onBackground,
        tertiary = success,
        onTertiary = onAccent,
        tertiaryContainer = surfaceHigh,
        onTertiaryContainer = onBackground,
        background = background,
        onBackground = onBackground,
        surface = surface,
        onSurface = onBackground,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = onSurfaceVariant,
        surfaceTint = Color.Transparent,
        surfaceBright = surface,
        surfaceDim = surfaceHigh,
        surfaceContainerLowest = surface,
        surfaceContainerLow = surfaceHigh,
        surfaceContainer = surfaceHigh,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceElevated,
        inverseSurface = onBackground,
        inverseOnSurface = surface,
        outline = outline,
        outlineVariant = surfaceElevated,
        scrim = Color.Black,
        error = error,
        onError = onAccent,
        errorContainer = container,
        onErrorContainer = onBackground
      )
    }
  }
}

internal object CineraActiveTokens {
  @Volatile private var latest: CineraTokens = CriterionBrassDark
  private var published: CineraTokens = CriterionBrassDark
  private val revision = mutableStateOf(0)

  val current: CineraTokens
    get() {
      revision.value
      return latest
    }

  fun prepare(tokens: CineraTokens) {
    latest = tokens
  }

  fun publish(tokens: CineraTokens) {
    if (published == tokens) return
    published = tokens
    latest = tokens
    revision.value++
  }
}

private fun tokens(
  dark: Boolean,
  background: Long,
  surface: Long,
  surfaceHigh: Long,
  surfaceElevated: Long,
  outline: Long,
  primary: Long,
  primaryBright: Long,
  primaryContainer: Long,
  secondary: Long,
  onBackground: Long,
  onSurfaceVariant: Long,
  muted: Long,
  success: Long,
  error: Long
) = CineraTokens(
  dark = dark,
  background = Color(background),
  surface = Color(surface),
  surfaceHigh = Color(surfaceHigh),
  surfaceElevated = Color(surfaceElevated),
  outline = Color(outline),
  primary = Color(primary),
  primaryBright = Color(primaryBright),
  primaryContainer = Color(primaryContainer),
  secondary = Color(secondary),
  onBackground = Color(onBackground),
  onSurfaceVariant = Color(onSurfaceVariant),
  muted = Color(muted),
  success = Color(success),
  error = Color(error)
)

/**
 * Projects a Material You (Android 12+ wallpaper) [ColorScheme] onto the
 * Cinera token set, so legacy named colours such as `CinemaObsidian` and
 * `ProjectorAmber` follow dynamic colour exactly like Material 3 widgets.
 *
 * `primaryBright` and `muted` have no direct scheme role; they are blended
 * from the scheme's own colours so contrast stays in the same family.
 */
fun dynamicTokens(dark: Boolean, scheme: ColorScheme): CineraTokens = CineraTokens(
  dark = dark,
  background = scheme.background,
  surface = scheme.surface,
  surfaceHigh = scheme.surfaceVariant,
  surfaceElevated = scheme.surfaceContainerHigh,
  outline = scheme.outline,
  primary = scheme.primary,
  primaryBright = lerp(scheme.primary, Color.White, 0.20f),
  primaryContainer = scheme.primaryContainer,
  secondary = scheme.secondary,
  onBackground = scheme.onBackground,
  onSurfaceVariant = scheme.onSurfaceVariant,
  muted = lerp(scheme.background, scheme.onSurfaceVariant, 0.62f),
  success = scheme.tertiary,
  error = scheme.error
)

// --- Criterion Brass (MIDNIGHT) ---

internal val CriterionBrassDark = tokens(
  dark = true,
  background = 0xFF0F0E0D,
  surface = 0xFF1B1917,
  surfaceHigh = 0xFF24211E,
  surfaceElevated = 0xFF2E2A26,
  outline = 0xFF3A3530,
  primary = 0xFFC9A46B,
  primaryBright = 0xFFDFC08E,
  primaryContainer = 0xFF2E261A,
  secondary = 0xFFA68B6B,
  onBackground = 0xFFEFECE6,
  onSurfaceVariant = 0xFFA39D93,
  muted = 0xFF736E66,
  success = 0xFF7FA382,
  error = 0xFFC46D6A
)

internal val CriterionBrassLight = tokens(
  dark = false,
  background = 0xFFF6F3EE,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFECE7DF,
  surfaceElevated = 0xFFE0D9CE,
  outline = 0xFFC7BFB3,
  primary = 0xFF8A6832,
  primaryBright = 0xFFA88246,
  primaryContainer = 0xFFF3E6CE,
  secondary = 0xFF7A6147,
  onBackground = 0xFF191715,
  onSurfaceVariant = 0xFF5B554D,
  muted = 0xFF8A837A,
  success = 0xFF3B6E47,
  error = 0xFF9E3F3C
)

// --- Velvet Matinee (CRIMSON) ---

internal val VelvetMatineeDark = tokens(
  dark = true,
  background = 0xFF120D0E,
  surface = 0xFF201618,
  surfaceHigh = 0xFF2A1D20,
  surfaceElevated = 0xFF352629,
  outline = 0xFF453337,
  primary = 0xFFC9737E,
  primaryBright = 0xFFDF939D,
  primaryContainer = 0xFF361D21,
  secondary = 0xFFB08479,
  onBackground = 0xFFF2EBE5,
  onSurfaceVariant = 0xFFA8989B,
  muted = 0xFF78696C,
  success = 0xFF7FA38A,
  error = 0xFFD16D6D
)

internal val VelvetMatineeLight = tokens(
  dark = false,
  background = 0xFFF7F2F2,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFEDE4E5,
  surfaceElevated = 0xFFE2D5D7,
  outline = 0xFFCBB9BC,
  primary = 0xFF8F3E49,
  primaryBright = 0xFFAD525E,
  primaryContainer = 0xFFF4DCE0,
  secondary = 0xFF7D5850,
  onBackground = 0xFF1C1315,
  onSurfaceVariant = 0xFF615255,
  muted = 0xFF8F7F82,
  success = 0xFF3A6B4A,
  error = 0xFFA63A3A
)

// --- Nordic Hi-Fi (OCEAN) ---

internal val NordicHiFiDark = tokens(
  dark = true,
  background = 0xFF101316,
  surface = 0xFF1A1F24,
  surfaceHigh = 0xFF222930,
  surfaceElevated = 0xFF2B343D,
  outline = 0xFF38434E,
  primary = 0xFF7FA1B8,
  primaryBright = 0xFFA0BED1,
  primaryContainer = 0xFF1E2D38,
  secondary = 0xFF8C9AA6,
  onBackground = 0xFFE6EBF0,
  onSurfaceVariant = 0xFF8E9AA6,
  muted = 0xFF64707C,
  success = 0xFF73A18D,
  error = 0xFFC77272
)

internal val NordicHiFiLight = tokens(
  dark = false,
  background = 0xFFF1F4F7,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFE5EBF0,
  surfaceElevated = 0xFFD8E0E8,
  outline = 0xFFB8C4CF,
  primary = 0xFF3B6480,
  primaryBright = 0xFF4F7D9C,
  primaryContainer = 0xFFD9E8F2,
  secondary = 0xFF566673,
  onBackground = 0xFF12171C,
  onSurfaceVariant = 0xFF525F6B,
  muted = 0xFF7E8B96,
  success = 0xFF2F6E56,
  error = 0xFF9E4040
)

// --- Botanical Slate (EMERALD) ---

internal val BotanicalSlateDark = tokens(
  dark = true,
  background = 0xFF101210,
  surface = 0xFF1A1E1A,
  surfaceHigh = 0xFF222722,
  surfaceElevated = 0xFF2C322C,
  outline = 0xFF394139,
  primary = 0xFF8EA885,
  primaryBright = 0xFFABC4A3,
  primaryContainer = 0xFF222E1F,
  secondary = 0xFFA39E84,
  onBackground = 0xFFEAECE8,
  onSurfaceVariant = 0xFF929B90,
  muted = 0xFF687066,
  success = 0xFF7FA87C,
  error = 0xFFC7756E
)

internal val BotanicalSlateLight = tokens(
  dark = false,
  background = 0xFFF2F5F1,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFE6ECE4,
  surfaceElevated = 0xFFD9E2D7,
  outline = 0xFFBAC6B7,
  primary = 0xFF44693B,
  primaryBright = 0xFF58824D,
  primaryContainer = 0xFFDBEBD6,
  secondary = 0xFF6B664C,
  onBackground = 0xFF141814,
  onSurfaceVariant = 0xFF525C50,
  muted = 0xFF7D877B,
  success = 0xFF346936,
  error = 0xFFA1433B
)

// --- Swiss Terracotta (AMBER) ---

internal val SwissTerracottaDark = tokens(
  dark = true,
  background = 0xFF121211,
  surface = 0xFF1E1D1B,
  surfaceHigh = 0xFF282623,
  surfaceElevated = 0xFF33302C,
  outline = 0xFF423E39,
  primary = 0xFFD47258,
  primaryBright = 0xFFE6917A,
  primaryContainer = 0xFF3B211A,
  secondary = 0xFFB89674,
  onBackground = 0xFFEAE6DF,
  onSurfaceVariant = 0xFF99948D,
  muted = 0xFF6E6A63,
  success = 0xFF7CA180,
  error = 0xFFD16862
)

internal val SwissTerracottaLight = tokens(
  dark = false,
  background = 0xFFF6F4F0,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFECE8E1,
  surfaceElevated = 0xFFE0DAD0,
  outline = 0xFFC8C0B4,
  primary = 0xFFA3432A,
  primaryBright = 0xFFC2583C,
  primaryContainer = 0xFFF7DFD8,
  secondary = 0xFF7D5F42,
  onBackground = 0xFF181715,
  onSurfaceVariant = 0xFF5C5750,
  muted = 0xFF8A847C,
  success = 0xFF3A6B44,
  error = 0xFFA83932
)

// --- Leica Monochrome (VIOLET) ---

internal val LeicaMonoDark = tokens(
  dark = true,
  background = 0xFF000000,
  surface = 0xFF141414,
  surfaceHigh = 0xFF1E1E1E,
  surfaceElevated = 0xFF292929,
  outline = 0xFF383838,
  primary = 0xFFF0F0EC,
  primaryBright = 0xFFFFFFFF,
  primaryContainer = 0xFF262624,
  secondary = 0xFFA3A39E,
  onBackground = 0xFFF4F4F2,
  onSurfaceVariant = 0xFF969691,
  muted = 0xFF666662,
  success = 0xFF8EA88E,
  error = 0xFFC97373
)

internal val LeicaMonoLight = tokens(
  dark = false,
  background = 0xFFF5F5F3,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFEAEAE6,
  surfaceElevated = 0xFFDDDDD8,
  outline = 0xFFC2C2BC,
  primary = 0xFF1F1F1D,
  primaryBright = 0xFF3B3B38,
  primaryContainer = 0xFFE0E0DC,
  secondary = 0xFF575752,
  onBackground = 0xFF111110,
  onSurfaceVariant = 0xFF555550,
  muted = 0xFF85857F,
  success = 0xFF39663D,
  error = 0xFF9C3B3B
)
