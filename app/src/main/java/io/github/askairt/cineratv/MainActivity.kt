package io.github.askairt.cineratv

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import io.github.askairt.cineratv.data.provider.BundledExtensions
import io.github.askairt.cineratv.data.settings.ThemePrefs
import io.github.askairt.cineratv.di.AppContainer
import io.github.askairt.cineratv.ui.CineraApp
import io.github.askairt.cineratv.ui.components.PipMode
import io.github.askairt.cineratv.ui.theme.CineraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private lateinit var appContainer: AppContainer
  private var pendingMagnetUri by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    PipMode.isActive = isInPictureInPictureMode
    appContainer = AppContainer(applicationContext)
    extractMagnetIntent(intent)
    seedDefaultPluginsIfNeeded()

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )

    setContent {
      val dark = ThemePrefs.isDark(LocalContext.current)
      CineraTheme(darkTheme = dark) {
        // System bars and the window backdrop follow the mode, so a light theme
        // does not keep black bars or flash a dark launch background.
        LaunchedEffect(dark) {
          enableEdgeToEdge(
            statusBarStyle = if (dark) {
              SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
              SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
            navigationBarStyle = if (dark) {
              SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
              SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
          )
          val backdrop = ThemePrefs.tokens(applicationContext).background.toArgb()
          window.decorView.setBackgroundColor(backdrop)
        }
        CineraApp(
          container = appContainer,
          incomingMagnetUri = pendingMagnetUri,
          onIncomingMagnetConsumed = { pendingMagnetUri = null }
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractMagnetIntent(intent)
  }

  override fun onPictureInPictureModeChanged(
    isInPictureInPictureMode: Boolean,
    newConfig: Configuration
  ) {
    super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
    PipMode.isActive = isInPictureInPictureMode
  }

  private fun seedDefaultPluginsIfNeeded() {
    val prefs = getSharedPreferences("cinera_prefs", MODE_PRIVATE)

    // Torrentio used to be installed automatically on first launch. It is now a
    // catalogue entry the user installs deliberately, so remove the copy this app
    // seeded earlier (and only that copy, which the old flag identifies).
    val legacySeedKey = "seeded_torrentio_id_jp_1080p"
    val unseededKey = "torrentio_unseeded_v1"
    if (prefs.getBoolean(legacySeedKey, false) && !prefs.getBoolean(unseededKey, false)) {
      lifecycleScope.launch(Dispatchers.IO) {
        runCatching {
          appContainer.repository.removeAddon("com.stremio.torrentio.addon")
          prefs.edit().putBoolean(unseededKey, true).apply()
        }
      }
    }

    // Extension sources load from disk on every launch: it is local work, and the
    // stream picker must not depend on the Sources screen having been opened.
    lifecycleScope.launch(Dispatchers.IO) {
      runCatching { BundledExtensions.installAndLoad(applicationContext) }
    }
  }

  private fun extractMagnetIntent(intent: Intent?) {
    val data = intent?.dataString
    if (!data.isNullOrBlank() && data.startsWith("magnet:", ignoreCase = true)) {
      pendingMagnetUri = data
    }
  }

  override fun onDestroy() {
    if (isFinishing && ::appContainer.isInitialized) {
      appContainer.torrentEngine.shutdown()
    }
    super.onDestroy()
  }
}
