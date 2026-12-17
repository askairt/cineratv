package io.github.askairt.cineratv.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The app's named colours.
 *
 * These were fixed constants when the app was dark-only. They are now getters
 * over [CineraActiveTokens], the palette published by [CineraTheme] for the
 * current palette and Light/Dark mode. Every existing call site keeps working,
 * and because the tokens are snapshot state, a palette or mode change recomposes
 * exactly the composables that drew with these names.
 */

// Base surfaces
val CinemaObsidian: Color get() = CineraActiveTokens.current.background
val CinemaSurface: Color get() = CineraActiveTokens.current.surface
val CinemaSurfaceHigh: Color get() = CineraActiveTokens.current.surfaceHigh
val CinemaSurfaceElevated: Color get() = CineraActiveTokens.current.surfaceElevated
val CinemaOutline: Color get() = CineraActiveTokens.current.outline

// Accents
val ProjectorAmber: Color get() = CineraActiveTokens.current.primary
val ProjectorAmberBright: Color get() = CineraActiveTokens.current.primaryBright
val ProjectorAmberContainer: Color get() = CineraActiveTokens.current.primaryContainer
val TerracottaAccent: Color get() = CineraActiveTokens.current.secondary

// Text
val AlabasterText: Color get() = CineraActiveTokens.current.onBackground
val PewterText: Color get() = CineraActiveTokens.current.onSurfaceVariant
val MutedSlateText: Color get() = CineraActiveTokens.current.muted

// Status
val StreamReadyEmerald: Color get() = CineraActiveTokens.current.success
val AlertCrimson: Color get() = CineraActiveTokens.current.error