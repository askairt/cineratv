package io.github.askairt.cineratv.data.trakt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TraktParserTest {

  @Test
  fun `device code response is parsed`() {
    val json = """
      {
        "device_code": "abc123",
        "user_code": "ABCD-EFGH",
        "verification_url": "https://auth.trakt.tv/activate",
        "expires_in": 600,
        "interval": 5
      }
    """.trimIndent()

    val code = TraktParser.parseDeviceCode(json)
    assertNotNull(code)
    code!!
    assertEquals("abc123", code.deviceCode)
    assertEquals("ABCD-EFGH", code.userCode)
    assertEquals("https://auth.trakt.tv/activate", code.verificationUrl)
    assertEquals(600, code.expiresInSeconds)
    assertEquals(5, code.intervalSeconds)
  }

  @Test
  fun `token response is parsed`() {
    val json = """
      {
        "access_token": "access",
        "token_type": "bearer",
        "expires_in": 604800,
        "refresh_token": "refresh",
        "scope": "public",
        "created_at": 1700000000
      }
    """.trimIndent()

    val tokens = TraktParser.parseTokens(json)
    assertNotNull(tokens)
    assertEquals("access", tokens!!.accessToken)
    assertEquals("refresh", tokens.refreshToken)
    assertEquals(604800L, tokens.expiresInSeconds)
  }

  @Test
  fun `history parses movies and episodes`() {
    val json = """
      [
        {
          "id": 101,
          "watched_at": "2026-12-17T10:00:00.000Z",
          "action": "watch",
          "type": "episode",
          "episode": {
            "season": 1,
            "number": 2,
            "title": "Cat's in the Bag...",
            "ids": { "trakt": 73482, "imdb": "tt0959621" }
          },
          "show": {
            "title": "Breaking Bad",
            "year": 2008,
            "ids": { "trakt": 1388, "imdb": "tt0903747" }
          }
        },
        {
          "id": 102,
          "watched_at": "2026-12-16T20:00:00.000Z",
          "action": "scrobble",
          "type": "movie",
          "movie": {
            "title": "Inception",
            "year": 2010,
            "ids": { "trakt": 16662, "imdb": "tt1375666" }
          }
        }
      ]
    """.trimIndent()

    val items = TraktParser.parseHistory(json)
    assertEquals(2, items.size)

    val episode = items[0]
    assertEquals("episode", episode.type)
    assertEquals("Breaking Bad", episode.title)
    assertEquals("S1E2 • Cat's in the Bag...", episode.subtitle)
    assertEquals("2026-12-17T10:00:00.000Z", episode.watchedAt)
    assertEquals("tt0903747", episode.imdbId)
    assertEquals(1, episode.season)
    assertEquals(2, episode.episode)

    val movie = items[1]
    assertEquals("movie", movie.type)
    assertEquals("Inception", movie.title)
    assertEquals("2010", movie.subtitle)
    assertEquals("tt1375666", movie.imdbId)
    assertNull(movie.season)
  }

  @Test
  fun `history tolerates invalid payload`() {
    assertTrue(TraktParser.parseHistory("not json").isEmpty())
    assertNull(TraktParser.parseDeviceCode("{}"))
    assertNull(TraktParser.parseTokens("{}"))
  }

  @Test
  fun `scrobble body carries movie ids and rounded progress`() {
    val movieBody = TraktParser.buildScrobbleBody(92.34, "tt1375666")
    assertTrue(movieBody.contains("\"progress\":92.3"))
    assertTrue(movieBody.contains("\"movie\""))
    assertTrue(movieBody.contains("\"imdb\":\"tt1375666\""))
  }

  @Test
  fun `scrobble body carries episode and show ids`() {
    val episodeBody = TraktParser.buildScrobbleBody(
      progressPercent = 100.0,
      imdbId = "tt0903747",
      season = 1,
      episode = 2
    )
    assertTrue(episodeBody.contains("\"progress\":100.0"))
    assertTrue(episodeBody.contains("\"season\":1"))
    assertTrue(episodeBody.contains("\"number\":2"))
    assertTrue(episodeBody.contains("\"show\""))
    assertTrue(episodeBody.contains("\"imdb\":\"tt0903747\""))
  }
}
