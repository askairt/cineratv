package io.github.askairt.cineratv.data.provider

import io.github.askairt.cineratv.model.StreamSource
import java.util.concurrent.ConcurrentHashMap

/**
 * Short-lived in-memory cache of links a CloudStream provider already resolved.
 *
 * Extracting a link means search -> open title -> run every embed extractor, and
 * a provider answered "Dune" with the same links a minute ago. Keeping those for
 * a few minutes makes re-opening the Watch picker, switching sources, or going
 * back to a title instant instead of a second full scrape.
 *
 * Keyed by provider + content/episode, never by link URL: the same title asked
 * twice is what we want to hit, while two different episodes of one series must
 * stay apart.
 *
 * Thread-safety: extractors can answer from several threads at once, so entries
 * live in a [ConcurrentHashMap] and links are deduped with `putIfAbsent`. The
 * map is bounded: expired entries are dropped on write, and once the cap is
 * reached the oldest entry is evicted, so a long browsing session cannot keep
 * every resolved link alive for the whole process.
 */
object LinkCache {

  /** How long a resolved set stays usable. Long enough for a session, short enough to not go stale. */
  const val TTL_MS = 10 * 60 * 1000L

  /** Hard cap on cached provider/content pairs. */
  const val MAX_ENTRIES = 64

  data class Entry(
    val providerName: String,
    val links: List<StreamSource>,
    val storedAt: Long
  )

  private val entries = ConcurrentHashMap<String, Entry>()

  /**
   * Identity of one resolvable thing: the provider plus the title and episode.
   *
   * The year is included so a remake of the same name cannot serve the other
   * film's links, and the season/episode pair keeps a series' episodes apart.
   * Normalising the title means "Dune " and "dune" share a cache entry.
   */
  fun key(
    providerName: String,
    title: String,
    year: String,
    season: Int?,
    episode: Int?
  ): String {
    val cleanTitle = title.trim().lowercase().replace(Regex("\\s+"), " ")
    val cleanYear = year.trim().take(4)
    return listOf(
      providerName.trim().lowercase(),
      cleanTitle,
      cleanYear,
      season?.toString().orEmpty(),
      episode?.toString().orEmpty()
    ).joinToString("\u0000")
  }

  /** Fresh entry for [key], or null when absent or past its TTL. */
  fun get(key: String, now: Long = System.currentTimeMillis()): Entry? {
    val entry = entries[key] ?: return null
    if (now - entry.storedAt > TTL_MS) {
      // remove(key, value): only drop the entry this call actually saw, so a
      // concurrent put of a fresh result is not thrown away.
      entries.remove(key, entry)
      return null
    }
    return entry
  }

  /**
   * Stores the links resolved for [key]. Duplicate URLs are collapsed here as
   * well as in the resolver, because providers can call the link callback with
   * the same host twice from different extractors.
   */
  fun put(
    key: String,
    providerName: String,
    links: List<StreamSource>,
    now: Long = System.currentTimeMillis()
  ) {
    if (links.isEmpty()) return
    val deduped = linkedMapOf<String, StreamSource>()
    links.forEach { link -> deduped.putIfAbsent(link.url ?: link.magnetUri ?: link.id, link) }
    prune(now)
    entries[key] = Entry(providerName, deduped.values.toList(), now)
  }

  fun invalidate(key: String) {
    entries.remove(key)
  }

  fun clear() = entries.clear()

  /** Number of provider/content pairs currently cached (including not-yet-pruned expired ones). */
  fun size(): Int = entries.size

  /** Drops expired entries and keeps the map under [MAX_ENTRIES] by evicting the oldest. */
  private fun prune(now: Long) {
    entries.entries.removeAll { (_, entry) -> now - entry.storedAt > TTL_MS }
    if (entries.size < MAX_ENTRIES) return
    // Drop the oldest entries until there is room for the one being written.
    entries.entries
      .sortedBy { it.value.storedAt }
      .take(entries.size - MAX_ENTRIES + 1)
      .forEach { (key, entry) -> entries.remove(key, entry) }
  }
}