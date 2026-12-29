package io.github.askairt.cineratv.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscoverFiltersTest {

  private fun item(
    id: String,
    title: String = id,
    releaseInfo: String = "",
    rating: String = ""
  ) = MediaItem(
    id = id,
    type = MediaType.MOVIE,
    title = title,
    releaseInfo = releaseInfo,
    imdbRating = rating
  )

  private val items = listOf(
    item("a", "Alpha", "1990", "7.8"),
    item("b", "Beta", "2009", "8.4"),
    item("c", "Gamma", "2015–2020", "6.5"),
    item("d", "Delta", "", "")
  )

  @Test
  fun `release year is parsed from year and year-range strings`() {
    assertEquals(1990, DiscoverFilters.yearOf(items[0]))
    assertEquals(2015, DiscoverFilters.yearOf(items[2]))
    assertEquals(null, DiscoverFilters.yearOf(items[3]))
  }

  @Test
  fun `year range keeps only matching titles`() {
    val result = DiscoverFilters.apply(
      items = items,
      yearStart = 2000,
      yearEnd = 2009,
      minRating = null,
      sort = DiscoverSort.POPULAR
    )
    assertEquals(listOf("b"), result.map { it.id })
  }

  @Test
  fun `rating filter excludes low-rated and unknown ratings`() {
    val result = DiscoverFilters.apply(
      items = items,
      yearStart = null,
      yearEnd = null,
      minRating = 7f,
      sort = DiscoverSort.POPULAR
    )
    assertEquals(listOf("a", "b"), result.map { it.id })
  }

  @Test
  fun `newest sort orders by parsed year`() {
    val result = DiscoverFilters.apply(
      items = items,
      yearStart = null,
      yearEnd = null,
      minRating = null,
      sort = DiscoverSort.NEWEST
    )
    assertEquals(listOf("c", "b", "a", "d"), result.map { it.id })
  }

  @Test
  fun `rating sort orders by score`() {
    val result = DiscoverFilters.apply(
      items = items,
      yearStart = null,
      yearEnd = null,
      minRating = null,
      sort = DiscoverSort.RATING
    )
    assertEquals(listOf("b", "a", "c", "d"), result.map { it.id })
  }

  @Test
  fun `kids search matches all query words in the title`() {
    assertTrue(DiscoverFilters.matchesQuery(items[0], "alpha"))
    assertTrue(DiscoverFilters.matchesQuery(items[0], "ALPHA"))
    assertFalse(DiscoverFilters.matchesQuery(items[0], "alpha beta"))
    assertTrue(DiscoverFilters.matchesQuery(items[0], "  "))
  }

  @Test
  fun `asian country detection matches multi-country strings`() {
    assertTrue(DiscoverFilters.isAsianCountry("South Korea"))
    assertTrue(DiscoverFilters.isAsianCountry("United States, Japan"))
    assertTrue(DiscoverFilters.isAsianCountry("Hong Kong"))
    assertFalse(DiscoverFilters.isAsianCountry("United States, United Kingdom"))
    assertFalse(DiscoverFilters.isAsianCountry(""))
  }

  @Test
  fun `asian drama filter keeps asian titles and drops animation`() {
    val korean = MediaItem(
      id = "k1",
      type = MediaType.SERIES,
      title = "Crash Landing on You",
      country = "South Korea",
      genres = listOf("Drama", "Romance")
    )
    val anime = MediaItem(
      id = "a1",
      type = MediaType.SERIES,
      title = "Anime",
      country = "Japan",
      genres = listOf("Animation", "Drama")
    )
    val western = MediaItem(
      id = "w1",
      type = MediaType.SERIES,
      title = "Western",
      country = "United States",
      genres = listOf("Drama")
    )
    val result = DiscoverFilters.filterAsianDrama(listOf(korean, anime, western))
    assertEquals(listOf("k1"), result.map { it.id })
  }
}
