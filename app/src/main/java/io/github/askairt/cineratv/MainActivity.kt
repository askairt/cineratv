package io.github.askairt.cineratv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.github.askairt.cineratv.di.AppContainer
import io.github.askairt.cineratv.ui.CineraApp
import io.github.askairt.cineratv.ui.theme.CineraTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

  private lateinit var appContainer: AppContainer
  private var pendingMagnetUri by mutableStateOf<String?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    appContainer = AppContainer(applicationContext)
    extractMagnetIntent(intent)
    seedDefaultPluginsIfNeeded()

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )

    setContent {
      CineraTheme {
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

  private fun seedDefaultPluginsIfNeeded() {
    val prefs = getSharedPreferences("cinera_prefs", MODE_PRIVATE)
    val key = "seeded_torrentio_id_jp_1080p"
    if (!prefs.getBoolean(key, false)) {
      lifecycleScope.launch(Dispatchers.IO) {
        runCatching {
          appContainer.repository.seedDefaultTorrentioAddon()
          prefs.edit().putBoolean(key, true).apply()
        }
      }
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
