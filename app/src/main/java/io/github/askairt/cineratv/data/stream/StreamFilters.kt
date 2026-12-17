package io.github.askairt.cineratv.data.stream

import io.github.askairt.cineratv.model.StreamSource

/**
 * Derives the Watch Source page filters from the sources that actually loaded.
 *
 * Both selectors are data-driven on purpose: the quality tabs come from the
 * unified allow-list intersected with the qualities present in the result set,
 * and the provider list comes from the addons/providers that answered. A hardcoded
 * tab row would show dead filters ("1440p" for a torrent-only list) and could
 * never mention a newly installed provider such as Streamplay.
 */
object StreamFilters {
  const val UNKNOWN_SOURCE = "Unknown source"

  fun sourceName(stream: StreamSource): String =
    stream.addonName.ifBlank { UNKNOWN_SOURCE }

  /** Display names of the sources present, alphabetically, one entry each. */
  fun availableProviders(streams: List<StreamSource>): List<String> =
    streams.map(::sourceName)
      .distinct()
      .sortedWith(String.CASE_INSENSITIVE_ORDER)

  /**
   * Enabled qualities that are also present in [streams], in the unified
   * high-to-low display order. Pass a null/empty [allowedQualities] to mean
   * "nothing restricted".
   */
  fun availableQualities(
    streams: List<StreamSource>,
    allowedQualities: Set<String>?
  ): List<String> {
    if (streams.isEmpty()) return emptyList()
    val present = streams.mapNotNull { StreamLens.qualityLabelOf(it.qualityBadge) }.toSet()
    if (present.isEmpty()) return emptyList()
    val enabled = allowedQualities
      ?.takeIf { it.isNotEmpty() }
      ?.mapTo(mutableSetOf()) { StreamLens.qualityKey(it) }
    return StreamPrefs.ALL_QUALITIES.filter { label ->
      label in present && (enabled == null || StreamLens.qualityKey(label) in enabled)
    }
  }

  /**
   * Applies the page filters. [quality] is a canonical label from
   * [availableQualities]; [provider] is a display name from
   * [availableProviders]. Null means "no restriction" for either.
   */
  fun filter(
    streams: List<StreamSource>,
    quality: String? = null,
    provider: String? = null
  ): List<StreamSource> = streams.filter { stream ->
    val providerMatches = provider == null || sourceName(stream) == provider
    val qualityMatches = quality == null ||
      StreamLens.qualityLabelOf(stream.qualityBadge) == quality
    providerMatches && qualityMatches
  }
}