package com.lagradost.cloudstream3.plugins

import android.content.Context
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.ui.settings.extensions.RepositoryData
import kotlinx.serialization.json.Json

/**
 * Repository registry. Provides the same surface CloudStream extensions expect:
 * [getRepositories], [addRepository] and [parseRepository].
 */
object RepositoryManager {
    const val ONLINE_PLUGINS_FOLDER = "Extensions"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private const val PREFS = "bitstream_repo_store"
    private const val KEY_REPOS = "repositories"

    private val GH_REGEX =
        Regex("^https://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/([^/]+)/(.*)$")

    private var context: Context? = null

    /** The repository that ships with the app. */
    val PREBUILT_REPOSITORIES: List<RepositoryData> = listOf(
        RepositoryData(
            iconUrl = null,
            name = "Mega repository",
            url = "https://raw.githubusercontent.com/self-similarity/MegaRepo/builds/repo.json",
            description = "Adds all community repositories automatically."
        )
    )

    fun init(ctx: Context) {
        context = ctx.applicationContext
    }

    /** Rewrites raw GitHub URLs through jsDelivr (works where raw is blocked). */
    fun convertRawGitUrl(url: String): String {        val match = GH_REGEX.find(url) ?: return url
        val (user, repo, branch, path) = match.destructured
        return "https://cdn.jsdelivr.net/gh/$user/$repo@$branch/$path"
    }

    /** Fetch text, preferring jsDelivr for raw GitHub URLs, with a raw fallback. */
    suspend fun getText(url: String): String? {
        val isRaw = url.contains("raw.githubusercontent.com")
        val primary = if (isRaw) convertRawGitUrl(url) else url
        fetchText(primary)?.let { return it }
        if (primary != url) fetchText(url)?.let { return it }
        return null
    }

    /**
     * A non-2xx response still has a body (a jsDelivr 404 is an HTML page), so the
     * body must not be treated as the manifest. Returning null here is what lets
     * [getText] fall back to the raw URL when the mirror does not have the file.
     */
    private suspend fun fetchText(url: String): String? = runCatching {
        val response = app.get(url)
        if (response.code in 200..299) response.text else null
    }.getOrNull()

    /**
     * Candidate raw `repo.json` URLs for pasted input (plain URL, GitHub repo link,
     * or GitHub blob/tree link). A bare repo link is ambiguous: `repo.json` can live
     * on `master`, `main` or `builds` (CloudStream's own repo uses `master`), so we
     * try the common branches in order.
     */
    private fun repoUrlCandidates(input: String): List<String> {
        val url = input.trim()
        if (url.isBlank()) return emptyList()

        Regex("^https?://github\\.com/([^/]+)/([^/]+)/blob/([^/]+)/(.+)$").find(url)?.let {
            val (u, r, b, p) = it.destructured
            return listOf("https://raw.githubusercontent.com/$u/$r/$b/$p")
        }
        if (url.contains("raw.githubusercontent.com") || !url.contains("github.com")) {
            return listOf(url)
        }
        Regex("^https?://github\\.com/([^/]+)/([^/?#]+)/tree/([^/]+)/?.*$").find(url)?.let {
            val (u, r, b) = it.destructured
            return listOf("https://raw.githubusercontent.com/$u/$r/$b/repo.json")
        }
        Regex("^https?://github\\.com/([^/]+)/([^/?#]+?)(?:\\.git)?/?$").find(url)?.let {
            val (u, r) = it.destructured
            return listOf(
                "https://raw.githubusercontent.com/$u/$r/master/repo.json",
                "https://raw.githubusercontent.com/$u/$r/main/repo.json",
                "https://raw.githubusercontent.com/$u/$r/builds/repo.json"
            )
        }
        return listOf(url)
    }

    /** First candidate for pasted input (backwards-compatible helper). */
    fun normalizeRepoUrl(input: String): String =
        repoUrlCandidates(input).firstOrNull() ?: input.trim()

    /**
     * Resolves pasted input to a working `(url, repository)` pair, trying each
     * candidate (and finally the repo's default branch) until one parses.
     */
    suspend fun resolveRepository(input: String): Pair<String, Repository>? {
        for (candidate in repoUrlCandidates(input)) {
            parseRepository(candidate)?.let { return candidate to it }
        }
        // Last resort for a bare repo link: ask GitHub for its default branch.
        val url = input.trim()
        Regex("^https?://github\\.com/([^/]+)/([^/?#]+?)(?:\\.git)?/?$").find(url)?.let { m ->
            val (u, r) = m.destructured
            val branch = runCatching {
                val body = app.get("https://api.github.com/repos/$u/$r").text
                Regex("\"default_branch\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
            }.getOrNull()
            if (!branch.isNullOrBlank()) {
                val candidate = "https://raw.githubusercontent.com/$u/$r/$branch/repo.json"
                parseRepository(candidate)?.let { return candidate to it }
            }
        }
        return null
    }

    private fun prefs() = context!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun readStored(): List<RepositoryData> {
        val raw = prefs().getString(KEY_REPOS, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString<List<RepositoryData>>(raw)
        }.getOrDefault(emptyList())
    }

    private fun writeStored(list: List<RepositoryData>) {
        prefs().edit().putString(KEY_REPOS, json.encodeToString(list)).apply()
    }

    /** Stored + prebuilt repositories, de-duplicated by URL. */
    fun getRepositories(): Array<RepositoryData> {
        return (readStored() + PREBUILT_REPOSITORIES).distinctBy { it.url }.toTypedArray()
    }

    /** Only the repositories the user added, so the UI can offer to remove them. */
    fun userRepositories(): List<RepositoryData> = readStored()

    fun removeRepository(url: String) {
        writeStored(readStored().filterNot { it.url == url })
    }

    suspend fun addRepository(data: RepositoryData) {
        if (data.url.isBlank()) return
        val current = readStored().toMutableList()
        val index = current.indexOfFirst { it.url == data.url }
        if (index == -1) current.add(data) else current[index] = data
        writeStored(current)
    }

    suspend fun parseRepository(url: String): Repository? {
        val text = getText(url) ?: return null
        return runCatching { json.decodeFromString<Repository>(text) }.getOrNull()
    }

    /** Resolve all plugins advertised by a repository. */
    suspend fun getRepoPlugins(data: RepositoryData): List<Pair<RepositoryData, SitePlugin>> {
        val repo = parseRepository(data.url) ?: return emptyList()
        return repo.pluginLists.flatMap { listUrl ->
            val text = getText(listUrl) ?: return@flatMap emptyList()
            runCatching {
                json.decodeFromString<List<SitePlugin>>(text)
            }.getOrDefault(emptyList()).map { plugin -> data to plugin }
        }
    }

    fun sanitize(input: String): String =
        input.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
}