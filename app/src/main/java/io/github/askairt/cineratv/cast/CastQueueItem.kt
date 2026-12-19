package io.github.askairt.cineratv.cast

import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.EpisodeItem

/**
 * One upcoming episode in a cast queue. The phone resolves its source only when
 * the current episode ends, so the queue stays cheap and can follow the user's
 * current provider/quality settings.
 */
data class CastQueueItem(
  val mediaId: String,
  val mediaType: MediaType,
  val episodeId: String,
  val season: Int,
  val episode: Int,
  val title: String,
  val subtitle: String,
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val logoUrl: String? = null,
  val releaseYear: String = "",
  val providerName: String? = null,
  val providerDataUrl: String? = null
)

/** Upcoming episodes after [currentEpisodeId], in season/episode order. */
fun buildCastQueue(
  mediaId: String,
  mediaType: MediaType,
  title: String,
  posterUrl: String?,
  backdropUrl: String?,
  logoUrl: String?,
  releaseYear: String,
  providerName: String?,
  episodes: List<EpisodeItem>,
  currentEpisodeId: String?
): List<CastQueueItem> {
  if (mediaType != MediaType.SERIES || currentEpisodeId.isNullOrBlank()) return emptyList()
  val ordered = episodes.sortedWith(compareBy({ it.season }, { it.episode }))
  val index = ordered.indexOfFirst { it.id == currentEpisodeId }
  if (index < 0) return emptyList()
  return ordered.drop(index + 1).map { ep ->
    CastQueueItem(
      mediaId = mediaId,
      mediaType = mediaType,
      episodeId = ep.id,
      season = ep.season,
      episode = ep.episode,
      title = title,
      subtitle = "S${ep.season}E${ep.episode} • ${ep.title}",
      posterUrl = posterUrl,
      backdropUrl = backdropUrl,
      logoUrl = logoUrl,
      releaseYear = releaseYear,
      providerName = providerName,
      providerDataUrl = if (!providerName.isNullOrBlank()) ep.id else null
    )
  }
}
