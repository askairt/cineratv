package io.github.askairt.cineratv.data.settings

import android.content.Context
import io.github.askairt.cineratv.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SimklSettings(
  val clientId: String = BuildConfig.SIMKL_CLIENT_ID,
  val accessToken: String = "",
  val refreshToken: String = "",
  val accountName: String = "",
  val autoSyncEnabled: Boolean = true,
  val lastSyncedAtMs: Long = 0L,
  val lastSyncSummary: String = ""
) {
  /** Connected only when both halves of a Simkl API session are present. */
  val isConnected: Boolean get() = clientId.isNotBlank() && accessToken.isNotBlank()
}

/**
 * Persisted Simkl link state. Mirrors [OnboardingPrefs] / [PlayerPrefs]:
 * attached once from [io.github.askairt.cineratv.di.AppContainer] and exposed
 * as a [StateFlow] so Settings repaints the moment the PIN flow completes.
 *
 * Tokens are stored in app-private SharedPreferences and are never logged.
 * The client_id is user-supplied (or an optional build-time BuildConfig
 * default); no client_secret is stored because the device/PIN flow does not
 * use one.
 */
object SimklPrefs {
  internal const val PREFS_NAME = "cinera_simkl_prefs"
  internal const val KEY_CLIENT_ID = "simkl_client_id"
  internal const val KEY_ACCESS_TOKEN = "simkl_access_token"
  internal const val KEY_REFRESH_TOKEN = "simkl_refresh_token"
  internal const val KEY_ACCOUNT_NAME = "simkl_account_name"
  internal const val KEY_AUTO_SYNC = "simkl_auto_sync"
  internal const val KEY_LAST_SYNC_AT = "simkl_last_sync_at"
  internal const val KEY_LAST_SYNC_SUMMARY = "simkl_last_sync_summary"

  private var appContext: Context? = null
  private val _settings = MutableStateFlow(SimklSettings())
  val settings: StateFlow<SimklSettings> = _settings.asStateFlow()

  fun attach(context: Context) {
    appContext = context.applicationContext
    val store = prefs() ?: return
    val storedClientId = store.getString(KEY_CLIENT_ID, null)
    _settings.value = SimklSettings(
      clientId = if (storedClientId != null) storedClientId else BuildConfig.SIMKL_CLIENT_ID,
      accessToken = store.getString(KEY_ACCESS_TOKEN, null).orEmpty(),
      refreshToken = store.getString(KEY_REFRESH_TOKEN, null).orEmpty(),
      accountName = store.getString(KEY_ACCOUNT_NAME, null).orEmpty(),
      autoSyncEnabled = store.getBoolean(KEY_AUTO_SYNC, true),
      lastSyncedAtMs = store.getLong(KEY_LAST_SYNC_AT, 0L),
      lastSyncSummary = store.getString(KEY_LAST_SYNC_SUMMARY, null).orEmpty()
    )
  }

  fun setClientId(id: String) {
    val clean = id.trim()
    update { it.copy(clientId = clean) }
  }

  fun saveAuth(
    accessToken: String,
    refreshToken: String,
    accountName: String
  ) {
    update {
      it.copy(
        accessToken = accessToken.trim(),
        refreshToken = refreshToken.trim(),
        accountName = accountName.trim()
      )
    }
  }

  fun setAutoSync(enabled: Boolean) {
    update { it.copy(autoSyncEnabled = enabled) }
  }

  fun recordSync(summary: String) {
    update {
      it.copy(
        lastSyncedAtMs = System.currentTimeMillis(),
        lastSyncSummary = summary
      )
    }
  }

  /** Clears the session but keeps the pasted client_id and auto-sync preference. */
  fun disconnect() {
    update {
      it.copy(
        accessToken = "",
        refreshToken = "",
        accountName = "",
        lastSyncedAtMs = 0L,
        lastSyncSummary = ""
      )
    }
  }

  private fun update(transform: (SimklSettings) -> SimklSettings) {
    val next = transform(_settings.value)
    _settings.value = next
    prefs()?.edit()
      ?.putString(KEY_CLIENT_ID, next.clientId)
      ?.putString(KEY_ACCESS_TOKEN, next.accessToken)
      ?.putString(KEY_REFRESH_TOKEN, next.refreshToken)
      ?.putString(KEY_ACCOUNT_NAME, next.accountName)
      ?.putBoolean(KEY_AUTO_SYNC, next.autoSyncEnabled)
      ?.putLong(KEY_LAST_SYNC_AT, next.lastSyncedAtMs)
      ?.putString(KEY_LAST_SYNC_SUMMARY, next.lastSyncSummary)
      ?.apply()
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
