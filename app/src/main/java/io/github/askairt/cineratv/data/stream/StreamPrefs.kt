package io.github.askairt.cineratv.data.stream

import android.content.Context

/**
 * User-tuned limits for the stream picker.
 *
 * A single torrent addon can answer with hundreds of releases for one title, and
 * the picker is unusable at that size. These are applied when sources are
 * collected, not when rows are drawn, so the expensive part (Compose a 250-row
 * list) never happens.
 *
 * The quality allow-list is deliberately shared: it is the only quality control
 * in the app and governs both Stremio/torrent addons and CloudStream extension
 * providers. There used to be a second, inverted provider blacklist; two opposite
 * controls for one user-facing concept meant a link could be allowed by one and
 * hidden by the other. It is gone.
 */
object StreamPrefs {
  internal const val PREFS_NAME = "cinera_stream_prefs"
  internal const val KEY_QUALITIES = "allowed_qualities"
  private const val KEY_PER_QUALITY = "max_per_quality"
  private const val KEY_SORT = "sort_order"

  /**
   * Key of the retired CloudStream provider exclusion list. Read once so an
   * existing blacklist is folded into the unified allow-list instead of being
   * silently ignored.
   */
  internal const val LEGACY_KEY_EXCLUDED_PROVIDER_QUALITIES = "excluded_provider_qualities"

  /** One-shot guard: the migration must never re-enable a later user choice. */
  private const val KEY_QUALITY_MIGRATION_DONE = "quality_migration_v2_done"

  /** Labels the previous (torrent-only) allow-list could contain. */
  private val LEGACY_QUALITIES = setOf("4K", "1080p", "720p", "480p", "HLS", "HD")

  /**
   * Every quality label either source family can emit, highest first.
   *
   * Torrent/Stremio addons badge their links with 4K/1080p/720p/480p and fall
   * back to HLS or HD. CloudStream providers report a pixel height, which maps to
   * the same labels plus 1440p, 360p, 240p and 144p. One list means one set of
   * chips and one filter: whatever the user enables is what both source kinds
   * obey.
   */
  val ALL_QUALITIES = listOf(
    "4K", "1440p", "1080p", "720p", "480p", "360p", "240p", "144p", "HLS", "HD"
  )

  const val MIN_PER_QUALITY = 1
  const val MAX_PER_QUALITY = 50

  private var appContext: Context? = null

  fun attach(context: Context) {
    appContext = context.applicationContext
    migrateQualityPreferences()
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  /**
   * Brings the old torrent-only quality settings forward into the unified model.
   *
   * Two things can be in storage from the previous version:
   * - an allow-list over the old torrent labels (4K/1080p/720p/480p/HLS/HD),
   *   which would otherwise hide every CloudStream-only label (1440p, 360p,
   *   240p, 144p) that the user was never offered;
   * - the provider blacklist, expressed as "qualities to hide", which is now
   *   folded into that allow-list so the user's intent survives.
   *
   * Guarded by a one-shot flag: re-running it would resurrect a CloudStream
   * quality the user deliberately disabled *after* upgrading.
   */
  private fun migrateQualityPreferences() {
    val store = prefs() ?: return
    if (store.getBoolean(KEY_QUALITY_MIGRATION_DONE, false)) return

    val legacyExcluded = store.getStringSet(LEGACY_KEY_EXCLUDED_PROVIDER_QUALITIES, null)
    val stored = store.getStringSet(KEY_QUALITIES, null)

    var next = stored
    if (!stored.isNullOrEmpty()) {
      // Old labels the user removed stay removed; only labels the old build
      // could not offer are introduced.
      next = stored + (ALL_QUALITIES.toSet() - LEGACY_QUALITIES)
    }
    if (legacyExcluded != null) {
      val base = if (next.isNullOrEmpty()) ALL_QUALITIES.toSet() else next
      next = base - legacyExcluded
    }

    val editor = store.edit().putBoolean(KEY_QUALITY_MIGRATION_DONE, true)
    if (legacyExcluded != null) {
      editor.remove(LEGACY_KEY_EXCLUDED_PROVIDER_QUALITIES)
    }
    if (next != null && next != stored) {
      editor.putStringSet(KEY_QUALITIES, next)
    }
    editor.apply()
  }

  /**
   * Empty means "no restriction". Stored as a set so a future quality label does
   * not silently get filtered out for users who never touched the setting.
   */
  fun allowedQualities(): Set<String>? {
    val stored = prefs()?.getStringSet(KEY_QUALITIES, null) ?: return null
    return stored.ifEmpty { null }
  }

  /** What the UI shows as ticked: the stored allow-list, or every quality. */
  fun effectiveAllowedQualities(): Set<String> =
    allowedQualities() ?: ALL_QUALITIES.toSet()

  fun setAllowedQualities(qualities: Set<String>) {
    prefs()?.edit()?.putStringSet(KEY_QUALITIES, qualities.toSet())?.apply()
  }

  fun toggleQuality(quality: String, enabled: Boolean) {
    val current = effectiveAllowedQualities().toMutableSet()
    if (enabled) current.add(quality) else current.remove(quality)
    setAllowedQualities(current)
  }

  /** 0 means unlimited. */
  fun maxPerQuality(): Int = prefs()?.getInt(KEY_PER_QUALITY, 0) ?: 0

  fun setMaxPerQuality(value: Int) {
    val clamped = value.coerceIn(0, MAX_PER_QUALITY)
    prefs()?.edit()?.putInt(KEY_PER_QUALITY, clamped)?.apply()
  }

  fun sortOrder(): StreamSortOrder =
    StreamSortOrder.entries.firstOrNull { it.name == prefs()?.getString(KEY_SORT, null) }
      ?: StreamSortOrder.QUALITY

  fun setSortOrder(order: StreamSortOrder) {
    prefs()?.edit()?.putString(KEY_SORT, order.name)?.apply()
  }
}

enum class StreamSortOrder(val label: String) {
  QUALITY("Quality"),
  SEEDERS("Seeders"),
  SOURCE("Source");

  fun next(): StreamSortOrder = entries[(ordinal + 1) % entries.size]
}
