package io.github.askairt.cineratv.data.provider

import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Covers the incremental half of provider resolution: a link must reach the UI
 * while the provider is still extracting the next one, and a second resolution
 * of the same title/episode must be served from memory.
 */
class CloudStreamProgressiveTest {

  @Before
  fun setUp() = LinkCache.clear()

  @After
  fun tearDown() = LinkCache.clear()

  private suspend fun link(url: String): ExtractorLink =
    newExtractorLink(
      source = "VidCloud",
      name = "1080p",
      url = url,
      type = ExtractorLinkType.VIDEO
    ) {
      quality = Qualities.P1080.value
    }

  @Test
  fun `each link is delivered before loadLinks returns`() = runTest {
    val api = FakeApi()
    val emitted = mutableListOf<String>()
    var emittedWhenSecondStarted = -1
    api.emitLinks = { callback ->
      callback(link("https://cdn.example/a.mp4"))
      emittedWhenSecondStarted = emitted.size
      callback(link("https://cdn.example/b.mp4"))
    }

    val result = CloudStreamResolver.resolveOneProgressively(
      api = api,
      title = "Dune",
      year = "2021",
      isSeries = false,
      season = null,
      episode = null
    ) { source -> emitted += source.url.orEmpty() }

    // The first link was already handed to the picker while `loadLinks` was
    // still running: that is what makes the Watch page feel instant.
    assertEquals(1, emittedWhenSecondStarted)
    assertEquals(
      listOf("https://cdn.example/a.mp4", "https://cdn.example/b.mp4"),
      emitted
    )
    assertEquals(emitted, result.mapNotNull { it.url })
  }

  @Test
  fun `a resolved set is replayed from the cache without searching again`() = runTest {
    val api = FakeApi()
    api.emitLinks = { callback ->
      callback(link("https://cdn.example/a.mp4"))
      callback(link("https://cdn.example/b.mp4"))
    }

    CloudStreamResolver.resolveOneProgressively(
      api, "Dune", "2021", false, null, null
    ) { }
    assertEquals(1, api.searchCalls)
    assertEquals(1, api.loadLinksCalls)

    val replay = mutableListOf<String>()
    val result = CloudStreamResolver.resolveOneProgressively(
      api, "Dune", "2021", false, null, null
    ) { source -> replay += source.url.orEmpty() }

    // No second search or scrape: the links came straight out of LinkCache.
    assertEquals(1, api.searchCalls)
    assertEquals(1, api.loadLinksCalls)
    assertEquals(listOf("https://cdn.example/a.mp4", "https://cdn.example/b.mp4"), replay)
    assertEquals(2, result.size)
    assertEquals(1, LinkCache.size())
  }

  @Test
  fun `duplicate callbacks for one url surface and cache once`() = runTest {
    val api = FakeApi()
    api.emitLinks = { callback ->
      callback(link("https://cdn.example/a.mp4"))
      callback(link("https://cdn.example/a.mp4"))
    }

    val emitted = mutableListOf<String>()
    CloudStreamResolver.resolveOneProgressively(
      api, "Dune", "2021", false, null, null
    ) { source -> emitted += source.url.orEmpty() }

    assertEquals(listOf("https://cdn.example/a.mp4"), emitted)
    assertEquals(1, LinkCache.size())
  }

  @Test
  fun `different episodes of one series do not share a cache entry`() = runTest {
    val api = FakeApi()
    api.emitLinks = { callback -> callback(link("https://cdn.example/s1e1.mp4")) }

    CloudStreamResolver.resolveOneProgressively(
      api, "Dune", "2021", true, 1, 1
    ) { }
    api.emitLinks = { callback -> callback(link("https://cdn.example/s1e2.mp4")) }
    val second = CloudStreamResolver.resolveOneProgressively(
      api, "Dune", "2021", true, 1, 2
    ) { }

    assertEquals(2, api.searchCalls)
    assertEquals(2, LinkCache.size())
    assertEquals("https://cdn.example/s1e2.mp4", second.single().url)
  }

  @Test
  fun `a provider that answers nothing is not cached`() = runTest {
    val api = FakeApi()
    api.emitLinks = { }

    val result = CloudStreamResolver.resolveOneProgressively(
      api, "Dune", "2021", false, null, null
    ) { }

    assertTrue(result.isEmpty())
    assertEquals(0, LinkCache.size())
  }

  private class FakeApi : MainAPI() {
    override var name: String = "FakeProvider"

    var searchCalls = 0
      private set
    var loadCalls = 0
      private set
    var loadLinksCalls = 0
      private set

    var emitLinks: suspend ((ExtractorLink) -> Unit) -> Unit = { }

    override suspend fun search(query: String, page: Int): SearchResponseList? {
      searchCalls++
      return newSearchResponseList(
        listOf(newMovieSearchResponse("Dune", "https://provider.example/dune"))
      )
    }

    override suspend fun load(url: String): LoadResponse? {
      loadCalls++
      return newMovieLoadResponse(
        name = "Dune",
        url = url,
        type = TvType.Movie,
        dataUrl = "https://provider.example/embed"
      )
    }

    override suspend fun loadLinks(
      data: String,
      isCasting: Boolean,
      subtitleCallback: (SubtitleFile) -> Unit,
      callback: (ExtractorLink) -> Unit
    ): Boolean {
      loadLinksCalls++
      emitLinks(callback)
      return true
    }
  }
}