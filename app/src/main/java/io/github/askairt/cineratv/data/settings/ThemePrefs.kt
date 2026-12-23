package io.github.askairt.cineratv.data.settings

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.mutableStateOf
import io.github.askairt.cineratv.ui.theme.CineraPaletteId
import io.github.askairt.cineratv.ui.theme.CineraTokens
import io.github.askairt.cineratv.ui.theme.dynamicTokens

/** How the app decides between the light and dark variant of a palette. */
enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark")
}

/**
 * Persisted appearance settings: theme mode, colour palette and the optional
 * Material You (dynamic colour) override.
 *
 * All values are Compose state as well as SharedPreferences entries. Screens
 * read [mode]/[palette]/[dynamicColor] during composition, so toggling any of
 * them repaints the whole app immediately while the choice survives a restart.
 *
 * Dark stays the default on purpose: Cinera shipped dark-only, and a TV in a
 * dark room should not turn white just because the phone beside it is in light
 * mode. System/Light are one tap away in Settings > Appearance.
 *
 * Dynamic colour needs Android 12 (API 31); on older releases the toggle is
 * ignored and the curated palette is drawn instead.
 */
object ThemePrefs {
  internal const val PREFS_NAME = "cinera_theme_prefs"
  internal const val KEY_MODE = "theme_mode"
  internal const val KEY_PALETTE = "theme_palette"
  internal const val KEY_DYNAMIC_COLOR = "dynamic_color"

  private var appContext: Context? = null

  private val modeState = mutableStateOf(ThemeMode.DARK)
  private val paletteState = mutableStateOf(CineraPaletteId.MIDNIGHT)
  private val dynamicState = mutableStateOf(false)

  val mode: ThemeMode get() = modeState.value
  val palette: CineraPaletteId get() = paletteState.value
  val dynamicColor: Boolean get() = dynamicState.value

  /** True on Android 12+ where wallpaper-based Material You colours exist. */
  val isDynamicColorSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

  /** Dynamic colour is only actually in effect when enabled on a supported OS. */
  val isDynamicColorActive: Boolean
    get() = dynamicColor && isDynamicColorSupported

  fun attach(context: Context) {
    appContext = context.applicationContext
    val store = prefs() ?: return
    // Unknown names (downgrade, edited prefs) fall back instead of crashing.
    modeState.value = ThemeMode.entries
      .firstOrNull { it.name == store.getString(KEY_MODE, null) }
      ?: ThemeMode.DARK
    paletteState.value = CineraPaletteId.entries
      .firstOrNull { it.name == store.getString(KEY_PALETTE, null) }
      ?: CineraPaletteId.MIDNIGHT
    dynamicState.value = store.getBoolean(KEY_DYNAMIC_COLOR, false)
  }

  fun setMode(value: ThemeMode) {
    modeState.value = value
    prefs()?.edit()?.putString(KEY_MODE, value.name)?.apply()
  }

  fun setPalette(value: CineraPaletteId) {
    paletteState.value = value
    prefs()?.edit()?.putString(KEY_PALETTE, value.name)?.apply()
  }

  fun setDynamicColor(enabled: Boolean) {
    dynamicState.value = enabled
    prefs()?.edit()?.putBoolean(KEY_DYNAMIC_COLOR, enabled)?.apply()
  }

  /** True when the dark variant should be drawn, resolving [ThemeMode.SYSTEM] from the device. */
  fun isDark(context: Context? = appContext): Boolean = when (mode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> {
      val ctx = context ?: return true
      (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    }
  }

  /**
   * Palette for the resolved mode, for callers that cannot use the composition
   * locals. Honours Material You when enabled on Android 12+.
   */
  fun tokens(context: Context? = appContext): CineraTokens {
    val dark = isDark(context)
    val ctx = context ?: appContext
    if (dynamicColor && ctx != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val scheme = if (dark) {
        dynamicDarkColorScheme(ctx)
      } else {
        dynamicLightColorScheme(ctx)
      }
      return dynamicTokens(dark, scheme)
    }
    return palette.tokens(dark)
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
