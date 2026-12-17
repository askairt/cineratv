package io.github.askairt.cineratv.data.provider

import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.SearchResponseList
import com.lagradost.cloudstream3.newMovieSearchResponse
import com.lagradost.cloudstream3.newSearchResponseList
import com.lagradost.cloudstream3.utils.Qualities
import io.github.askairt.cineratv.data.stream.StreamLens
import io.github.askairt.cineratv.data.stream.StreamPrefs
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the two halves of resolution that do not need the network: the
 * pixel-height -> badge mapping and the search-overload fallback.
 */
class CloudStreamResolverTest {

  // --- qualityLabel ---

  @Test
  fun `pixel heights map to the same labels the chips use`() {
    assertEquals("4K", CloudStreamResolver.qualityLabel(Qualities.P2160.value))
    assertEquals("1440p", CloudStreamResolver.qualityLabel(Qualities.P1440.value))
    assertEquals("1080p", CloudStreamResolver.qualityLabel(Qualities.P1080.value))
    assertEquals("720p", CloudStreamResolver.qualityLabel(Qualities.P720.value))
    assertEquals("480p", CloudStreamResolver.qualityLabel(Qualities.P480.value))
    assertEquals("360p", CloudStreamResolver.qualityLabel(Qualities.P360.value))
    assertEquals("240p", CloudStreamResolver.qualityLabel(Qualities.P240.value))
    assertEquals("144p", CloudStreamResolver.qualityLabel(Qualities.P144.value))
  }

  @Test
  fun `every provider badge is one of the unified quality labels`() {
    val labels = listOf(
      Qualities.P2160, Qualities.P1440, Qualities.P1080, Qualities.P720,
      Qualities.P480, Qualities.P360, Qualities.P240, Qualities.P144
    ).map { CloudStreamResolver.qualityLabel(it.value) }

    labels.forEach { label ->
      assertTrue(label, label in StreamPrefs.ALL_QUALITIES)
      assertEquals(label, StreamLens.qualityLabelOf(label))
    }
  }

  @Test
  fun `unknown and auto qualities produce no badge`() {
    // 400 is Qualities.Unknown, 0 is "Auto": neither is a selectable quality.
    assertEquals("", CloudStreamResolver.qualityLabel(Qualities.Unknown.value))
    assertEquals("", CloudStreamResolver.qualityLabel(400))
    assertEquals("", CloudStreamResolver.qualityLabel(0))
  }

  @Test
  fun `hdr in the link name is folded into the badge`() {
    assertEquals(
      "4K HDR",
      CloudStreamResolver.qualityLabel(Qualities.P2160.value, "Dune.2021.2160p.HDR10.WEB-DL.mkv")
    )
    assertEquals("1080p HDR", CloudStreamResolver.qualityLabel(1080, "Dune 1080p HDR"))
    assertEquals(
      "1080p HDR",
      CloudStreamResolver.qualityLabel(1080, "Dune.2021.1080p.Dolby Vision.mkv")
    )
    assertEquals("HDR", CloudStreamResolver.qualityLabel(Qualities.Unknown.value, "Dune HDR"))
  }

  @Test
  fun `hdr detection does not fire on unrelated tags`() {
    assertEquals("1080p", CloudStreamResolver.qualityLabel(1080, "Dune.2021.1080p.WEB-DL.x264"))
    assertEquals("720p", CloudStreamResolver.qualityLabel(720, "Dune 720p BluRay"))
    assertEquals("4K", CloudStreamResolver.qualityLabel(2160, "Dune.DVDRip"))
  }

  // --- searchCandidates ---

  @Test
  fun `paginated search is used and the flat overload is never queried`() = runTest {
    val api = FakeApi()
    val hit = api.movie("Dune", "https://provider.example/dune")
    api.paginatedResult = { newSearchResponseList(listOf(hit)) }

    val result = CloudStreamResolver.searchCandidates(api, "Dune")

    assertEquals(listOf<SearchResponse>(hit), result)
    assertEquals(1, api.paginatedCalls)
    assertEquals(0, api.flatCalls)
  }

  @Test
  fun `an empty but successful page does not trigger the flat fallback`() = runTest {
    val api = FakeApi()
    api.paginatedResult = { newSearchResponseList(emptyList()) }
    api.flatResult = { listOf(api.movie("Dune", "https://provider.example/dune")) }

    val result = CloudStreamResolver.searchCandidates(api, "Dune")

    // The old code retried the flat search here, doubling the network cost for
    // every provider that legitimately answers "nothing".
    assertTrue(result.isEmpty())
    assertEquals(1, api.paginatedCalls)
    assertEquals(0, api.flatCalls)
  }

  @Test
  fun `an unsupported paginated overload falls back to the flat one`() = runTest {
    val api = FakeApi()
    api.paginatedResult = { throw NotImplementedError() }
    val hit = api.movie("Dune", "https://provider.example/dune")
    api.flatResult = { listOf(hit) }

    val result = CloudStreamResolver.searchCandidates(api, "Dune")

    assertEquals(listOf<SearchResponse>(hit), result)
    assertEquals(1, api.paginatedCalls)
    assertEquals(1, api.flatCalls)
  }

  @Test
  fun `a null paginated answer is final and does not repeat the search`() = runTest {
    val api = FakeApi()
    // The base class' paginated form delegates to the flat one, so a null answer
    // already *is* the flat overload's verdict; retrying it would be a duplicate.
    api.paginatedResult = { null }
    api.flatResult = { listOf(api.movie("Dune", "https://provider.example/dune")) }

    val result = CloudStreamResolver.searchCandidates(api, "Dune")

    assertTrue(result.isEmpty())
    assertEquals(1, api.paginatedCalls)
    assertEquals(0, api.flatCalls)
  }

  @Test
  fun `a provider that answers nothing on either overload yields an empty list`() = runTest {
    val api = FakeApi()
    api.paginatedResult = { throw NotImplementedError() }
    api.flatResult = { null }

    assertTrue(CloudStreamResolver.searchCandidates(api, "Dune").isEmpty())
    assertEquals(1, api.paginatedCalls)
    assertEquals(1, api.flatCalls)
  }

  /**
   * Both overloads are overridden on purpose: the real base class' paginated
   * form delegates to the flat one, which would hide a duplicate call.
   */
  private class FakeApi : MainAPI() {
    var paginatedResult: (() -> SearchResponseList?)? = null
    var flatResult: (() -> List<SearchResponse>?)? = null

    var paginatedCalls = 0
      private set
    var flatCalls = 0
      private set

    override suspend fun search(query: String, page: Int): SearchResponseList? {
      paginatedCalls++
      return paginatedResult?.invoke()
    }

    override suspend fun search(query: String): List<SearchResponse>? {
      flatCalls++
      return flatResult?.invoke()
    }

    fun movie(name: String, url: String): SearchResponse =
      newMovieSearchResponse(name, url)
  }
}
