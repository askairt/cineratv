package io.github.askairt.cineratv.data.provider

import android.content.Context
import com.lagradost.api.setContext
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.CloudStreamApp
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.plugins.RepositoryManager
import io.github.askairt.cineratv.data.network.TlsSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Boots everything a `.cs3` extension needs before it can run:
 * an application context reachable from `com.lagradost.api.getContext()`, the
 * preference shim, the repository store, and the already-downloaded plugins.
 *
 * Extensions resolve that context lazily, so this must run once at startup and
 * never be skipped, or every WebView-based extractor fails with a null context.
 */
object CloudStreamHost {

  @Volatile
  private var booted = false

  @Volatile
  private var lastError: String? = null

  fun boot(context: Context) {
    if (booted) return
    synchronized(this) {
      if (booted) return
      val app = context.applicationContext
      runCatching {
        CloudStreamApp.init(app)
        setContext(app)
        RepositoryManager.init(app)
      }.onFailure { lastError = it.stackTraceToString() }
      // Extensions share CloudStream's global NiceHttp clients. Rebuild them
      // with the extended trust store so Let's Encrypt hosts resolve on
      // Android 6/7.0, where the platform CA store predates ISRG Root X1.
      runCatching {
        com.lagradost.cloudstream3.app.baseClient = TlsSupport.applyTo(
          com.lagradost.cloudstream3.app.baseClient.newBuilder()
        ).build()
        com.lagradost.cloudstream3.insecureApp.baseClient = TlsSupport.applyTo(
          com.lagradost.cloudstream3.insecureApp.baseClient.newBuilder()
        ).build()
      }.onFailure { lastError = it.stackTraceToString() }
      booted = true
    }
  }

  /** Loads every plugin already on disk. Cheap: no network, no repo sync. */
  suspend fun loadInstalled(context: Context) {
    boot(context)
    withContext(Dispatchers.IO) {
      runCatching { PluginManager.loadAllInstalled(context) }
        .onFailure { lastError = it.stackTraceToString() }
    }
  }

  /** Load failure from the last install/load attempt, for the providers screen. */
  fun lastFailure(): String? = PluginManager.lastError ?: lastError

  fun loadedProviderCount(): Int = APIHolder.allProviders.size

  fun installedPluginCount(): Int = PluginManager.getPluginsOnline().size
}
