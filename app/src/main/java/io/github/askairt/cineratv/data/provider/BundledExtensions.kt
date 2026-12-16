package io.github.askairt.cineratv.data.provider

import android.content.Context
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.plugins.RepositoryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Plants the bundled `.cs3` extensions in app-private storage so the app has
 * working sources on first launch instead of an empty Sources screen.
 *
 * The bundled artifact is MegaProvider, which registers community repositories
 * rather than media. Cinera deliberately ships no media providers: what gets
 * installed is the user's choice, made in the Sources screen.
 */
object BundledExtensions {

  private const val FOLDER = "Extensions"

  private data class Bundled(
    val internalName: String,
    val asset: String,
    val repoUrl: String
  )

  private val BUNDLED = listOf(
    Bundled(
      internalName = "MegaProvider",
      asset = "MegaProvider.cs3",
      repoUrl = RepositoryManager.PREBUILT_REPOSITORIES.first().url
    )
  )

  suspend fun installAndLoad(context: Context) = withContext(Dispatchers.IO) {
    CloudStreamHost.boot(context)
    for (bundled in BUNDLED) {
      runCatching {
        val target = pluginPath(context, bundled)
        if (!target.exists()) {
          target.parentFile?.mkdirs()
          context.assets.open("plugins/${bundled.asset}").use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
          }
        }
        PluginManager.loadPlugin(context, target, bundled.internalName, null)
      }
    }
    // Anything installed by an earlier session also loads here.
    CloudStreamHost.loadInstalled(context)
  }

  /**
   * Same path PluginManager derives, so a bundled copy and a later repo install
   * of the same plugin resolve to one file instead of two competing copies.
   */
  private fun pluginPath(context: Context, bundled: Bundled): File =
    PluginManager.getPluginPath(context, bundled.internalName, bundled.repoUrl)
}
