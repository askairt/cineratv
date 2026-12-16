package io.github.askairt.cineratv.data.provider

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Resolves Cinera titles through CloudStream extension providers.
 *
 * Providers key content by their own site URLs, not by TMDB/IMDB ids, so a title
 * has to be searched by name, matched, opened, and its episode selected. Matching
 * is the hard part here, not HTTP: a provider happily returns cam rips, sequels and
 * same-name films.
 */
object CloudStreamResolver {

  private const val SEARCH_TIMEOUT_MS = 12_000L
  private const val LOAD_TIMEOUT_MS = 15_000L
  private const val LINKS_TIMEOUT_MS = 30_000L

  /** How many search hits are opened before giving up on a provider. */
  private const val MAX_CANDIDATES_TO_OPEN = 3

  data class ProviderHit(
    val providerName: String,
    val streams: List<StreamSource>,
    val error: String? = null
  )

  /**
   * Queries every enabled provider in parallel. One provider failing or hanging is
   * reported per provider and never takes the other results down with it.
   */
  suspend fun resolveAll(
    title: String,
    year: String,
    isSeries: Boolean,
    season: Int?,
    episode: Int?
  ): List<ProviderHit> = coroutineScope {
    enabledProviders().map { api ->
      async(Dispatchers.IO) {
        runCatching { resolveOne(api, title, year, isSeries, season, episode) }
          .fold(
            onSuccess = { ProviderHit(api.name, it) },
            onFailure = { err -> ProviderHit(api.name, emptyList(), describe(err)) }
          )
      }
    }.awaitAll()
  }

  /** Loaded providers the user has not disabled. */
  fun enabledProviders(): List<MainAPI> =
    APIHolder.apis.filter { api -> ProviderPrefs.isEnabledByName(api.name) }

  private fun describe(err: Throwable): String =
    err.message?.takeIf { it.isNotBlank() } ?: err::class.java.simpleName

  /** Public so the progressive picker can run one provider per coroutine. */
  internal suspend fun resolveOne(
    api: MainAPI,
    title: String,
    year: String,
    isSeries: Boolean,
    season: Int?,
    episode: Int?
  ): List<StreamSource> = withContext(Dispatchers.IO) {
    val candidates = searchCandidates(api, title)
    if (candidates.isEmpty()) return@withContext emptyList()

    // Rank on the search result alone, then confirm with the year shown on the
    // provider's own detail page, which search results do not always carry.
    val shortlist = candidates
      .map { it to nameScore(it.name, title) }
      .sortedByDescending { it.second }
      .take(MAX_CANDIDATES_TO_OPEN)
      .filter { it.second >= 0.45 }

    val loaded = shortlist.map { (candidate, _) ->
      async(Dispatchers.IO) {
        val response = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
          runCatching { api.load(candidate.url) }.getOrNull()
        }
        response
      }
    }.awaitAll().filterNotNull()

    val best = loaded.maxByOrNull { yearScore(it, year) } ?: return@withContext emptyList()
    if (yearScore(best, year) < 0 && year.isNotBlank()) return@withContext emptyList()

    val data = episodeDataFor(best, season, episode) ?: return@withContext emptyList()

    val links = mutableListOf<ExtractorLink>()
    withTimeoutOrNull(LINKS_TIMEOUT_MS) {
      runCatching {
        api.loadLinks(data, false, subtitleCallback = { }, callback = { links.add(it) })
      }
    }
    links.mapNotNull { it.toStreamSource(api.name) }.distinctBy { it.url }
  }

  private suspend fun searchCandidates(api: MainAPI, title: String): List<SearchResponse> {
    // Providers implement one of the two search overloads, and the unused one
    // throws NotImplementedError. Try the paginated form, then the flat one.
    val paginated = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
      runCatching { api.search(title, 1)?.items }.getOrNull()
    }
    if (!paginated.isNullOrEmpty()) return paginated

    return withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
      runCatching { api.search(title) }.getOrNull()
    } ?: emptyList()
  }

  private fun nameScore(name: String, title: String): Double {
    val a = normalise(name)
    val b = normalise(title)
    if (a == b) return 1.0
    if (b.contains(a) || a.contains(b)) return 0.8
    return similarity(a, b)
  }

  private fun yearScore(loaded: LoadResponse, year: String): Int {
    val want = year.take(4).toIntOrNull() ?: return 0
    val got = loaded.year ?: return 0
    return when {
      got == want -> 3
      kotlin.math.abs(got - want) == 1 -> 1
      else -> -2
    }
  }

  /** Which provider payload to hand `loadLinks` for the requested episode. */
  private fun episodeDataFor(loaded: LoadResponse, season: Int?, episode: Int?): String? =
    when (loaded) {
      is TvSeriesLoadResponse -> {
        val wanted = if (season != null && episode != null) {
          loaded.episodes.firstOrNull { it.season == season && it.episode == episode }
            // Some providers number episodes flat across all seasons.
            ?: loaded.episodes.firstOrNull { it.episode == episode }
        } else {
          loaded.episodes.firstOrNull()
        }
        wanted?.data
      }
      is MovieLoadResponse -> loaded.dataUrl
      else -> null
    }

  private fun ExtractorLink.toStreamSource(providerName: String): StreamSource? {
    if (url.isBlank()) return null
    val kind = when (type) {
      ExtractorLinkType.TORRENT, ExtractorLinkType.MAGNET -> StreamKind.MAGNET_OR_TORRENT
      else -> StreamKind.DIRECT_HTTP
    }
    val allHeaders = runCatching { getAllHeaders() }.getOrDefault(emptyMap())
    return StreamSource(
      id = "$providerName:$url",
      title = name.ifBlank { source },
      description = source,
      addonName = providerName,
      kind = kind,
      url = if (kind == StreamKind.DIRECT_HTTP) url else null,
      magnetUri = if (kind == StreamKind.MAGNET_OR_TORRENT) url else null,
      qualityBadge = qualityLabel(quality),
      headers = allHeaders,
      providerName = providerName
    )
  }

  /** CloudStream encodes quality as a small band index, not a pixel count. */
  private fun qualityLabel(quality: Int): String = when (quality) {
    0 -> "1080p"
    1 -> "720p"
    2 -> "480p"
    3 -> "360p"
    4 -> "CAM"
    else -> ""
  }

  private fun normalise(value: String): String = value
    .lowercase()
    .replace(Regex("[^a-z0-9 ]"), " ")
    .replace(Regex("\\s+"), " ")
    .trim()

  /** Cheap character-bigram overlap, enough to rank short titles. */
  private fun similarity(a: String, b: String): Double {
    if (a == b) return 1.0
    if (a.length < 2 || b.length < 2) return 0.0
    val aGrams = a.windowed(2).toSet()
    val bGrams = b.windowed(2).toSet()
    val union = aGrams.union(bGrams).size.toDouble()
    return if (union == 0.0) 0.0 else aGrams.intersect(bGrams).size / union
  }
}
