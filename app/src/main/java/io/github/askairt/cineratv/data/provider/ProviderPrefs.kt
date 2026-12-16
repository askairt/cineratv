package io.github.askairt.cineratv.data.provider

import android.content.Context

/**
 * Which providers the user disabled.
 *
 * Keyed by the provider's display name (`MainAPI.name`), which is what the
 * Sources screen shows and what the registry exposes at runtime. The plugin's
 * `internalName` is only known before install, so it cannot be the key without
 * mapping that also has to survive a restart.
 */
object ProviderPrefs {
  private const val PREFS = "cinera_providers"
  private const val KEY_DISABLED = "disabled_providers"

  private var appContext: Context? = null

  fun attach(context: Context) {
    appContext = context.applicationContext
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  fun disabledNames(): Set<String> =
    prefs()?.getStringSet(KEY_DISABLED, emptySet())?.toSet() ?: emptySet()

  fun isEnabledByName(name: String): Boolean = name !in disabledNames()

  fun setEnabled(name: String, enabled: Boolean) {
    val store = prefs() ?: return
    val current = disabledNames().toMutableSet()
    if (enabled) current.remove(name) else current.add(name)
    store.edit().putStringSet(KEY_DISABLED, current).apply()
  }
}
