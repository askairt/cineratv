package io.github.askairt.cineratv.cast

import io.github.askairt.cineratv.model.EpisodeItem
import io.github.askairt.cineratv.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CastQueueTest {

  private val episodes = listOf(
    EpisodeItem("ep1", 1, 1, "Pilot"),
    EpisodeItem("ep2", 1, 2, "Second"),
    EpisodeItem("ep3", 2, 1, "Return")
  )

  @Test
  fun `queue starts after the current episode`() {
    val queue = buildCastQueue(
      mediaId = "tt1",
      mediaType = MediaType.SERIES,
      title = "Show",
      posterUrl = null,
      backdropUrl = null,
      logoUrl = null,
      releaseYear = "2020",
      providerName = null,
      episodes = episodes,
      currentEpisodeId = "ep2"
    )
    assertEquals(listOf("ep3"), queue.map { it.episodeId })
    assertEquals("S2E1 • Return", queue.single().subtitle)
  }

  @Test
  fun `provider queue carries the episode payload`() {
    val queue = buildCastQueue(
      mediaId = "provider:x",
      mediaType = MediaType.SERIES,
      title = "Show",
      posterUrl = null,
      backdropUrl = null,
      logoUrl = null,
      releaseYear = "2020",
      providerName = "Dubindo",
      episodes = episodes,
      currentEpisodeId = "ep1"
    )
    assertTrue(queue.isNotEmpty())
    assertEquals("Dubindo", queue.first().providerName)
    assertEquals("ep2", queue.first().providerDataUrl)
  }

  @Test
  fun `movies have no queue`() {
    assertTrue(
      buildCastQueue(
        mediaId = "tt2",
        mediaType = MediaType.MOVIE,
        title = "Film",
        posterUrl = null,
        backdropUrl = null,
        logoUrl = null,
        releaseYear = "2020",
        providerName = null,
        episodes = episodes,
        currentEpisodeId = "ep1"
      ).isEmpty()
    )
  }
}
