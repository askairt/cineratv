package io.github.askairt.cineratv.model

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
  val sourceAddonBaseUrl: String = CINEMETA_BASE_URL,
  val isOpenCinema: Boolean = false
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
  val episodes: List<EpisodeItem> = emptyList(),
  val isOpenCinema: Boolean = false
)

enum class StreamKind {
  DIRECT_HTTP,
  MAGNET_OR_TORRENT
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
  val indexer: String? = null
)

data class AddonCatalogDef(
  val type: String,
  val id: String,
  val name: String
)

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
  val types: List<String> = emptyList()
)

data class CatalogShelf(
  val id: String,
  val title: String,
  val subtitle: String = "",
  val items: List<MediaItem> = emptyList()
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
  val startPositionMs: Long = 0L
)

const val CINEMETA_BASE_URL = "https://v3-cinemeta.strem.io"
const val OPENSUBTITLES_V3_BASE_URL = "https://opensubtitles-v3.strem.io"
const val OPEN_CINEMA_ADDON_ID = "builtin.cinera.opencinema"
