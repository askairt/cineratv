package io.github.askairt.cineratv.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

/**
 * Curated colour palettes, each with a complete Dark and Light variant.
 *
 * The app was written against a set of named colours (`ProjectorAmber`,
 * `CinemaObsidian`, ...). Those names still exist (see `Color.kt`) but now read
 * from [CineraActiveTokens], the palette for the mode currently on screen, so a
 * palette change repaints every screen without editing every call site.
 *
 * A variant pins **every** Material 3 role: unset roles fall back to Material's
 * baseline (purple) palette, which would leak a foreign tint into cards, menus
 * and text fields.
 */
enum class CineraPaletteId(val label: String, val description: String) {
  MIDNIGHT("Midnight", "Obsidian & projector amber, the original Cinera look"),
  CRIMSON("Crimson", "Deep rose black with a crimson accent"),
  OCEAN("Ocean", "Harbour blue with a bright cyan accent"),
  EMERALD("Emerald", "Forest black with a fresh green accent"),
  AMBER("Amber", "Warm gold light, easy on the eyes at night"),
  VIOLET("Violet", "Plum black with a soft violet accent");

  fun tokens(dark: Boolean): CineraTokens = when (this) {
    MIDNIGHT -> if (dark) MidnightDark else MidnightLight
    CRIMSON -> if (dark) CrimsonDark else CrimsonLight
    OCEAN -> if (dark) OceanDark else OceanLight
    EMERALD -> if (dark) EmeraldDark else EmeraldLight
    AMBER -> if (dark) AmberDark else AmberLight
    VIOLET -> if (dark) VioletDark else VioletLight
  }

  /** Swatches for the settings picker: accent, secondary, success, then the base. */
  fun preview(dark: Boolean): List<Color> = tokens(dark).let {
    listOf(it.primary, it.secondary, it.success, it.background)
  }
}

/**
 * The subset of roles the app names directly, plus the mode it was built for.
 *
 * Keeping this separate from [ColorScheme] lets the legacy named colours stay
 * plain `Color` getters: no composable-only API, so they still work inside
 * `remember` blocks, default arguments and draw lambdas.
 */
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
    // Dark palettes pair a bright accent with dark ink; light palettes pair a
    // deep accent with white, because a pastel accent on white is unreadable.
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

/**
 * The palette the current composition was built with.
 *
 * Readers go through [Color.kt]'s named colours. [prepare] runs inside
 * [CineraTheme]'s body, before any child composes, so the very first frame of a
 * theme switch already draws with the new palette. [publish] then bumps an
 * observable revision from a side effect, which invalidates the composables that
 * read a named colour but were skipped by normal recomposition (a palette change
 * does not change their parameters, only the global tokens).
 *
 * Keeping the two steps apart avoids writing snapshot state during composition
 * while still getting a correct first frame.
 */
internal object CineraActiveTokens {
  @Volatile private var latest: CineraTokens = MidnightDark
  private var published: CineraTokens = MidnightDark
  private val revision = mutableStateOf(0)

  val current: CineraTokens
    get() {
      // Reading the revision subscribes this composition to palette changes.
      revision.value
      return latest
    }

  /** Sets the tokens for the frame being composed. Does not notify. */
  fun prepare(tokens: CineraTokens) {
    latest = tokens
  }

  /** Notifies previous readers when the palette actually changed. */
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

// --- Midnight (the original dark look) ---

internal val MidnightDark = tokens(
  dark = true,
  background = 0xFF0D0E12,
  surface = 0xFF161820,
  surfaceHigh = 0xFF1E212B,
  surfaceElevated = 0xFF262A36,
  outline = 0xFF323747,
  primary = 0xFFF5A623,
  primaryBright = 0xFFFFC14D,
  primaryContainer = 0xFF3A2910,
  secondary = 0xFFE07A38,
  onBackground = 0xFFF5F3EE,
  onSurfaceVariant = 0xFF9CA0AD,
  muted = 0xFF6B7080,
  success = 0xFF34D399,
  error = 0xFFEF4444
)

internal val MidnightLight = tokens(
  dark = false,
  background = 0xFFF7F5F0,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFF0EDE6,
  surfaceElevated = 0xFFE4E0D7,
  outline = 0xFFC9C3B8,
  primary = 0xFFB26A00,
  primaryBright = 0xFFD98A12,
  primaryContainer = 0xFFFFE7BF,
  secondary = 0xFFC05621,
  onBackground = 0xFF1A1B20,
  onSurfaceVariant = 0xFF5B5F6B,
  muted = 0xFF8A8E99,
  success = 0xFF0F9D63,
  error = 0xFFC62828
)

// --- Crimson ---

private val CrimsonDark = tokens(
  dark = true,
  background = 0xFF120D0F,
  surface = 0xFF1B1215,
  surfaceHigh = 0xFF241619,
  surfaceElevated = 0xFF2E1C21,
  outline = 0xFF3D262C,
  primary = 0xFFF0526A,
  primaryBright = 0xFFFF8A9B,
  primaryContainer = 0xFF3F131C,
  secondary = 0xFFE05A7A,
  onBackground = 0xFFF6EFEF,
  onSurfaceVariant = 0xFFB09AA0,
  muted = 0xFF7B6369,
  success = 0xFF34D399,
  error = 0xFFFF6B6B
)

private val CrimsonLight = tokens(
  dark = false,
  background = 0xFFFBF5F5,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFF5E8E9,
  surfaceElevated = 0xFFECD9DB,
  outline = 0xFFD6BEC1,
  primary = 0xFFC2185B,
  primaryBright = 0xFFE91E63,
  primaryContainer = 0xFFFFD9E1,
  secondary = 0xFFA31545,
  onBackground = 0xFF1F1114,
  onSurfaceVariant = 0xFF6E5257,
  muted = 0xFF96777C,
  success = 0xFF12805C,
  error = 0xFFB3261E
)

// --- Ocean ---

private val OceanDark = tokens(
  dark = true,
  background = 0xFF071016,
  surface = 0xFF0E1B24,
  surfaceHigh = 0xFF142532,
  surfaceElevated = 0xFF1B3141,
  outline = 0xFF274457,
  primary = 0xFF38BDF8,
  primaryBright = 0xFF7DD3FC,
  primaryContainer = 0xFF0C3348,
  secondary = 0xFF22D3EE,
  onBackground = 0xFFEAF4FA,
  onSurfaceVariant = 0xFF93A9B8,
  muted = 0xFF647C8C,
  success = 0xFF34D399,
  error = 0xFFF87171
)

private val OceanLight = tokens(
  dark = false,
  background = 0xFFF2F8FB,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFE6F1F7,
  surfaceElevated = 0xFFD7E7F1,
  outline = 0xFFB7CCD9,
  primary = 0xFF0277BD,
  primaryBright = 0xFF039BE5,
  primaryContainer = 0xFFCFE9F8,
  secondary = 0xFF00838F,
  onBackground = 0xFF0B1A22,
  onSurfaceVariant = 0xFF4A6473,
  muted = 0xFF7A93A1,
  success = 0xFF00796B,
  error = 0xFFC62828
)

// --- Emerald ---

private val EmeraldDark = tokens(
  dark = true,
  background = 0xFF081210,
  surface = 0xFF0F1D19,
  surfaceHigh = 0xFF162821,
  surfaceElevated = 0xFF1E342B,
  outline = 0xFF2A4A3D,
  primary = 0xFF34D399,
  primaryBright = 0xFF6EE7B7,
  primaryContainer = 0xFF0E3B2C,
  secondary = 0xFF10B981,
  onBackground = 0xFFECF7F1,
  onSurfaceVariant = 0xFF92AB9F,
  muted = 0xFF668073,
  success = 0xFF34D399,
  error = 0xFFF87171
)

private val EmeraldLight = tokens(
  dark = false,
  background = 0xFFF3FAF6,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFE6F4EC,
  surfaceElevated = 0xFFD6EADD,
  outline = 0xFFB5D2C1,
  primary = 0xFF047857,
  primaryBright = 0xFF059669,
  primaryContainer = 0xFFC6F0DC,
  secondary = 0xFF0F766E,
  onBackground = 0xFF0A1B14,
  onSurfaceVariant = 0xFF4C6658,
  muted = 0xFF7C9688,
  success = 0xFF047857,
  error = 0xFFB3261E
)

// --- Amber / Gold ---

private val AmberDark = tokens(
  dark = true,
  background = 0xFF121009,
  surface = 0xFF1C1810,
  surfaceHigh = 0xFF262017,
  surfaceElevated = 0xFF32291C,
  outline = 0xFF4A3D28,
  primary = 0xFFFBBF24,
  primaryBright = 0xFFFDE68A,
  primaryContainer = 0xFF4A3510,
  secondary = 0xFFD97706,
  onBackground = 0xFFFAF5E7,
  onSurfaceVariant = 0xFFB3A588,
  muted = 0xFF857A63,
  success = 0xFF34D399,
  error = 0xFFF87171
)

private val AmberLight = tokens(
  dark = false,
  background = 0xFFFBF7EA,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFF6EFD9,
  surfaceElevated = 0xFFEEE3C4,
  outline = 0xFFD6C79E,
  primary = 0xFFA16207,
  primaryBright = 0xFFCA8A04,
  primaryContainer = 0xFFFCE9B0,
  secondary = 0xFFB45309,
  onBackground = 0xFF201B0E,
  onSurfaceVariant = 0xFF675C41,
  muted = 0xFF95886A,
  success = 0xFF15803D,
  error = 0xFFB3261E
)

// --- Violet ---

private val VioletDark = tokens(
  dark = true,
  background = 0xFF0E0B16,
  surface = 0xFF17121F,
  surfaceHigh = 0xFF20182B,
  surfaceElevated = 0xFF2A2038,
  outline = 0xFF3C2F50,
  primary = 0xFFA78BFA,
  primaryBright = 0xFFC4B5FD,
  primaryContainer = 0xFF2E1F4A,
  secondary = 0xFF8B5CF6,
  onBackground = 0xFFF3EFFA,
  onSurfaceVariant = 0xFFA79BB8,
  muted = 0xFF7A6E8B,
  success = 0xFF34D399,
  error = 0xFFF87171
)

private val VioletLight = tokens(
  dark = false,
  background = 0xFFF8F5FC,
  surface = 0xFFFFFFFF,
  surfaceHigh = 0xFFEFE9F8,
  surfaceElevated = 0xFFE2D9F1,
  outline = 0xFFC7BADE,
  primary = 0xFF6D28D9,
  primaryBright = 0xFF7C3AED,
  primaryContainer = 0xFFE9DDFF,
  secondary = 0xFF9333EA,
  onBackground = 0xFF17111F,
  onSurfaceVariant = 0xFF5C526B,
  muted = 0xFF8B7F9C,
  success = 0xFF047857,
  error = 0xFFB3261E
)