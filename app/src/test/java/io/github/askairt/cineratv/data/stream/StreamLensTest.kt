package io.github.askairt.cineratv.data.stream

import io.github.askairt.cineratv.model.StreamKind
import io.github.askairt.cineratv.model.StreamSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamLensTest {

  // --- unified quality allow-list ---

  @Test
  fun `qualities outside the unified allow-list are dropped from torrents`() {
    val streams = listOf(
      torrent("t1080", "1080p"),
      torrent("t480", "480p"),
      providerLink("p480", "ProviderA", "480p"),
      guideLink("g1")
    )

    val result = StreamLens.apply(
      streams = streams,
      allowedQualities = setOf("1080p"),
      maxPerQuality = 0,
      order = StreamSortOrder.QUALITY
    )

    // One list now governs both source families. Guide links carry no quality
    // and are never hidden by it (they are separated from the picker elsewhere).
    assertEquals(listOf("t1080", "g1"), result.map { it.id })
  }

  @Test
  fun `the same allow-list filters torrent and provider links alike`() {
    val streams = listOf(
      torrent("t4k", "4K"),
      providerLink("p4k", "ProviderA", "4K"),
      torrent("t720", "720p"),
      providerLink("p720", "ProviderB", "720p")
    )

    val result = StreamLens.apply(
      streams, allowedQualities = setOf("720p"), maxPerQuality = 0,
      order = StreamSortOrder.QUALITY
    )

    assertEquals(listOf("t720", "p720"), result.map { it.id })
  }

  @Test
  fun `a null or empty allow-list hides nothing`() {
    val streams = listOf(providerLink("p480", "ProviderA", "480p"), torrent("t480", "480p"))

    assertEquals(
      listOf("p480", "t480"),
      StreamLens.apply(
        streams, allowedQualities = null, maxPerQuality = 0,
        order = StreamSortOrder.QUALITY
      ).map { it.id }.sorted()
    )
    assertEquals(
      2,
      StreamLens.apply(
        streams, allowedQualities = emptySet(), maxPerQuality = 0,
        order = StreamSortOrder.QUALITY
      ).size
    )
  }

  @Test
  fun `an HDR provider badge follows the quality it is in`() {
    val streams = listOf(
      providerLink("hdr1080", "ProviderA", "1080p HDR"),
      providerLink("sdr1080", "ProviderA", "1080p"),
      providerLink("hdr4k", "ProviderA", "4K HDR")
    )

    val result = StreamLens.apply(
      streams, allowedQualities = setOf("4K"), maxPerQuality = 0,
      order = StreamSortOrder.QUALITY
    )

    assertEquals(listOf("hdr4k"), result.map { it.id })
  }

  @Test
  fun `links without a comparable quality are never hidden`() {
    val streams = listOf(
      providerLink("pUnknown", "ProviderA", ""),
      directFile("d1", "https://cdn.example/1.mp4"),
      guideLink("g1")
    )

    val result = StreamLens.apply(
      streams, allowedQualities = setOf("480p", "720p"), maxPerQuality = 0,
      order = StreamSortOrder.QUALITY
    )

    assertEquals(listOf("d1", "g1", "pUnknown").sorted(), result.map { it.id }.sorted())
  }

  @Test
  fun `quality comparability is limited to torrents and provider links`() {
    assertFalse(StreamLens.isQualityAllowed(providerLink("p", "A", "480p"), setOf("1080p")))
    assertFalse(StreamLens.isQualityAllowed(torrent("t", "480p"), setOf("1080p")))
    assertTrue(StreamLens.isQualityAllowed(providerLink("p", "A", "1080p"), setOf("1080p")))
    assertTrue(StreamLens.isQualityAllowed(directFile("d", "https://x/1.mp4"), setOf("1080p")))
    assertTrue(StreamLens.isQualityAllowed(guideLink("g"), setOf("1080p")))
  }

  @Test
  fun `2160p aliases onto the 4K chip`() {
    assertEquals("4K", StreamLens.qualityLabelOf("2160p"))
    assertEquals("4K", StreamLens.qualityLabelOf("4K HDR"))
    assertEquals("1080p", StreamLens.qualityLabelOf("1080p HDR"))
    assertEquals("720p", StreamLens.qualityLabelOf("720P"))
    assertNull(StreamLens.qualityLabelOf(""))
  }

  // --- guide links (WatchHub) are not picker sources ---

  @Test
  fun `guide links are separated from the picker`() {
    val streams = listOf(
      torrent("t1", "1080p"),
      guideLink("g1"),
      providerLink("p1", "ProviderA", "1080p"),
      guideLink("g2", externalUrl = null)
    )

    val picker = StreamLens.pickerStreams(streams)
    val guides = StreamLens.externalLinks(streams)

    assertEquals(listOf("t1", "p1"), picker.map { it.id })
    // g2 has no target and cannot be opened, so it is not surfaced.
    assertEquals(listOf("g1"), guides.map { it.id })
  }

  @Test
  fun `guide links with the same target collapse to one button`() {
    val streams = listOf(
      guideLink("g1", externalUrl = "intent://netflix.example#Intent;end"),
      guideLink("g2", externalUrl = "intent://netflix.example#Intent;end")
    )

    assertEquals(1, StreamLens.externalLinks(streams).size)
  }

  // --- per-quality cap ---

  @Test
  fun `per-quality cap keeps the most seeded torrent`() {
    val streams = listOf(
      torrent("t5", "1080p", seeders = 5),
      torrent("t50", "1080p", seeders = 50),
      torrent("t10", "1080p", seeders = 10),
      torrent("t720", "720p", seeders = 1)
    )

    val result = StreamLens.apply(streams, allowedQualities = null, maxPerQuality = 1, order = StreamSortOrder.QUALITY)

    assertEquals(listOf("t50", "t720"), result.map { it.id })
  }

  // --- provider cap ---

  @Test
  fun `provider cap is applied per provider and quality`() {
    val streams = listOf(
      providerLink("a1", "ProviderA", "1080p"),
      providerLink("a2", "ProviderA", "1080p"),
      providerLink("b1", "ProviderB", "1080p"),
      providerLink("b2", "ProviderB", "1080p")
    )

    val result = StreamLens.apply(
      streams, allowedQualities = null, maxPerQuality = 1, order = StreamSortOrder.QUALITY
    )

    // Grouping by quality alone would keep two links total and drop ProviderB
    // entirely; per-provider grouping keeps one from each.
    assertEquals(2, result.size)
    assertEquals(1, result.count { it.providerName == "ProviderA" })
    assertEquals(1, result.count { it.providerName == "ProviderB" })
  }

  @Test
  fun `the provider cap does not touch stremio direct files`() {
    val streams = listOf(
      directFile("d1", "https://cdn.example/1.mp4"),
      directFile("d2", "https://cdn.example/2.mp4")
    )

    val result = StreamLens.apply(
      streams, allowedQualities = null, maxPerQuality = 1, order = StreamSortOrder.QUALITY
    )

    assertEquals(listOf("d1", "d2"), result.map { it.id })
  }

  // --- ordering / dedupe / rank ---

  @Test
  fun `identical urls from two providers collapse to one link`() {
    val streams = listOf(
      providerLink("a1", "ProviderA", "1080p", url = "https://cdn.example/same.mp4"),
      providerLink("b1", "ProviderB", "1080p", url = "https://cdn.example/same.mp4")
    )

    val result = StreamLens.apply(
      streams, allowedQualities = null, maxPerQuality = 0, order = StreamSortOrder.QUALITY
    )

    assertEquals(1, result.size)
  }

  @Test
  fun `hdr badges rank with their base quality`() {
    assertTrue(StreamLens.qualityRankOf("4K HDR") > StreamLens.qualityRankOf("1080p HDR"))
    assertTrue(StreamLens.qualityRankOf("1080p HDR") > StreamLens.qualityRankOf("720p"))
    assertEquals(StreamLens.qualityRankOf("1080p"), StreamLens.qualityRankOf("1080p HDR"))
    assertTrue(StreamLens.qualityRankOf("1440p") > StreamLens.qualityRankOf("1080p"))
    assertTrue(StreamLens.qualityRankOf("720p") > StreamLens.qualityRankOf("480p"))
    assertTrue(StreamLens.qualityRankOf("480p") > StreamLens.qualityRankOf("360p"))
    assertTrue(StreamLens.qualityRankOf("360p") > StreamLens.qualityRankOf("HD"))
  }

  @Test
  fun `apply sorts by the requested order`() {
    val streams = listOf(
      torrent("low", "480p", seeders = 1),
      torrent("high", "1080p", seeders = 900)
    )

    val byQuality = StreamLens.apply(streams, null, 0, StreamSortOrder.QUALITY)
    assertEquals(listOf("high", "low"), byQuality.map { it.id })

    val bySeeders = StreamLens.apply(streams, null, 0, StreamSortOrder.SEEDERS)
    assertEquals(listOf("high", "low"), bySeeders.map { it.id })
  }

  // --- builders ---

  private fun torrent(id: String, badge: String, seeders: Int? = 0): StreamSource = StreamSource(
    id = id,
    title = id,
    description = "",
    addonName = "Torrentio",
    kind = StreamKind.MAGNET_OR_TORRENT,
    magnetUri = "magnet:?xt=urn:btih:$id",
    qualityBadge = badge,
    seeders = seeders
  )

  private fun providerLink(
    id: String,
    provider: String,
    badge: String,
    url: String = "https://cdn.example/$id.mp4"
  ): StreamSource = StreamSource(
    id = id,
    title = id,
    description = "",
    addonName = provider,
    kind = StreamKind.DIRECT_HTTP,
    url = url,
    qualityBadge = badge,
    providerName = provider
  )

  /** A Stremio addon's direct file: no providerName, so no quality semantics. */
  private fun directFile(id: String, url: String): StreamSource = StreamSource(
    id = id,
    title = id,
    description = "",
    addonName = "Torrentio",
    kind = StreamKind.DIRECT_HTTP,
    url = url
  )

  private fun guideLink(
    id: String,
    externalUrl: String? = "https://netflix.example/$id"
  ): StreamSource = StreamSource(
    id = id,
    title = id,
    description = "",
    addonName = "WatchHub",
    kind = StreamKind.EXTERNAL_LINK,
    externalUrl = externalUrl
  )
}