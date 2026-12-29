package io.github.askairt.cineratv.model

enum class DiscoverSort(val label: String) {
  POPULAR("Popular"),
  RATING("Rating"),
  NEWEST("Newest"),
  TITLE("A-Z")
}

/** Client-side Discover filters applied to the loaded Cinemeta/provider page. */
object DiscoverFilters {
  /** Pseudo-genre chip that filters Cinemeta Drama catalog pages by production country. */
  const val ASIAN_DRAMA_GENRE = "Asian Drama"

  private val YEAR = Regex("""(?:19|20)\d{2}""")

  /**
   * Production countries Cinemeta reports for East and Southeast Asian dramas.
   * Matched case-insensitively against the comma-separated `country` field.
   */
  private val ASIAN_COUNTRIES = listOf(
    "south korea",
    "north korea",
    "korea",
    "japan",
    "china",
    "taiwan",
    "hong kong",
    "thailand",
    "philippines",
    "vietnam",
    "indonesia",
    "malaysia",
    "singapore",
    "myanmar",
    "cambodia",
    "laos",
    "mongolia",
    "macau",
    "macao",
    "brunei"
  )

  fun isAsianCountry(country: String): Boolean {
    val normalized = country.lowercase()
    if (normalized.isBlank()) return false
    return ASIAN_COUNTRIES.any { normalized.contains(it) }
  }

  /**
   * Asian dramas from Cinemeta Drama pages: items need a matching production
   * country, and animation is excluded so anime does not fill the grid.
   */
  fun filterAsianDrama(items: List<MediaItem>): List<MediaItem> =
    items.filter { item ->
      isAsianCountry(item.country) &&
        item.genres.none { it.equals("Animation", ignoreCase = true) }
    }

  fun yearOf(item: MediaItem): Int? =
    YEAR.find(item.releaseInfo)?.value?.toIntOrNull()

  fun ratingOf(item: MediaItem): Float =
    item.imdbRating.toFloatOrNull() ?: 0f

  /** True when every word of [query] appears in the title (Kids search). */
  fun matchesQuery(item: MediaItem, query: String): Boolean {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (words.isEmpty()) return true
    val title = item.title.lowercase()
    return words.all { title.contains(it) }
  }

  fun apply(
    items: List<MediaItem>,
    yearStart: Int?,
    yearEnd: Int?,
    minRating: Float?,
    sort: DiscoverSort
  ): List<MediaItem> {
    val filtered = items.filter { item ->
      val year = yearOf(item)
      val yearOk = when {
        yearStart == null && yearEnd == null -> true
        year == null -> false
        else -> year in (yearStart ?: Int.MIN_VALUE)..(yearEnd ?: Int.MAX_VALUE)
      }
      val ratingOk = minRating == null || ratingOf(item) >= minRating
      yearOk && ratingOk
    }
    return when (sort) {
      DiscoverSort.POPULAR -> filtered
      DiscoverSort.RATING -> filtered.sortedByDescending { ratingOf(it) }
      DiscoverSort.NEWEST -> filtered.sortedByDescending { yearOf(it) ?: 0 }
      DiscoverSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
    }
  }
}
