package com.lagradost.cloudstream3.plugins

import android.content.Context
import android.util.Log
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.plugins.RepositoryManager.ONLINE_PLUGINS_FOLDER
import com.lagradost.cloudstream3.plugins.RepositoryManager.sanitize
import dalvik.system.PathClassLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

/**
 * Minimal but functional plugin loader, compatible with CloudStream `.cs3`
 * extensions (dex + manifest.json). Loaded plugins register their providers
 * into [com.lagradost.cloudstream3.APIHolder].
 */
object PluginManager {
    private const val TAG = "BitstreamPlugins"

    /** Last load failure (step + full stack trace), surfaced by the engine log. */
    @Volatile
    var lastError: String? = null

    val plugins: MutableMap<String, BasePlugin> = LinkedHashMap()

    private val pluginData: MutableMap<String, PluginData> = LinkedHashMap()

    /** Compatibility: extensions query the list of installed online plugins. */
    fun getPluginsOnline(): Array<PluginData> =
        synchronized(pluginData) { pluginData.values.toTypedArray() }

    fun getPluginsLocal(): Array<PluginData> = emptyArray()

    fun getPluginPath(context: Context, internalName: String, repositoryUrl: String): File {
        val folder = sanitize(repositoryUrl) + "." + repositoryUrl.hashCode()
        val file = sanitize(internalName) + "." + internalName.hashCode() + ".cs3"
        return File(File(context.filesDir, ONLINE_PLUGINS_FOLDER), "$folder/$file")
    }

    suspend fun install(
        context: Context,
        plugin: SitePlugin,
        repository: com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData,
        force: Boolean = false
    ): Boolean {
        if (plugin.url.isBlank()) return false
        val target = getPluginPath(context, plugin.internalName, repository.url)

        if (force && target.exists()) {
            // Update: drop the loaded copy and its file before writing the new dex,
            // so the classloader does not keep a mapped, now-stale file.
            unloadPlugin(target.absolutePath)
            runCatching { target.delete() }
        }
        if (!target.exists()) {
            val ok = download(plugin.url, target)
            if (!ok) return false
        }
        return loadPlugin(context, target, plugin.internalName, plugin.url)
    }

    /** Manifest internal name recorded for a loaded plugin path, if any. */
    fun internalNameFor(absolutePath: String): String? =
        synchronized(pluginData) { pluginData[absolutePath]?.internalName }

    /** Version from an installed plugin's manifest, or null when there is no file. */
    fun installedVersion(context: Context, internalName: String, repositoryUrl: String): Int? {
        val file = getPluginPath(context, internalName, repositoryUrl)
        if (!file.exists()) return null
        synchronized(pluginData) {
            pluginData[file.absolutePath]?.let { return it.version }
        }
        return runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("manifest.json")
                    ?: zip.entries().asSequence().firstOrNull { it.name.endsWith("manifest.json") }
                    ?: return@use null
                zip.getInputStream(entry).bufferedReader().use {
                    JSONObject(it.readText()).optInt("version", 0)
                }
            }
        }.getOrNull()
    }

    private suspend fun download(url: String, target: File): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                target.parentFile?.mkdirs()
                val bytes = fetchBytes(url)
                    ?: throw IllegalStateException("Empty body for $url")
                target.outputStream().use { it.write(bytes) }
                true
            }.getOrElse {
                lastError = "download failed: ${it.stackTraceToString()}"
                Log.e(TAG, "Download failed: $url", it)
                false
            }
        }

    /** Downloads bytes, preferring jsDelivr for raw GitHub URLs with a raw fallback. */
    private suspend fun fetchBytes(url: String): ByteArray? {
        val isRaw = url.contains("raw.githubusercontent.com")
        val primary = if (isRaw) RepositoryManager.convertRawGitUrl(url) else url
        runCatching {
            app.get(primary).okhttpResponse.body?.bytes()
        }.getOrNull()?.let { return it }
        if (primary != url) {
            runCatching {
                app.get(url).okhttpResponse.body?.bytes()
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun readManifest(file: File): String? {
        return runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("manifest.json")
                    ?: zip.entries().asSequence().firstOrNull { it.name.endsWith("manifest.json") }
                    ?: return@use null
                zip.getInputStream(entry).bufferedReader().use { it.readText() }
            }
        }.getOrNull()
    }

    suspend fun loadPlugin(
        context: Context,
        file: File,
        internalName: String,
        url: String?
    ): Boolean = withContext(Dispatchers.IO) {
        val path = file.absolutePath
        if (synchronized(plugins) { plugins.containsKey(path) }) return@withContext true
        if (!file.exists()) {
            lastError = "file not found: $path"
            return@withContext false
        }

        var step = "start"
        try {
            step = "read-manifest"
            val manifestText = readManifest(file)
            if (manifestText.isNullOrBlank()) {
                lastError = "manifest.json missing/unreadable in $path"
                return@withContext false
            }

            step = "parse-manifest"
            val json = JSONObject(manifestText)
            val className = json.optString("pluginClassName", "")
            if (className.isBlank()) {
                lastError = "no pluginClassName in manifest: $manifestText"
                return@withContext false
            }
            val version = json.optInt("version", 0)

            step = "set-readonly"
            // Android 14+ refuses to load dex from writable files.
            runCatching { file.setReadOnly() }

            step = "classloader"
            val loader = PathClassLoader(path, context.classLoader)

            step = "load-class ($className)"
            val pluginClass = loader.loadClass(className)

            step = "instantiate ($className)"
            val instance = pluginClass.getDeclaredConstructor().newInstance() as BasePlugin
            instance.filename = path

            synchronized(plugins) { plugins[path] = instance }
            synchronized(pluginData) {
                pluginData[path] = PluginData(
                    internalName = internalName,
                    url = url,
                    isOnline = true,
                    filePath = path,
                    version = version
                )
            }

            step = "plugin-load ($className)"
            if (instance is Plugin) instance.load(context) else instance.load()

            Log.i(TAG, "Loaded plugin '$internalName' from $path")
            lastError = null
            true
        } catch (t: Throwable) {
            synchronized(plugins) { plugins.remove(path) }
            synchronized(pluginData) { pluginData.remove(path) }
            lastError = "step=$step\n" + t.stackTraceToString()
            Log.e(TAG, "Failed to load plugin '$internalName' ($path)", t)
            false
        }
    }

    suspend fun loadAllInstalled(context: Context) {
        val root = File(context.filesDir, ONLINE_PLUGINS_FOLDER)
        if (!root.exists()) return
        root.walkTopDown()
            .filter { it.isFile && it.extension.equals("cs3", ignoreCase = true) }
            .forEach { file ->
                val already = synchronized(plugins) { plugins.containsKey(file.absolutePath) }
                if (!already) loadPlugin(context, file, internalNameOf(file), null)
            }
    }

    /**
     * Recovers a plugin's internal name for a file installed by an earlier
     * session. The manifest carries it; the file name only holds a sanitized
     * copy plus a hash suffix, which must never be used as the key or removal
     * prefs and the default-provider checks would disagree.
     */
    private fun internalNameOf(file: File): String {
        val fromManifest = runCatching {
            readManifest(file)?.let { JSONObject(it) }?.let { json ->
                json.optString("internalName").ifBlank { json.optString("name") }
            }?.takeIf { it.isNotBlank() }
        }.getOrNull()
        return fromManifest ?: file.nameWithoutExtension.substringBeforeLast('.')
    }

    /** Unloads a plugin and deletes its file. */
fun uninstallByPath(absolutePath: String) {
        unloadPlugin(absolutePath)
        runCatching { File(absolutePath).delete() }
    }

    fun unloadPlugin(absolutePath: String) {
        synchronized(pluginData) { pluginData.remove(absolutePath) }
        val plugin = synchronized(plugins) { plugins.remove(absolutePath) } ?: return
        runCatching { plugin.beforeUnload() }
        runCatching { unregisterPluginProviders(plugin.filename) }
    }

    /** Removes every provider/extractor registered by a plugin (by file path). */
    private fun unregisterPluginProviders(filename: String?) {
        if (filename == null) return
        runCatching {
            val holder = com.lagradost.cloudstream3.APIHolder
            // removePluginMapping rebuilds the cached name-to-index map. Filtering
            // `apis` directly used to leave it stale, so a later getApiFromNameNull
            // resolved the shifted index to the wrong provider.
            holder.apis.filter { it.sourcePlugin == filename }.forEach {
                holder.removePluginMapping(it)
            }
            val toRemove = holder.allProviders.filter { it.sourcePlugin == filename }
            holder.allProviders.removeAll(toRemove)
        }
    }
}