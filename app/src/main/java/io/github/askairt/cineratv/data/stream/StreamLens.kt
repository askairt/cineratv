package io.github.askairt.cineratv.data.stream

import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource

/**
 * Applies the user's stream preferences to a raw result set.
 *
 * Two separate concerns live here on purpose:
 * - **Trimming** drops links the user asked not to see (quality allow-list, cap
 *   per quality). It is applied to the growing result set as sources answer, so
 *   a 250-link addon never reaches the UI at full size.
 * - **Ordering** only re-sorts what survived. Sorting cannot make a long list
 *   short, which is why the cap exists.
 */
object StreamLens {

  /** Ranking used by the cap, so the cap keeps the *best* links, not the first. */
  private fun qualityRank(badge: String): Int = when (badge.uppercase()) {
    "4K" -> 6
    "1080P" -> 5
    "720P" -> 4
    "480P" -> 3
    "HLS" -> 2
    "HD" -> 1
    else -> 0
  }

  fun qualityRankOf(badge: String): Int = qualityRank(badge)

  /**
   * Guide links (Netflix/Prime/...) and direct files are never capped: there is
   * nothing to choose between, and hiding one would hide a whole service.
   * Only the bulk source kind, torrents, is trimmed.
   */
  private fun isTrimmable(stream: StreamSource): Boolean =
    stream.kind == StreamKind.MAGNET_OR_TORRENT

  fun apply(
    streams: List<StreamSource>,
    allowedQualities: Set<String>?,
    maxPerQuality: Int,
    order: StreamSortOrder
  ): List<StreamSource> {
    val allowed = allowedQualities?.map { it.uppercase() }?.toSet()

    val filtered = if (allowed == null) streams else streams.filter { stream ->
      !isTrimmable(stream) || stream.qualityBadge.uppercase() in allowed
    }

    val capped = if (maxPerQuality <= 0) {
      filtered
    } else {
      // Keep the strongest link per quality, drop the rest of the queue.
      val trimmable = filtered.filter(::isTrimmable)
        .sortedByDescending { it.seeders ?: 0 }
        .groupBy { it.qualityBadge }
        .flatMap { (_, group) -> group.take(maxPerQuality) }
      val kept = trimmable.mapTo(mutableSetOf()) { it.id }
      filtered.filter { !isTrimmable(it) || it.id in kept }
    }

    // Same magnet or direct URL served by several providers is one link. Sort
    // first so the best-ranked copy survives the dedupe.
    return sorted(capped, order).distinctBy { it.dedupeKey() }
  }

  /** The actual thing being played: magnet URI for torrents, URL otherwise. */
  private fun StreamSource.dedupeKey(): String = url ?: magnetUri ?: id

  private fun sorted(streams: List<StreamSource>, order: StreamSortOrder): List<StreamSource> =
    when (order) {
      StreamSortOrder.QUALITY -> streams.sortedWith(
        compareByDescending<StreamSource> { qualityRank(it.qualityBadge) }
          .thenByDescending { it.seeders ?: -1 }
      )
      StreamSortOrder.SEEDERS -> streams.sortedWith(
        compareByDescending<StreamSource> { it.seeders ?: -1 }
          .thenByDescending { qualityRank(it.qualityBadge) }
      )
      // Alphabetical by source, then best-first inside each source.
      StreamSortOrder.SOURCE -> streams.sortedWith(
        compareBy<StreamSource> { it.addonName.lowercase() }
          .thenByDescending { qualityRank(it.qualityBadge) }
          .thenByDescending { it.seeders ?: -1 }
      )
    }

  /** Total a source would have shown without the cap, for the "x of y" line. */
  fun trimSummary(streams: List<StreamSource>, maxPerQuality: Int, allowed: Set<String>?): String? {
    val trimmable = streams.count(::isTrimmable)
    if (trimmable == 0) return null
    if (maxPerQuality <= 0 && allowed == null) return "$trimmable torrent link(s)"
    val shown = apply(streams, allowed, maxPerQuality, StreamSortOrder.QUALITY).count(::isTrimmable)
    return "$shown of $trimmable torrent links"
  }
}
