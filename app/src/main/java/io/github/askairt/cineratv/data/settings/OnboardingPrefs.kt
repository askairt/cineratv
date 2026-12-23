package io.github.askairt.cineratv.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * One boolean: has the user seen (or deliberately skipped) the first-run setup
 * wizard? Mirrors [ThemePrefs] / [PlayerPrefs] so it can be attached in
 * [io.github.askairt.cineratv.di.AppContainer] before the first composition and
 * read as state from the navigation gate.
 *
 * Existing installs with at least one addon are marked completed automatically
 * by the launch gate, so upgrading users never get sent back through setup.
 */
object OnboardingPrefs {
  internal const val PREFS_NAME = "cinera_onboarding_prefs"
  internal const val KEY_COMPLETED = "onboarding_completed_v1"

  private var appContext: Context? = null
  private val _isCompleted = MutableStateFlow(false)
  val isCompleted: StateFlow<Boolean> = _isCompleted.asStateFlow()

  fun attach(context: Context) {
    appContext = context.applicationContext
    val store = prefs() ?: return
    _isCompleted.value = store.getBoolean(KEY_COMPLETED, false)
  }

  fun markCompleted() {
    _isCompleted.value = true
    prefs()?.edit()?.putBoolean(KEY_COMPLETED, true)?.apply()
  }

  fun reset() {
    _isCompleted.value = false
    prefs()?.edit()?.putBoolean(KEY_COMPLETED, false)?.apply()
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
