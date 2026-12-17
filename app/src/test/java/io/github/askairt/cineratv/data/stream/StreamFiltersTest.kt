package io.github.askairt.cineratv.data.stream

import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Watch Source page derives its tabs and its provider selector from the
 * loaded result set, so these helpers are where "dynamic filters" actually live.
 */
class StreamFiltersTest {

  @Test
  fun `providers are the distinct sources present, alphabetically`() {
    val streams = listOf(
      providerLink("p1", "Streamplay", "1080p"),
      providerLink("p2", "Torrentio", "1080p"),
      providerLink("p3", "Streamplay", "720p"),
      directFile("d1"),
      directFile("d2").copy(addonName = "")
    )

    assertEquals(
      listOf("Open Cinema", "Streamplay", "Torrentio", StreamFilters.UNKNOWN_SOURCE),
      StreamFilters.availableProviders(streams)
    )
  }

  @Test
  fun `quality tabs follow the unified order and only present qualities`() {
    val streams = listOf(
      torrent("t4k", "4K"),
      providerLink("p14", "ProviderA", "1440p"),
      torrent("t1080", "1080p HDR"),
      torrent("t720", "720p"),
      torrent("t480", "480p"),
      torrent("tUnknown", "")
    )

    assertEquals(
      listOf("4K", "1440p", "1080p", "720p", "480p"),
      StreamFilters.availableQualities(streams, allowedQualities = null)
    )
  }

  @Test
  fun `quality tabs respect the enabled allow-list`() {
    val streams = listOf(
      torrent("t4k", "4K"),
      providerLink("p14", "ProviderA", "1440p"),
      torrent("t720", "720p")
    )

    assertEquals(
      listOf("4K", "720p"),
      StreamFilters.availableQualities(streams, allowedQualities = setOf("4K", "720p"))
    )
    // An empty allow-list means "nothing restricted", not "nothing enabled".
    assertEquals(
      listOf("4K", "1440p", "720p"),
      StreamFilters.availableQualities(streams, allowedQualities = emptySet())
    )
  }

  @Test
  fun `filtering by quality keeps only that quality`() {
    val streams = listOf(
      torrent("t4k", "4K"),
      providerLink("p1080", "ProviderA", "1080p HDR"),
      torrent("t1080", "1080p"),
      torrent("tUnknown", "")
    )

    assertEquals(
      listOf("p1080", "t1080"),
      StreamFilters.filter(streams, quality = "1080p").map { it.id }.sorted()
    )
  }

  @Test
  fun `filtering by provider keeps only that source`() {
    val streams = listOf(
      providerLink("p1", "Streamplay", "1080p"),
      providerLink("p2", "Torrentio", "1080p"),
      torrent("t1", "1080p")
    )

    assertEquals(
      listOf("p2", "t1"),
      StreamFilters.filter(streams, provider = "Torrentio").map { it.id }.sorted()
    )
  }

  @Test
  fun `quality and provider filters combine`() {
    val streams = listOf(
      providerLink("p1", "Streamplay", "1080p"),
      providerLink("p2", "Streamplay", "720p"),
      providerLink("p3", "Torrentio", "720p")
    )

    assertEquals(
      listOf("p2"),
      StreamFilters.filter(streams, quality = "720p", provider = "Streamplay").map { it.id }
    )
  }

  @Test
  fun `a result set with no quality badges offers no quality tabs`() {
    val streams = listOf(torrent("t1", ""), torrent("t2", "unknown"))
    assertTrue(StreamFilters.availableQualities(streams, allowedQualities = null).isEmpty())
  }

  private fun torrent(id: String, badge: String): StreamSource = StreamSource(
    id = id,
    title = id,
    description = "",
    addonName = "Torrentio",
    kind = StreamKind.MAGNET_OR_TORRENT,
    magnetUri = "magnet:?xt=urn:btih:$id",
    qualityBadge = badge
  )

  private fun providerLink(
    id: String,
    provider: String,
    badge: String
  ): StreamSource = StreamSource(
    id = id,
    title = id,
    description = "",
    addonName = provider,
    kind = StreamKind.DIRECT_HTTP,
    url = "https://cdn.example/$id.mp4",
    qualityBadge = badge,
    providerName = provider
  )

  private fun directFile(id: String): StreamSource = StreamSource(
    id = id,
    title = id,
    description = "",
    addonName = "Open Cinema",
    kind = StreamKind.DIRECT_HTTP,
    url = "https://cdn.example/$id.mp4"
  )
}