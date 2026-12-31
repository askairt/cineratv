package io.github.askairt.cineratv

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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
import io.github.askairt.cineratv.data.diagnostics.IssueReportBuilder
import io.github.askairt.cineratv.data.diagnostics.IssueReporter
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
    // If the last launch crashed, show the saved report instead of starting again.
    CrashReporter.pendingCrash(this)?.let { log ->
      showCrashScreen(log)
      return
    }
    // isInPictureInPictureMode() exists only on Android 8+. Calling it on an
    // older device throws NoSuchMethodError at startup.
    PipMode.isActive =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isInPictureInPictureMode
    appContainer = (application as CineraApplication).container
    extractMagnetIntent(intent)
    seedDefaultPluginsIfNeeded()

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    )

    setContent {
      val dark = ThemePrefs.isDark(LocalContext.current)
      val palette = ThemePrefs.palette
      val dynamicColor = ThemePrefs.dynamicColor
      CineraTheme(darkTheme = dark) {
        // System bars and the window backdrop follow the mode, so a light theme
        // does not keep black bars or flash a dark launch background.
        LaunchedEffect(dark, palette, dynamicColor) {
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

  /**
   * Shows the last crash as plain text so it can be read or photographed on a TV
   * box without adb. The button clears the report and restarts the app.
   */
  private fun showCrashScreen(log: String) {
    val pad = (20 * resources.displayMetrics.density).toInt()
    val title = TextView(this).apply {
      text = "Cinera TV ${BuildConfig.VERSION_NAME} crashed on the last launch"
      textSize = 20f
      setTextColor(Color.WHITE)
      setTypeface(typeface, Typeface.BOLD)
    }
    val body = TextView(this).apply {
      text = log
      textSize = 12f
      setTextColor(Color.rgb(220, 220, 220))
      typeface = Typeface.MONOSPACE
      setTextIsSelectable(true)
    }
    val scroll = ScrollView(this).apply {
      isFocusable = true
      addView(body)
    }
    val reportButton = Button(this).apply {
      text = "Report on GitHub"
      setOnClickListener {
        IssueReporter.copyToClipboard(this@MainActivity, log)
        IssueReporter.saveLogFile(this@MainActivity, log)
        val body = IssueReportBuilder.buildIssueBody(
          description = "App crashed on previous launch.",
          environment = IssueReporter.environmentSummary(),
          crashLog = log,
          recentLogs = null
        )
        val url = IssueReportBuilder.buildGitHubIssueUrl(
          title = "Crash report (v${BuildConfig.VERSION_NAME})",
          body = body
        )
        val opened = IssueReporter.openGitHubIssue(this@MainActivity, url)
        if (!opened) {
          Toast.makeText(
            this@MainActivity,
            "No browser app found. Crash log copied to clipboard.",
            Toast.LENGTH_LONG
          ).show()
        }
      }
    }
    val button = Button(this).apply {
      text = "Close and try again"
      setOnClickListener {
        CrashReporter.clearCrash(this@MainActivity)
        recreate()
      }
    }
    reportButton.setOnKeyListener { _, keyCode, event ->
      if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_UP) {
        scroll.requestFocus()
        true
      } else {
        false
      }
    }
    button.setOnKeyListener { _, keyCode, event ->
      if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_UP) {
        reportButton.requestFocus()
        true
      } else {
        false
      }
    }
    val root = LinearLayout(this).apply {
      orientation = LinearLayout.VERTICAL
      setBackgroundColor(Color.BLACK)
      setPadding(pad, pad, pad, pad)
      addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
      addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
      addView(reportButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
      addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    setContentView(root)
    button.requestFocus()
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
