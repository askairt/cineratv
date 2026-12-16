package io.github.askairt.cineratv.data.stream

import android.content.Context

/**
 * User-tuned limits for the stream picker.
 *
 * A single torrent addon can answer with hundreds of releases for one title, and
 * the picker is unusable at that size. These are applied when sources are
 * collected, not when rows are drawn, so the expensive part (Compose a 250-row
 * list) never happens.
 */
object StreamPrefs {
  private const val PREFS = "cinera_stream_prefs"
  private const val KEY_QUALITIES = "allowed_qualities"
  private const val KEY_PER_QUALITY = "max_per_quality"
  private const val KEY_SORT = "sort_order"

  /** Highest first; also the display order of the quality chips. */
  val ALL_QUALITIES = listOf("4K", "1080p", "720p", "480p", "HLS", "HD")

  const val MIN_PER_QUALITY = 1
  const val MAX_PER_QUALITY = 50

  private var appContext: Context? = null

  fun attach(context: Context) {
    appContext = context.applicationContext
  }

  private fun prefs(): android.content.SharedPreferences? =
    appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

  /**
   * Empty means "no restriction". Stored as a set so a future quality label does
   * not silently get filtered out for users who never touched the setting.
   */
  fun allowedQualities(): Set<String>? {
    val stored = prefs()?.getStringSet(KEY_QUALITIES, null) ?: return null
    return stored.ifEmpty { null }
  }

  fun setAllowedQualities(qualities: Set<String>) {
    prefs()?.edit()?.putStringSet(KEY_QUALITIES, qualities.toSet())?.apply()
  }

  fun toggleQuality(quality: String, enabled: Boolean) {
    val current = (allowedQualities() ?: ALL_QUALITIES.toSet()).toMutableSet()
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
