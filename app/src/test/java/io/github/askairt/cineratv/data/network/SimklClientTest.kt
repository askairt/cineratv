package io.github.askairt.cineratv.data.network

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SimklClientTest {

  private lateinit var server: MockWebServer
  private lateinit var client: SimklClient

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()
    client = SimklClient(
      baseUrl = server.url("/").toString(),
      userAgent = "CineraTV-Test/1.0",
      httpClient = OkHttpClient()
    )
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  @Test
  fun `requestPin parses user_code and verification_url`() {
    server.enqueue(
      MockResponse().setResponseCode(200).setBody(
        """{"result":"OK","device_code":"dev1","user_code":"ABCD1","verification_url":"https://simkl.com/pin","expires_in":900,"interval":5}"""
      )
    )
    val result = client.requestPin("my-key").getOrThrow()
    assertEquals("ABCD1", result.userCode)
    assertEquals("https://simkl.com/pin", result.verificationUrl)
    assertEquals(900L, result.expiresInSec)
    assertEquals(5L, result.intervalSec)

    val req = server.takeRequest()
    assertEquals("/oauth/pin?client_id=my-key", req.path)
    assertEquals("my-key", req.getHeader("simkl-api-key"))
  }

  @Test
  fun `pollPin handles pending and approved responses`() {
    server.enqueue(
      MockResponse().setResponseCode(200)
        .setBody("""{"result":"KO","message":"Authorization pending"}""")
    )
    server.enqueue(
      MockResponse().setResponseCode(200)
        .setBody("""{"result":"OK","access_token":"tok_123"}""")
    )

    val pending = client.pollPin("my-key", "ABCD1").getOrThrow()
    assertTrue(pending is SimklPinPollResult.Pending)

    val approved = client.pollPin("my-key", "ABCD1").getOrThrow()
    assertTrue(approved is SimklPinPollResult.Approved)
    assertEquals("tok_123", (approved as SimklPinPollResult.Approved).accessToken)
  }

  @Test
  fun `fetchAllItems parses movies, shows, and anime imdb ids`() {
    server.enqueue(
      MockResponse().setResponseCode(200).setBody(
        """
        {
          "movies":[{"status":"completed","movie":{"title":"Inception","year":2010,"ids":{"imdb":"tt1375666"}}}],
          "shows":[{"status":"plantowatch","show":{"title":"Severance","year":2022,"ids":{"imdb":"tt11280740"}}}],
          "anime":[{"status":"watching","anime":{"title":"Frieren","year":2023,"anime_type":"tv","ids":{"imdb":"tt22248376"}}}]
        }
        """.trimIndent()
      )
    )

    val all = client.fetchAllItems("my-key", "tok_123").getOrThrow()
    assertEquals(1, all.movies.size)
    assertEquals("tt1375666", all.movies[0].imdbId)
    assertEquals("completed", all.movies[0].status)
    assertEquals("tt11280740", all.shows[0].imdbId)
    assertEquals("plantowatch", all.shows[0].status)
    assertEquals("tt22248376", all.anime[0].imdbId)
    assertEquals("series", all.anime[0].mediaType)

    val req = server.takeRequest()
    assertEquals("Bearer tok_123", req.getHeader("Authorization"))
  }

  @Test
  fun `pushHistory and pushWatchlist send expected json payloads`() {
    server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
    server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

    client.pushHistory("my-key", "tok_123", listOf("tt1375666"), emptyList()).getOrThrow()
    val histReq = server.takeRequest()
    assertEquals("/sync/history", histReq.path)
    assertTrue(histReq.body.readUtf8().contains("tt1375666"))

    client.pushWatchlist("my-key", "tok_123", emptyList(), listOf("tt11280740")).getOrThrow()
    val wlReq = server.takeRequest()
    assertEquals("/sync/add-to-list", wlReq.path)
    val wlBody = wlReq.body.readUtf8()
    assertTrue(wlBody.contains("plantowatch"))
    assertTrue(wlBody.contains("tt11280740"))
  }

  @Test
  fun `non-2xx response returns failure result`() {
    server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"invalid_token"}"""))
    val res = client.fetchAllItems("my-key", "bad_tok")
    assertTrue(res.isFailure)
    assertTrue(res.exceptionOrNull()?.message?.contains("401") == true)
  }
}
