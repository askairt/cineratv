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
 *
 * The quality allow-list is unified: it filters torrents *and* CloudStream
 * provider links. Direct files from Stremio addons and guide links carry no
 * comparable quality, so they are never hidden by it.
 */
object StreamLens {

  /** Ranking used by the cap, so the cap keeps the *best* links, not the first. */
  private fun qualityRank(badge: String): Int = when (qualityKey(badge)) {
    "4K", "2160P" -> 10
    "1440P" -> 9
    "1080P" -> 8
    "720P" -> 7
    "480P" -> 6
    "360P" -> 5
    "240P" -> 4
    "144P" -> 3
    "HLS" -> 2
    "HD" -> 1
    else -> 0
  }

  fun qualityRankOf(badge: String): Int = qualityRank(badge)

  /** Trailing HDR marker appended by the CloudStream resolver, if present. */
  private val HDR_SUFFIX = Regex("""\s*\bhdr\b\s*$""", RegexOption.IGNORE_CASE)

  /**
   * The chip-comparable part of a badge: uppercase and with any trailing "HDR"
   * removed, so "4K HDR" and "4k" both answer to the "4K" chip.
   */
  internal fun qualityKey(badge: String): String =
    badge.uppercase().replace(HDR_SUFFIX, "").trim()

  /**
   * The canonical chip label for a badge, or null when the link has no usable
   * quality ("", "unknown"...). Maps the aliases torrent addons emit (2160p) onto
   * the labels CloudStream emits (4K) so both families share one set of chips.
   */
  fun qualityLabelOf(badge: String): String? = when (qualityKey(badge)) {
    "4K", "2160P" -> "4K"
    "1440P" -> "1440p"
    "1080P" -> "1080p"
    "720P" -> "720p"
    "480P" -> "480p"
    "360P" -> "360p"
    "240P" -> "240p"
    "144P" -> "144p"
    "HLS" -> "HLS"
    "HD" -> "HD"
    else -> null
  }

  /**
   * Guide links (Netflix/Prime/...) and direct files are never capped: there is
   * nothing to choose between, and hiding one would hide a whole service.
   * Only the bulk source kind, torrents, is trimmed.
   */
  internal fun isTrimmable(stream: StreamSource): Boolean =
    stream.kind == StreamKind.MAGNET_OR_TORRENT

  /**
   * A direct link that came from a CloudStream extension provider. Together with
   * torrents these are the links whose quality the unified allow-list governs.
   * Stremio addon direct files and guide links carry no comparable quality, so
   * the filter leaves them alone.
   */
  internal fun isProviderDirect(stream: StreamSource): Boolean =
    stream.kind == StreamKind.DIRECT_HTTP && !stream.providerName.isNullOrBlank()

  /** True when the unified quality allow-list applies to [stream]. */
  fun isQualityComparable(stream: StreamSource): Boolean =
    isTrimmable(stream) || isProviderDirect(stream)

  /**
   * True when [stream] survives the unified quality allow-list. A null or empty
   * allow-list means "everything"; links with no comparable quality always pass.
   */
  fun isQualityAllowed(stream: StreamSource, allowedQualities: Set<String>?): Boolean {
    if (allowedQualities.isNullOrEmpty()) return true
    if (!isQualityComparable(stream)) return true
    val label = qualityLabelOf(stream.qualityBadge) ?: return true
    val key = qualityKey(label)
    return allowedQualities.any { qualityKey(it) == key }
  }

  /**
   * Playable sources for the Watch Source picker. Guide links (WatchHub's
   * Netflix/Prime/HBO deep links) are not playable sources; they belong on the
   * detail page, where [externalLinks] surfaces them.
   */
  fun pickerStreams(streams: List<StreamSource>): List<StreamSource> =
    streams.filter { it.kind != StreamKind.EXTERNAL_LINK }

  /** Guide links with a target that can actually be opened, one per URL. */
  fun externalLinks(streams: List<StreamSource>): List<StreamSource> =
    streams
      .filter { it.kind == StreamKind.EXTERNAL_LINK && !it.externalUrl.isNullOrBlank() }
      .distinctBy { it.externalUrl }

  fun apply(
    streams: List<StreamSource>,
    allowedQualities: Set<String>?,
    maxPerQuality: Int,
    order: StreamSortOrder
  ): List<StreamSource> {
    val filtered = streams.filter { isQualityAllowed(it, allowedQualities) }

    val capped = if (maxPerQuality <= 0) {
      filtered
    } else {
      // Torrents: keep the strongest link per quality, drop the rest of the queue.
      val keptTorrents = filtered
        .filter(::isTrimmable)
        .sortedByDescending { it.seeders ?: 0 }
        .groupBy { it.qualityBadge }
        .flatMap { (_, group) -> group.take(maxPerQuality) }
        .mapTo(mutableSetOf()) { it.id }
      // Provider direct links: cap per provider *and* quality. Grouping by quality
      // alone would let one talkative provider fill the whole quota and push every
      // other provider's links out of the list.
      val keptProviderLinks = filtered
        .filter(::isProviderDirect)
        .groupBy { (it.providerName ?: "") to it.qualityBadge }
        .flatMap { (_, group) -> group.take(maxPerQuality) }
        .mapTo(mutableSetOf()) { it.id }
      filtered.filter { stream ->
        when {
          isTrimmable(stream) -> stream.id in keptTorrents
          isProviderDirect(stream) -> stream.id in keptProviderLinks
          else -> true
        }
      }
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