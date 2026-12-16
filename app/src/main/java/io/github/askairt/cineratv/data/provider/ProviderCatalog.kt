package io.github.askairt.cineratv.data.provider

import android.content.Context
import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.plugins.PluginManager
import com.lagradost.cloudstream3.plugins.RepositoryManager
import com.lagradost.cloudstream3.plugins.SitePlugin
import com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A provider row for the Sources screen. */
data class ProviderEntry(
  val internalName: String,
  val displayName: String,
  val language: String?,
  val repoName: String,
  val repoUrl: String,
  val installed: Boolean,
  /** Non-null only when the extension is present on disk. */
  val installedVersion: Int? = null,
  val availableVersion: Int = 0,
  val enabled: Boolean = true
) {
  val updateAvailable: Boolean
    get() = installed && installedVersion != null && availableVersion > installedVersion
}

/** A repository row for the Sources screen. */
data class ProviderRepo(
  val name: String,
  val url: String,
  val isBuiltIn: Boolean
)

/**
 * Reads what the extension repositories advertise. Nothing here decides what is
 * installed; that is [PluginManager]'s job. This only answers "what could I add".
 */
object ProviderCatalog {

  suspend fun repositories(): List<ProviderRepo> {
    val all = RepositoryManager.getRepositories()
    val builtIn = RepositoryManager.PREBUILT_REPOSITORIES.map { it.url }.toSet()
    return all.map { repo ->
      ProviderRepo(
        name = repo.name.ifBlank { repo.url },
        url = repo.url,
        isBuiltIn = repo.url in builtIn
      )
    }
  }

  suspend fun addRepository(context: Context, input: String): Result<ProviderRepo> =
    withContext(Dispatchers.IO) {
      runCatching {
        val (url, repo) = RepositoryManager.resolveRepository(input)
          ?: error("Not a CloudStream repository. Paste the repo.json or the GitHub link.")
        val data = RepositoryData(
          iconUrl = repo.iconUrl,
          name = repo.name.ifBlank { url },
          url = url,
          description = repo.description
        )
        RepositoryManager.addRepository(data)
        ProviderRepo(data.name, data.url, isBuiltIn = false)
      }
    }

  suspend fun removeRepository(url: String) = withContext(Dispatchers.IO) {
    if (url in RepositoryManager.PREBUILT_REPOSITORIES.map { it.url }) return@withContext
    RepositoryManager.removeRepository(url)
  }

  /**
   * The full provider list across every repository. Network-bound and slow, so
   * callers show a spinner; a repo that fails is skipped rather than fatal.
   */
  suspend fun availableProviders(context: Context): List<ProviderEntry> =
    withContext(Dispatchers.IO) {
      CloudStreamHost.boot(context)
      val installedNames = PluginManager.getPluginsOnline().map { it.internalName }.toSet()
      val disabledNames = ProviderPrefs.disabledNames()
      val out = mutableListOf<ProviderEntry>()

      for (repo in RepositoryManager.getRepositories()) {
        val plugins: List<Pair<RepositoryData, SitePlugin>> =
          runCatching { RepositoryManager.getRepoPlugins(repo) }.getOrDefault(emptyList())
        for ((data, plugin) in plugins) {
          if (plugin.url.isBlank()) continue
          val isInstalled = plugin.internalName in installedNames
          out.add(
            ProviderEntry(
              internalName = plugin.internalName,
              displayName = plugin.name.ifBlank { plugin.internalName },
              language = plugin.language,
              repoName = data.name.ifBlank { data.url },
              repoUrl = data.url,
              installed = isInstalled,
              installedVersion = if (isInstalled) {
                PluginManager.installedVersion(context, plugin.internalName, data.url)
              } else {
                null
              },
              availableVersion = plugin.version,
              enabled = plugin.name !in disabledNames
            )
          )
        }
      }
      out.distinctBy { it.internalName }
    }

  /**
   * Downloads and loads one provider. Returns the number of providers the plugin
   * registered, which is what tells the UI the install actually worked rather
   * than merely writing a file.
   */
  suspend fun install(context: Context, entry: ProviderEntry): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        CloudStreamHost.boot(context)
        val repo = RepositoryManager.getRepositories().firstOrNull { it.url == entry.repoUrl }
          ?: error("Repository ${entry.repoName} is no longer configured")
        val plugin = SitePlugin(
          url = pluginUrlFor(context, repo, entry) ?: error("Provider not found in repository"),
          name = entry.displayName,
          internalName = entry.internalName,
          language = entry.language,
          version = entry.availableVersion
        )
        val before = APIHolder.allProviders.size
        val ok = PluginManager.install(context, plugin, repo, force = true)
        if (!ok) error(PluginManager.lastError ?: "Extension failed to load")
        APIHolder.allProviders.size - before
      }
    }

  private suspend fun pluginUrlFor(
    context: Context,
    repo: RepositoryData,
    entry: ProviderEntry
  ): String? = RepositoryManager.getRepoPlugins(repo)
    .firstOrNull { it.second.internalName == entry.internalName }
    ?.second
    ?.url

  /** Unloads a provider and deletes its file. */
  suspend fun uninstall(context: Context, entry: ProviderEntry) =
    withContext(Dispatchers.IO) {
      val file = PluginManager.getPluginPath(context, entry.internalName, entry.repoUrl)
      PluginManager.uninstallByPath(file.absolutePath)
      APIHolder.allProviders
        .filter { it.sourcePlugin == file.absolutePath }
        .forEach { APIHolder.allProviders.remove(it) }
    }

  fun setEnabled(name: String, enabled: Boolean) {
    ProviderPrefs.setEnabled(name, enabled)
  }
}
