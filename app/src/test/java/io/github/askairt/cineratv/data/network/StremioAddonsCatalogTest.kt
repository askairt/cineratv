package io.github.askairt.cineratv.data.network

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The stremio-addons.net catalogue feed is one large JSON document with a
 * known shape (`{ "addons": [ { transportUrl, manifest } ] }`). These tests pin
 * the parser contract so a schema drift on the website degrades gracefully
 * instead of breaking the Online Add-on Library tab.
 */
class StremioAddonsCatalogTest {

  private lateinit var server: MockWebServer
  private val client = StremioProtocolClient(OkHttpClient())

  @Before
  fun setUp() {
    server = MockWebServer()
    server.start()
  }

  @After
  fun tearDown() {
    server.shutdown()
  }

  @Test
  fun `the site catalog object is parsed into installable directory items`() {
    val json = """
      {
        "addons": [
          {
            "transportUrl": "https://stremio-icplay.fly.dev/manifest.json",
            "manifest": {
              "id": "org.itauculturalplay",
              "logo": "https://www.itauculturalplay.com.br/ic-play-logo-vert.svg",
              "name": "Itau Cultural Play",
              "types": ["movie", "series"],
              "version": "1.0.0",
              "resources": ["catalog", "stream"],
              "description": "Stream de filmes e series do Itau Cultural Play"
            },
            "transportName": "http"
          },
          {
            "transportUrl": "https://addons.example/subtitles/manifest.json",
            "manifest": {
              "id": "org.example.subs",
              "name": "Example Subs",
              "types": ["movie"],
              "resources": ["subtitles"],
              "version": "2.1.0"
            },
            "transportName": "http"
          }
        ]
      }
    """.trimIndent()

    val items = client.parseStremioAddonsCatalog(json).getOrThrow()

    assertEquals(2, items.size)
    val first = items[0]
    assertEquals("Itau Cultural Play", first.name)
    assertEquals("https://stremio-icplay.fly.dev/manifest.json", first.manifestUrl)
    assertEquals("Stream de filmes e series do Itau Cultural Play", first.description)
    assertEquals("Streams", first.category)
    assertEquals(listOf("movie", "series"), first.types)
    assertEquals("https://www.itauculturalplay.com.br/ic-play-logo-vert.svg", first.logoUrl)

    val second = items[1]
    assertEquals("Example Subs", second.name)
    assertEquals("Subtitles", second.category)
    // No logo in the manifest: keep it null rather than inventing a URL.
    assertNull(second.logoUrl)
    // No description: fall back to the catalogue attribution.
    assertTrue(second.description.contains("stremio-addons.net"))
  }

  @Test
  fun `resources decide the category bucket`() {
    val json = """
      {"addons":[
        {"transportUrl":"https://a.example/manifest.json","manifest":{"name":"A","resources":["stream"]}},
        {"transportUrl":"https://b.example/manifest.json","manifest":{"name":"B","resources":["subtitles"]}},
        {"transportUrl":"https://c.example/manifest.json","manifest":{"name":"C","resources":["catalog"]}},
        {"transportUrl":"https://d.example/manifest.json","manifest":{"name":"D","resources":["meta"]}},
        {"transportUrl":"https://e.example/manifest.json","manifest":{"name":"E","resources":[]}}
      ]}
    """.trimIndent()

    val categories = client.parseStremioAddonsCatalog(json).getOrThrow().map { it.category }

    assertEquals(listOf("Streams", "Subtitles", "Catalogs", "Metadata", "Other"), categories)
  }

  @Test
  fun `plain string and collection-style entries are accepted`() {
    val json = """
      [
        "https://plain.example/manifest.json",
        {"url": "https://no-manifest.example", "manifest": null}
      ]
    """.trimIndent()

    val items = client.parseStremioAddonsCatalog(json).getOrThrow()

    assertEquals(2, items.size)
    assertEquals("https://plain.example/manifest.json", items[0].manifestUrl)
    assertEquals("plain.example", items[0].name)
    // A URL without /manifest.json is normalised, not dropped.
    assertEquals("https://no-manifest.example/manifest.json", items[1].manifestUrl)
    assertEquals("no-manifest.example", items[1].name)
  }

  @Test
  fun `non-http urls and blank entries are skipped`() {
    val json = """
      {"addons":[
        {"transportUrl":"magnet:?xt=urn:btih:abc","manifest":{"name":"Magnet"}},
        {"transportUrl":"","manifest":{"name":"Empty"}},
        {"transportUrl":"ftp://ftp.example/manifest.json","manifest":{"name":"FTP"}},
        {"transportUrl":"https://ok.example/manifest.json","manifest":{"name":"OK"}}
      ]}
    """.trimIndent()

    val items = client.parseStremioAddonsCatalog(json).getOrThrow()

    assertEquals(listOf("OK"), items.map { it.name })
  }

  @Test
  fun `duplicate transport urls are collapsed`() {
    val json = """
      {"addons":[
        {"transportUrl":"https://same.example/manifest.json","manifest":{"name":"First"}},
        {"transportUrl":"https://same.example/manifest.json","manifest":{"name":"Second"}}
      ]}
    """.trimIndent()

    val items = client.parseStremioAddonsCatalog(json).getOrThrow()

    assertEquals(1, items.size)
    assertEquals("First", items[0].name)
  }

  @Test
  fun `an empty or malformed payload fails as a Result instead of throwing`() {
    assertTrue(client.parseStremioAddonsCatalog("").isFailure)
    assertTrue(client.parseStremioAddonsCatalog("not json").isFailure)
    assertTrue(client.parseStremioAddonsCatalog("{\"unexpected\":1}").isFailure)
  }

  @Test
  fun `fetch downloads the configured catalogue url`() = runBlocking {
    server.enqueue(
      MockResponse().setBody(
        """{"addons":[{"transportUrl":"https://live.example/manifest.json","manifest":{"name":"Live"}}]}"""
      )
    )

    val items = client.fetchStremioAddonsCatalog(server.url("/catalog.json").toString()).getOrThrow()

    assertEquals(1, items.size)
    assertEquals("Live", items[0].name)
    assertEquals("https://live.example/manifest.json", items[0].manifestUrl)
    val request = server.takeRequest()
    assertEquals("/catalog.json", request.path)
    assertEquals("CineraTV/1.0 (Android TV)", request.getHeader("User-Agent"))
  }

  @Test
  fun `an http error surfaces as a failed Result`() = runBlocking {
    server.enqueue(MockResponse().setResponseCode(503))

    val result = client.fetchStremioAddonsCatalog(server.url("/catalog.json").toString())

    assertTrue(result.isFailure)
    assertNotNull(result.exceptionOrNull())
  }

  @Test
  fun `the default catalogue url points at stremio-addons net`() {
    assertEquals(
      "https://stremio-addons.net/api/addon_catalog/all/stremio-addons.net.json",
      StremioProtocolClient.STREMIO_ADDONS_CATALOG_URL
    )
  }
}
