package io.github.askairt.cineratv.data.trakt

import android.content.Context
import android.content.SharedPreferences
import io.github.askairt.cineratv.BuildConfig

/**
 * Persisted Trakt credentials and OAuth tokens.
 *
 * Trakt requires every app to use its own API keys, so the client id/secret can
 * be entered in Settings (or baked in at build time through the TRAKT_CLIENT_ID
 * / TRAKT_CLIENT_SECRET environment variables). Tokens live in private prefs
 * and are cleared on logout.
 */
object TraktPrefs {
  internal const val PREFS_NAME = "cinera_trakt_prefs"
  private const val KEY_CLIENT_ID = "client_id"
  private const val KEY_CLIENT_SECRET = "client_secret"
  private const val KEY_ACCESS_TOKEN = "access_token"
  private const val KEY_REFRESH_TOKEN = "refresh_token"
  private const val KEY_EXPIRES_AT = "expires_at_ms"

  private const val FRESH_WINDOW_MS = 5 * 60 * 1000L

  @Volatile private var appContext: Context? = null

  fun attach(context: Context) {
    appContext = context.applicationContext
  }

  private fun prefs(): SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun clientId(): String =
    prefs()?.getString(KEY_CLIENT_ID, null)?.takeIf { it.isNotBlank() }
      ?: BuildConfig.TRAKT_CLIENT_ID

  fun clientSecret(): String =
    prefs()?.getString(KEY_CLIENT_SECRET, null)?.takeIf { it.isNotBlank() }
      ?: BuildConfig.TRAKT_CLIENT_SECRET

  fun saveCredentials(clientId: String, clientSecret: String) {
    prefs()?.edit()
      ?.putString(KEY_CLIENT_ID, clientId.trim())
      ?.putString(KEY_CLIENT_SECRET, clientSecret.trim())
      ?.apply()
  }

  fun accessToken(): String = prefs()?.getString(KEY_ACCESS_TOKEN, "").orEmpty()

  fun refreshToken(): String = prefs()?.getString(KEY_REFRESH_TOKEN, "").orEmpty()

  fun accessExpiresAtMs(): Long = prefs()?.getLong(KEY_EXPIRES_AT, 0L) ?: 0L

  fun isLoggedIn(): Boolean = accessToken().isNotBlank() || refreshToken().isNotBlank()

  fun isAccessTokenFresh(nowMs: Long = System.currentTimeMillis()): Boolean =
    accessToken().isNotBlank() && accessExpiresAtMs() - nowMs > FRESH_WINDOW_MS

  fun saveTokens(tokens: TraktTokens, nowMs: Long = System.currentTimeMillis()) {
    prefs()?.edit()
      ?.putString(KEY_ACCESS_TOKEN, tokens.accessToken)
      ?.putString(KEY_REFRESH_TOKEN, tokens.refreshToken)
      ?.putLong(KEY_EXPIRES_AT, nowMs + tokens.expiresInSeconds * 1000L)
      ?.apply()
  }

  fun clearTokens() {
    prefs()?.edit()
      ?.remove(KEY_ACCESS_TOKEN)
      ?.remove(KEY_REFRESH_TOKEN)
      ?.remove(KEY_EXPIRES_AT)
      ?.apply()
  }
}
