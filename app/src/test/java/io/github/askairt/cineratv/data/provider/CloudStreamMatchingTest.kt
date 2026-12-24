package io.github.askairt.cineratv.data.provider

import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.TvType
import com.lagradost.cloudstream3.newMovieLoadResponse
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import kotlinx.coroutines.test.runTest
import io.github.askairt.cineratv.model.ProviderOutcome
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Provider search results routinely contain sequels, remakes and titles that
 * merely share a prefix ("Up" / "Up in the Air"). A year match alone must never
 * let a different film win over the exact title.
 */
class CloudStreamMatchingTest {

  @Before
  fun setUp() = LinkCache.clear()

  @After
  fun tearDown() = LinkCache.clear()

  @Test
  fun `an exact year on another title cannot beat the exact title`() = runTest {
    val api = FakeApi()
    api.entries = listOf(
      api.movieSearch("Up", "https://provider.example/up") to
        api.movieLoad("Up", "https://provider.example/up", year = null, dataUrl = "https://cdn.example/up.mp4"),
      api.movieSearch("Up in the Air", "https://provider.example/up-in-the-air") to
        api.movieLoad(
          "Up in the Air",
          "https://provider.example/up-in-the-air",
          year = 2009,
          dataUrl = "https://cdn.example/up-in-the-air.mp4"
        )
    )

    val result = resolve(api, "Up", "2009")

    assertEquals(listOf("https://cdn.example/up.mp4"), result.mapNotNull { it.url })
    assertEquals(listOf("https://provider.example/up"), api.loaded)
  }

  @Test
  fun `a sequel with matching year metadata cannot replace the original`() = runTest {
    val api = FakeApi()
    api.entries = listOf(
      api.movieSearch("Home Alone 4", "https://provider.example/ha4") to
        api.movieLoad(
          "Home Alone 4",
          "https://provider.example/ha4",
          year = 1990,
          dataUrl = "https://cdn.example/ha4.mp4"
        ),
      api.movieSearch("Home Alone", "https://provider.example/ha") to
        api.movieLoad(
          "Home Alone",
          "https://provider.example/ha",
          year = null,
          dataUrl = "https://cdn.example/home-alone.mp4"
        )
    )

    val result = resolve(api, "Home Alone", "1990")

    assertEquals(listOf("https://cdn.example/home-alone.mp4"), result.mapNotNull { it.url })
    assertEquals(listOf("https://provider.example/ha"), api.loaded)
  }

  @Test
  fun `a provider page whose own title is a sequel is rejected`() = runTest {
    val api = FakeApi()
    api.entries = listOf(
      api.movieSearch("Home Alone", "https://provider.example/mislabeled") to
        api.movieLoad(
          "Home Alone 4",
          "https://provider.example/mislabeled",
          year = 1990,
          dataUrl = "https://cdn.example/ha4.mp4"
        )
    )

    val result = resolve(api, "Home Alone", "1990")

    assertTrue(result.isEmpty())
  }

  @Test
  fun `a trailing release year in the provider title is ignored`() = runTest {
    val api = FakeApi()
    api.entries = listOf(
      api.movieSearch("Home Alone (1990)", "https://provider.example/ha") to
        api.movieLoad(
          "Home Alone",
          "https://provider.example/ha",
          year = 1990,
          dataUrl = "https://cdn.example/home-alone.mp4"
        )
    )

    val result = resolve(api, "Home Alone", "1990")

    assertEquals(listOf("https://cdn.example/home-alone.mp4"), result.mapNotNull { it.url })
  }

  @Test
  fun `year and dubbing suffixes in Dubbindo-style titles still match`() = runTest {
    val api = FakeApi()
    api.entries = listOf(
      api.movieSearch(
        "Home Alone 4: Taking Back the House (2002) Dubbing Indonesia",
        "https://provider.example/ha4"
      ) to api.movieLoad(
        "Home Alone 4: Taking Back the House (2002) Dubbing Indonesia",
        "https://provider.example/ha4",
        year = 2002,
        dataUrl = "https://cdn.example/ha4.mp4"
      ),
      api.movieSearch(
        "Home Alone (1990) Dubbing Indonesia",
        "https://provider.example/ha"
      ) to api.movieLoad(
        "Home Alone (1990) Dubbing Indonesia",
        "https://provider.example/ha",
        year = 1990,
        dataUrl = "https://cdn.example/home-alone.mp4"
      )
    )

    val result = resolve(api, "Home Alone", "1990")

    assertEquals(listOf("https://cdn.example/home-alone.mp4"), result.mapNotNull { it.url })
    assertEquals(listOf("https://provider.example/ha"), api.loaded)
  }

  @Test
  fun `empty search result reports no search results`() = runTest {
    val api = FakeApi()
    val resolution = resolveWithReport(api, "Home Alone", "1990")
    assertEquals(ProviderOutcome.NO_SEARCH_RESULTS, resolution.report.outcome)
    assertTrue(resolution.report.message.contains("no results", ignoreCase = true))
  }

  @Test
  fun `mismatched search results report no title match`() = runTest {
    val api = FakeApi()
    api.entries = listOf(
      api.movieSearch("Up in the Air", "https://provider.example/up-in-the-air") to
        api.movieLoad(
          "Up in the Air",
          "https://provider.example/up-in-the-air",
          year = 2009,
          dataUrl = "https://cdn.example/up-in-the-air.mp4"
        )
    )
    val resolution = resolveWithReport(api, "Up", "2009")
    assertEquals(ProviderOutcome.NO_MATCH, resolution.report.outcome)
    assertTrue(resolution.report.message.contains("none matched", ignoreCase = true))
  }

  @Test
  fun `matching title with no extractor links reports no playable links`() = runTest {
    val api = FakeApi()
    api.emitLinks = false
    api.entries = listOf(
      api.movieSearch("Home Alone", "https://provider.example/ha") to
        api.movieLoad(
          "Home Alone",
          "https://provider.example/ha",
          year = 1990,
          dataUrl = "https://cdn.example/home-alone.mp4"
        )
    )
    val resolution = resolveWithReport(api, "Home Alone", "1990")
    assertEquals(ProviderOutcome.NO_LINKS, resolution.report.outcome)
    assertEquals("Home Alone", resolution.report.matchedTitle)
    assertEquals(1990, resolution.report.matchedYear)
  }

  @Test
  fun `successful resolution reports matched title year and link count`() = runTest {
    val api = FakeApi()
    api.entries = listOf(
      api.movieSearch("Home Alone (1990) Dubbing Indonesia", "https://provider.example/ha") to
        api.movieLoad(
          "Home Alone (1990) Dubbing Indonesia",
          "https://provider.example/ha",
          year = 1990,
          dataUrl = "https://cdn.example/home-alone.mp4"
        )
    )
    val resolution = resolveWithReport(api, "Home Alone", "1990")
    assertEquals(ProviderOutcome.SUCCESS, resolution.report.outcome)
    assertEquals("Home Alone (1990) Dubbing Indonesia", resolution.report.matchedTitle)
    assertEquals(1990, resolution.report.matchedYear)
    assertEquals(1, resolution.report.resultCount)
  }

  private suspend fun resolve(
    api: FakeApi,
    title: String,
    year: String
  ): List<io.github.askairt.cineratv.model.StreamSource> =
    CloudStreamResolver.resolveOneProgressively(
      api = api,
      title = title,
      year = year,
      isSeries = false,
      season = null,
      episode = null
  ) { }

  private suspend fun resolveWithReport(
    api: FakeApi,
    title: String,
    year: String
  ) = CloudStreamResolver.resolveOneWithReport(
    api = api,
    title = title,
    year = year,
    isSeries = false,
    season = null,
    episode = null
  ) { }

  private class FakeApi : MainAPI() {
    override var name: String = "FakeProvider"

    var entries: List<Pair<SearchResponse, LoadResponse>> = emptyList()
    var emitLinks: Boolean = true
    val loaded = mutableListOf<String>()

    fun movieSearch(name: String, url: String): SearchResponse =
      newMovieSearchResponse(name, url)

    suspend fun movieLoad(
      name: String,
      url: String,
      year: Int?,
      dataUrl: String
    ): LoadResponse = newMovieLoadResponse(
      name = name,
      url = url,
      type = TvType.Movie,
      dataUrl = dataUrl
    ) {
      this.year = year
    }

    override suspend fun search(query: String, page: Int): SearchResponseList? =
      newSearchResponseList(entries.map { it.first })

    override suspend fun load(url: String): LoadResponse? {
      loaded += url
      return entries.firstOrNull { it.first.url == url }?.second
    }

    override suspend fun loadLinks(
      data: String,
      isCasting: Boolean,
      subtitleCallback: (SubtitleFile) -> Unit,
      callback: (ExtractorLink) -> Unit
    ): Boolean {
      if (emitLinks) {
        callback(
          newExtractorLink(
            source = "VidCloud",
            name = "1080p",
            url = data,
            type = ExtractorLinkType.VIDEO
          ) {
            quality = Qualities.P1080.value
          }
        )
      }
      return true
    }
  }
}
