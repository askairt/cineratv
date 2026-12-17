package io.github.askairt.cineratv.data.settings

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.mutableStateOf
import io.github.askairt.cineratv.ui.theme.CineraPaletteId

/** How the app decides between the light and dark variant of a palette. */
enum class ThemeMode(val label: String) {
  SYSTEM("System"),
  LIGHT("Light"),
  DARK("Dark")
}

/**
 * Persisted appearance settings: theme mode and colour palette.
 *
 * Both values are Compose state as well as SharedPreferences entries. Screens
 * read [mode]/[palette] during composition, so toggling either repaints the
 * whole app immediately while the choice survives a restart.
 *
 * Dark stays the default on purpose: Cinera shipped dark-only, and a TV in a
 * dark room should not turn white just because the phone beside it is in light
 * mode. System/Light are one tap away in Settings > Appearance.
 */
object ThemePrefs {
  internal const val PREFS_NAME = "cinera_theme_prefs"
  internal const val KEY_MODE = "theme_mode"
  internal const val KEY_PALETTE = "theme_palette"

  private var appContext: Context? = null

  private val modeState = mutableStateOf(ThemeMode.DARK)
  private val paletteState = mutableStateOf(CineraPaletteId.MIDNIGHT)

  val mode: ThemeMode get() = modeState.value
  val palette: CineraPaletteId get() = paletteState.value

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
  }

  fun setMode(value: ThemeMode) {
    modeState.value = value
    prefs()?.edit()?.putString(KEY_MODE, value.name)?.apply()
  }

  fun setPalette(value: CineraPaletteId) {
    paletteState.value = value
    prefs()?.edit()?.putString(KEY_PALETTE, value.name)?.apply()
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

  /** Palette for the resolved mode, for callers that cannot use the composition locals. */
  fun tokens(context: Context? = appContext) = palette.tokens(isDark(context))

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}