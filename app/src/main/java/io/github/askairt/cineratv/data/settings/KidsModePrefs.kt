package io.github.askairt.cineratv.data.settings

import android.content.Context
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class KidsModeSettings(
  val enabled: Boolean = false,
  val hasPin: Boolean = false,
  val startInKidsMode: Boolean = false
)

/**
 * Parental lock. When enabled, Discover and search are restricted to
 * Family/Animation, provider browsing is hidden, and Home shows only the Kids
 * shelf. Turning it off requires the 4-digit PIN.
 */
object KidsModePrefs {
  internal const val PREFS_NAME = "cinera_kids_mode"
  const val PIN_LENGTH = 4
  private const val KEY_ENABLED = "enabled"
  private const val KEY_PIN_HASH = "pin_hash"
  private const val KEY_START = "start_in_kids_mode"
  private const val SALT = "cineratv-kids:"

  private var appContext: Context? = null
  private val _settings = MutableStateFlow(KidsModeSettings())
  val settings: StateFlow<KidsModeSettings> = _settings.asStateFlow()

  val isEnabled: Boolean get() = _settings.value.enabled
  val hasPin: Boolean get() = _settings.value.hasPin

  fun attach(context: Context) {
    appContext = context.applicationContext
    val store = prefs() ?: return
    val pinHash = store.getString(KEY_PIN_HASH, null)
    val hasPin = !pinHash.isNullOrBlank()
    _settings.value = KidsModeSettings(
      enabled = hasPin && store.getBoolean(KEY_ENABLED, false),
      hasPin = hasPin,
      startInKidsMode = store.getBoolean(KEY_START, false)
    )
  }

  /** Stores a new 4-digit PIN. Returns false when it is not exactly 4 digits. */
  fun setPin(pin: String): Boolean {
    val clean = pin.filter { it.isDigit() }
    if (clean.length != PIN_LENGTH) return false
    store()?.edit()?.putString(KEY_PIN_HASH, hash(clean))?.apply()
    _settings.value = _settings.value.copy(hasPin = true)
    return true
  }

  fun verifyPin(pin: String): Boolean {
    val stored = store()?.getString(KEY_PIN_HASH, null) ?: return false
    return stored == hash(pin.filter { it.isDigit() })
  }

  fun setEnabled(enabled: Boolean): Boolean {
    if (enabled && !hasPin) return false
    store()?.edit()?.putBoolean(KEY_ENABLED, enabled)?.apply()
    _settings.value = _settings.value.copy(enabled = enabled)
    return true
  }

  fun setStartInKidsMode(value: Boolean): Boolean {
    if (value && !hasPin) return false
    store()?.edit()?.putBoolean(KEY_START, value)?.apply()
    _settings.value = _settings.value.copy(startInKidsMode = value)
    return true
  }

  private fun hash(pin: String): String =
    MessageDigest.getInstance("SHA-256")
      .digest((SALT + pin).toByteArray(Charsets.UTF_8))
      .joinToString("") { "%02x".format(it) }

  private fun prefs() =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private fun store() = prefs()
}
