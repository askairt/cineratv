package io.github.askairt.cineratv.data.provider

import com.lagradost.cloudstream3.APIHolder
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.Episode
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import io.github.askairt.cineratv.data.stream.StreamLens
import io.github.askairt.cineratv.data.stream.StreamPrefs
import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.model.StreamContainer
import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaDetail
import io.github.askairt.cineratv.model.MediaItem
import io.github.askairt.cineratv.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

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

  /** `yearScore` value assigned to an exact year match: nothing better can arrive. */
  private const val YEAR_MATCH_SCORE = 3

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

  /** Enabled plugin names, for the Discover source filter. */
  fun enabledProviderNames(): List<String> =
    enabledProviders().map { it.name }.filter { it.isNotBlank() }.distinct().sorted()

  /** Provider search results, or its main-page rows when [query] is blank. */
  private suspend fun providerHits(api: MainAPI, query: String): List<SearchResponse> {
    if (query.isNotBlank()) {
      val paged = runCatching {
        withTimeoutOrNull(SEARCH_TIMEOUT_MS) { api.search(query, 1) }
      }
      if (paged.isSuccess) return paged.getOrNull()?.items.orEmpty()
      return withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
        runCatching { api.search(query) }.getOrNull()
      }.orEmpty()
    }
    val pages = api.mainPage.filter { it.data.isNotBlank() || it.name.isNotBlank() }.take(8)
    if (pages.isEmpty()) return emptyList()
    return coroutineScope {
      pages.map { page ->
        async {
          withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
            runCatching {
              api.getMainPage(1, MainPageRequest(page.name, page.data, page.horizontalImages))
            }.getOrNull()
          }?.items?.flatMap { it.list }.orEmpty()
        }
      }.awaitAll()
    }.flatten()
  }

  /**
   * Provider catalogue entries for Discover. Unlike the Cinemeta intersection
   * this keeps the provider's own titles, so plugin-only content is browsable.
   */
  suspend fun providerCatalog(
    providerName: String,
    query: String,
    wantSeries: Boolean
  ): Result<List<MediaItem>> = withContext(Dispatchers.IO) {
    runCatching {
      val api = enabledProviders().firstOrNull { it.name == providerName }
        ?: error("$providerName is not installed or is disabled")
      providerHits(api, query)
        .mapNotNull { it.toProviderItem(api.name, wantSeries) }
        .distinctBy { it.providerUrl }
    }
  }

  /** Full metadata for a provider title, for the provider detail page. */
  suspend fun loadProviderDetail(providerName: String, url: String): Result<MediaDetail> =
    withContext(Dispatchers.IO) {
      runCatching {
        val api = enabledProviders().firstOrNull { it.name == providerName }
          ?: error("$providerName is not installed or is disabled")
        val loaded = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
          runCatching { api.load(url) }.getOrNull()
        } ?: error("$providerName could not load this title")
        loaded.toMediaDetail(providerName)
      }
    }

  private fun SearchResponse.toProviderItem(providerName: String, wantSeries: Boolean): MediaItem? {
    if (!providerTypeMatches(type, wantSeries)) return null
    val link = url.takeIf { it.isNotBlank() } ?: return null
    val mediaType = mediaTypeFor(type, wantSeries)
    return MediaItem(
      id = ProviderIds.encode(providerName, link),
      type = mediaType,
      title = name,
      posterUrl = posterUrl,
      providerName = providerName,
      providerUrl = link
    )
  }

  private fun mediaTypeFor(type: TvType?, wantSeries: Boolean): MediaType = when (type) {
    TvType.Movie,
    TvType.AnimeMovie,
    TvType.Documentary,
    TvType.Torrent,
    TvType.Others -> MediaType.MOVIE
    TvType.TvSeries,
    TvType.Anime,
    TvType.OVA,
    TvType.Cartoon,
    TvType.AsianDrama -> MediaType.SERIES
    else -> if (wantSeries) MediaType.SERIES else MediaType.MOVIE
  }

  private fun LoadResponse.toMediaDetail(providerName: String): MediaDetail {
    val mediaType = mediaTypeFor(type, type == TvType.TvSeries || type == TvType.Anime)
    val episodeList: List<Episode> = when (this) {
      is TvSeriesLoadResponse -> episodes
      is AnimeLoadResponse -> episodes.values.flatten()
      else -> emptyList()
    }
    return MediaDetail(
      id = ProviderIds.encode(providerName, url),
      type = mediaType,
      title = name,
      posterUrl = posterUrl,
      backdropUrl = backgroundPosterUrl ?: posterUrl,
      logoUrl = logoUrl,
      description = plot.orEmpty(),
      releaseInfo = year?.toString().orEmpty(),
      imdbRating = score?.toString().orEmpty(),
      runtime = duration?.let { "$it min" }.orEmpty(),
      genres = tags.orEmpty(),
      cast = actors?.map { it.actor.name }.orEmpty(),
      castMembers = actors?.map { credit ->
        CastMember(
          name = credit.actor.name,
          character = credit.roleString?.trim()?.takeIf { it.isNotBlank() },
          photoUrl = credit.actor.image?.trim()?.takeIf { it.isNotBlank() }
        )
      }.orEmpty(),
      episodes = episodeList.mapIndexedNotNull { index, ep ->
        val data = ep.data.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
        EpisodeItem(
          id = data,
          season = ep.season ?: 1,
          episode = ep.episode ?: (index + 1),
          title = ep.name?.takeIf { it.isNotBlank() } ?: "Episode ${index + 1}",
          overview = ep.description.orEmpty(),
          thumbnailUrl = ep.posterUrl
        )
      },
      isOpenCinema = false,
      providerName = providerName,
      providerUrl = url,
      providerDataUrl = (this as? MovieLoadResponse)?.dataUrl
    )
  }

  private fun providerTypeMatches(type: TvType?, wantSeries: Boolean): Boolean = when (type) {
    null -> true
    TvType.Movie,
    TvType.AnimeMovie,
    TvType.Documentary,
    TvType.Torrent,
    TvType.Others -> !wantSeries
    TvType.TvSeries,
    TvType.Anime,
    TvType.OVA,
    TvType.Cartoon,
    TvType.AsianDrama -> wantSeries
    else -> true
  }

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
  ): List<StreamSource> = resolveOneProgressively(
    api = api,
    title = title,
    year = year,
    isSeries = isSeries,
    season = season,
    episode = episode,
    // Batch callers only care about the final list.
    onSource = { }
  )

  /**
   * Resolves one provider and hands each link to [onSource] **while the
   * extractors are still running**, instead of only returning them at the end.
   *
   * This is the difference between "the picker sits empty for 30 seconds" and
   * "the first playable link appears after the first extractor answers". A
   * provider's `loadLinks` invokes its callback per embed host, and those
   * callbacks can arrive from several threads at once; [onSource] therefore runs
   * on an arbitrary thread and the caller must tolerate that.
   *
   * A cached result (see [LinkCache]) is replayed through the same callback, so
   * re-opening a title shows its links immediately without touching the network.
   */
  internal suspend fun resolveOneProgressively(
    api: MainAPI,
    title: String,
    year: String,
    isSeries: Boolean,
    season: Int?,
    episode: Int?,
    onSource: (StreamSource) -> Unit
  ): List<StreamSource> = withContext(Dispatchers.IO) {
    val cacheKey = LinkCache.key(api.name, title, year, season, episode)
    val allowedQualities = StreamPrefs.allowedQualities()

    LinkCache.get(cacheKey)?.let { cached ->
      val allowed = cached.links.filter { StreamLens.isQualityAllowed(it, allowedQualities) }
      allowed.forEach(onSource)
      return@withContext allowed
    }

    val candidates = searchCandidates(api, title)
    if (candidates.isEmpty()) return@withContext emptyList()

    // Rank on the search result alone, then confirm with the year shown on the
    // provider's own detail page, which search results do not always carry.
    val shortlist = candidates
      .map { it to nameScore(it.name, title) }
      .sortedByDescending { it.second }
      .take(MAX_CANDIDATES_TO_OPEN)
      .filter { it.second >= 0.45 }

    if (shortlist.isEmpty()) return@withContext emptyList()

    // Open candidates best-name-first and stop at the first exact year match.
    // Opening all three pages in parallel (what this used to do) costs a slow
    // provider three round trips before the first link is even requested, and the
    // winner is nearly always the top hit, so one page is the common case.
    val wantsYear = year.take(4).toIntOrNull() != null
    var best: LoadResponse? = null
    var bestScore = Int.MIN_VALUE
    for ((candidate, _) in shortlist) {
      val response = withTimeoutOrNull(LOAD_TIMEOUT_MS) {
        runCatching { api.load(candidate.url) }.getOrNull()
      } ?: continue
      val score = yearScore(response, year)
      if (score > bestScore) {
        best = response
        bestScore = score
      }
      if (score >= YEAR_MATCH_SCORE) break
      // With no year to confirm against there is nothing left to disambiguate,
      // so the best name match is the pick.
      if (!wantsYear) break
    }

    val chosen = best ?: return@withContext emptyList()
    if (wantsYear && bestScore < 0) return@withContext emptyList()

    val data = episodeDataFor(chosen, season, episode) ?: return@withContext emptyList()

    linksForData(api, data, cacheKey, allowedQualities, onSource)
  }

  /**
   * Resolves a known provider payload (a movie's `dataUrl` or one episode's
   * data) without searching by title again. Used by the provider detail page,
   * where the URL already came from the provider itself.
   */
  suspend fun resolveProviderDataProgressively(
    providerName: String,
    dataUrl: String,
    title: String,
    year: String,
    season: Int?,
    episode: Int?,
    onSource: (StreamSource) -> Unit
  ): List<StreamSource> = withContext(Dispatchers.IO) {
    val api = enabledProviders().firstOrNull { it.name == providerName }
      ?: error("$providerName is not installed or is disabled")
    val cacheKey = LinkCache.key(api.name, title, year, season, episode)
    val allowedQualities = StreamPrefs.allowedQualities()
    LinkCache.get(cacheKey)?.let { cached ->
      val allowed = cached.links.filter { StreamLens.isQualityAllowed(it, allowedQualities) }
      allowed.forEach(onSource)
      return@withContext allowed
    }
    linksForData(api, dataUrl, cacheKey, allowedQualities, onSource)
  }

  // Concurrent because extractors may answer in parallel. Every link is stored
  // before the quality filter runs, so the cache stays reusable after the user
  // changes the allow-list; the filter is re-applied on the way out.
  private suspend fun linksForData(
    api: MainAPI,
    data: String,
    cacheKey: String,
    allowedQualities: Set<String>?,
    onSource: (StreamSource) -> Unit
  ): List<StreamSource> {
    val emitted = ConcurrentHashMap<String, StreamSource>()
    withTimeoutOrNull(LINKS_TIMEOUT_MS) {
      runCatching {
        api.loadLinks(
          data,
          false,
          subtitleCallback = { },
          callback = { link ->
            // Providers call this from their own threads with whatever they
            // have; one malformed link must not kill the other results.
            runCatching {
              val source = link.toStreamSource(api.name) ?: return@runCatching
              if (emitted.putIfAbsent(source.id, source) != null) return@runCatching
              if (StreamLens.isQualityAllowed(source, allowedQualities)) onSource(source)
            }
          }
        )
      }
    }

    val all = emitted.values.toList()
    // A partial result (the window closed, one extractor threw) is still worth
    // caching: it is exactly what the picker is showing.
    if (all.isNotEmpty()) LinkCache.put(cacheKey, api.name, all)
    return all.filter { StreamLens.isQualityAllowed(it, allowedQualities) }
  }

  internal suspend fun searchCandidates(api: MainAPI, title: String): List<SearchResponse> {
    // Providers implement one of the two search overloads, and the base class'
    // paginated form simply delegates to the flat one. The paginated call is
    // therefore tried first and its *answer* is final — results, an empty page,
    // null, even a timeout. Retrying the flat overload on a null/empty answer
    // would repeat the exact same network search (the flat overload was already
    // the one that produced it). Only an exception means the overload is
    // unsupported, and then the flat overload is the remaining option.
    val paginated = runCatching {
      withTimeoutOrNull(SEARCH_TIMEOUT_MS) { api.search(title, 1) }
    }
    if (paginated.isSuccess) return paginated.getOrNull()?.items ?: emptyList()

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
      qualityBadge = qualityLabel(quality, name),
      headers = allHeaders,
      providerName = providerName,
      container = when (type) {
        ExtractorLinkType.M3U8 -> StreamContainer.HLS
        ExtractorLinkType.DASH -> StreamContainer.DASH
        ExtractorLinkType.TORRENT, ExtractorLinkType.MAGNET -> StreamContainer.AUTO
        else -> StreamContainer.PROGRESSIVE
      }
    )
  }

  /**
   * CloudStream reports quality as a **pixel height** (`Qualities`), not a band
   * index: 2160 is 4K, 1080 is 1080p, and 400 is its "unknown" placeholder,
   * which must not become a badge. HDR is not part of that number, so the link
   * name is scanned for it and the marker is appended ("1080p HDR"), letting
   * both the chips and the ranking tell HDR links apart.
   */
  internal fun qualityLabel(quality: Int, linkName: String = ""): String {
    val base = when (quality) {
      Qualities.P2160.value -> "4K"
      Qualities.P1440.value -> "1440p"
      Qualities.P1080.value -> "1080p"
      Qualities.P720.value -> "720p"
      Qualities.P480.value -> "480p"
      Qualities.P360.value -> "360p"
      Qualities.P240.value -> "240p"
      Qualities.P144.value -> "144p"
      else -> ""
    }
    if (!HDR_TAG.containsMatchIn(linkName)) return base
    return if (base.isEmpty()) "HDR" else "$base HDR"
  }

  /** "HDR10", "HDR", "HLG" or "Dolby Vision" as a standalone release tag. */
  private val HDR_TAG = Regex(
    """\b(hdr10\+?|hdr|hlg)\b|dolby[\s._-]*vision""",
    RegexOption.IGNORE_CASE
  )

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
