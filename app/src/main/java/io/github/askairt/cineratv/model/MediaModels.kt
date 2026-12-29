package io.github.askairt.cineratv.model

import kotlinx.serialization.Serializable

@Serializable
enum class ProviderOutcome(val label: String) {
  SUCCESS("Working"),
  NO_SEARCH_RESULTS("No results"),
  NO_MATCH("No title match"),
  LOAD_FAILED("Open failed"),
  NO_LINKS("No playable links"),
  TIMEOUT("Timed out"),
  ERROR("Error")
}

/** One attempt by a CloudStream provider to resolve a title/episode. */
data class ProviderReport(
  val providerName: String,
  val outcome: ProviderOutcome,
  val message: String,
  val matchedTitle: String? = null,
  val matchedYear: Int? = null,
  val resultCount: Int = 0,
  val durationMs: Long = 0L
)

enum class MediaType(val apiValue: String, val label: String) {
  MOVIE("movie", "Movie"),
  SERIES("series", "TV Show");

  companion object {
    fun fromApi(value: String?): MediaType =
      if (value.equals("series", ignoreCase = true)) SERIES else MOVIE
  }
}

data class MediaItem(
  val id: String,
  val type: MediaType,
  val title: String,
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val releaseInfo: String = "",
  val imdbRating: String = "",
  val description: String = "",
  val genres: List<String> = emptyList(),
  /** Comma-separated production countries reported by metadata addons (Cinemeta's `country`). */
  val country: String = "",
  val sourceAddonBaseUrl: String = CINEMETA_BASE_URL,
  val isOpenCinema: Boolean = false,
  val providerName: String? = null,
  val providerUrl: String? = null
)

data class EpisodeItem(
  val id: String,
  val season: Int,
  val episode: Int,
  val title: String,
  val released: String = "",
  val overview: String = "",
  val thumbnailUrl: String? = null
)

/**
 * One cast credit. Cinemeta only ships names, but TMDB-backed metadata and
 * CloudStream extension providers can also supply a character name and a
 * portrait URL. The Detail screen falls back to a monogram when [photoUrl] is
 * null or fails to load.
 */
data class CastMember(
  val name: String,
  val character: String? = null,
  val photoUrl: String? = null
)

data class MediaDetail(
  val id: String,
  val type: MediaType,
  val title: String,
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val logoUrl: String? = null,
  val description: String = "",
  val releaseInfo: String = "",
  val imdbRating: String = "",
  val runtime: String = "",
  val genres: List<String> = emptyList(),
  val directors: List<String> = emptyList(),
  val cast: List<String> = emptyList(),
  /** Richer cast credits (character + portrait) when the metadata source has them. */
  val castMembers: List<CastMember> = emptyList(),
  val episodes: List<EpisodeItem> = emptyList(),
  val isOpenCinema: Boolean = false,
  val providerName: String? = null,
  val providerUrl: String? = null,
  /** Provider payload for a movie's `loadLinks`, when this detail came from a plugin. */
  val providerDataUrl: String? = null,
  /** Cinemeta YouTube trailer id used by the silent Detail hero preview. */
  val trailerYoutubeId: String? = null,
  /** Producer / creator credits parsed from metadata addons or enriched credits. */
  val producers: List<String> = emptyList()
)

enum class StreamKind {
  DIRECT_HTTP,
  MAGNET_OR_TORRENT,

  /**
   * A "where to watch" pointer rather than a playable file: the app hands it to
   * the provider's own app or website. Used by guide addons such as WatchHub,
   * which answer with Netflix/Prime/HBO deep links instead of stream URLs.
   */
  EXTERNAL_LINK
}

/** Container hint carried from a provider to the LAN cast relay. */
enum class StreamContainer {
  AUTO,
  PROGRESSIVE,
  HLS,
  DASH
}

data class StreamSource(
  val id: String,
  val title: String,
  val description: String,
  val addonName: String,
  val kind: StreamKind,
  val url: String? = null,
  val infoHash: String? = null,
  val fileIdx: Int? = null,
  val magnetUri: String? = null,
  val qualityBadge: String = "",
  val sources: List<String> = emptyList(),
  val seeders: Int? = null,
  val fileSize: String? = null,
  val audioLanguages: List<String> = emptyList(),
  val indexer: String? = null,
  /**
   * Request headers the CDN expects (Referer, Origin, User-Agent...). Scraper
   * providers are useless without them: the host answers 403 to a bare request.
   * Only consulted on the DIRECT_HTTP path.
   */
  val headers: Map<String, String> = emptyMap(),
  /** Name of the extension provider that produced this source, when it did. */
  val providerName: String? = null,
  /** Provider page title/year that was actually opened for this source. */
  val providerTitle: String? = null,
  val providerYear: Int? = null,
  /**
   * Target for [StreamKind.EXTERNAL_LINK]: an `intent://` URI when a TV app can
   * take it, otherwise an `https://` page. Null for playable sources.
   */
  val externalUrl: String? = null,
  /** Streaming service name reported by the guide addon, e.g. "Netflix". */
  val externalService: String? = null,
  val container: StreamContainer = StreamContainer.AUTO
)

data class AddonCatalogDef(
  val type: String,
  val id: String,
  val name: String,
  val hasRequiredExtra: Boolean = false
)

/**
 * One snapshot of a stream search. Sources answer at very different speeds, so
 * the picker renders partial snapshots instead of waiting for the slowest addon:
 * Torrentio replies in ~1s, a scraping provider can take 40s.
 */
data class StreamQueryState(
  val streams: List<StreamSource> = emptyList(),
  val errors: List<String> = emptyList(),
  /** Addons/providers still being queried, by display name. */
  val pendingSources: List<String> = emptyList(),
  /** Sources that answered, including ones that answered with nothing. */
  val resolvedSources: List<String> = emptyList(),
  val finished: Boolean = false,
  /** Links before the user's quality cap, so the UI can say what was hidden. */
  val rawStreamCount: Int = 0,
  /** Per-provider result details, including providers that returned nothing. */
  val providerReports: List<ProviderReport> = emptyList()
) {
  val isSearching: Boolean get() = pendingSources.isNotEmpty()
}

data class AddonManifest(
  val id: String,
  val name: String,
  val version: String,
  val description: String,
  val manifestUrl: String,
  val baseUrl: String,
  val logoUrl: String? = null,
  val types: List<String> = emptyList(),
  val resources: List<String> = emptyList(),
  val catalogs: List<AddonCatalogDef> = emptyList()
)

data class AddonDirectoryItem(
  val name: String,
  val manifestUrl: String,
  val description: String = "",
  val category: String = "Collection",
  val types: List<String> = emptyList(),
  val logoUrl: String? = null
)

data class CatalogShelf(
  val id: String,
  val title: String,
  val subtitle: String = "",
  val items: List<MediaItem> = emptyList()
)

/** A series whose last watched episode has a known next episode. */
data class HomeUpNextItem(
  val mediaId: String,
  val mediaType: MediaType,
  val seriesTitle: String,
  val season: Int,
  val episode: Int,
  val episodeTitle: String,
  val posterUrl: String? = null,
  val backdropUrl: String? = null
)

data class SubtitleTrack(
  val id: String,
  val url: String,
  val langCode: String,
  val displayLanguage: String,
  val label: String,
  val sourceName: String
)

data class PlaybackRequest(
  val title: String,
  val subtitle: String = "",
  val mediaId: String = "",
  val mediaType: MediaType = MediaType.MOVIE,
  val episodeId: String? = null,
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val logoUrl: String? = null,
  val streamUrl: String? = null,
  val magnetUri: String? = null,
  val fileIdx: Int? = null,
  val startPositionMs: Long = 0L,
  val headers: Map<String, String> = emptyMap(),
  /**
   * Provider that produced this stream. Set for extension-backed playback so the
   * player can attach that provider's video interceptor (cookie/token injection).
   */
  val providerName: String? = null,
  /** Addon (Torrentio, WatchHub...) that produced the stream, for same-source episode switches. */
  val addonName: String? = null,
  /** Release year of the title, used to re-query extension providers per episode. */
  val releaseYear: String = "",
  /** Provider detail page this title was browsed from, when imported from a plugin. */
  val detailProviderName: String? = null,
  val detailProviderUrl: String? = null,
  val container: StreamContainer = StreamContainer.AUTO
)

const val CINEMETA_BASE_URL = "https://v3-cinemeta.strem.io"
const val OPENSUBTITLES_V3_BASE_URL = "https://opensubtitles-v3.strem.io"
const val OPEN_CINEMA_ADDON_ID = "builtin.cinera.opencinema"
