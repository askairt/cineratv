package io.github.askairt.cineratv.cast

import io.github.askairt.cineratv.cast.protocol.CastFormat
import java.net.InetAddress
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CastMediaServerTest {

  private val loopback = InetAddress.getByName("127.0.0.1")
  private val client = OkHttpClient()

  @Test
  fun progressiveRangeAndSourceHeadersAreForwarded() {
    val upstream = MockWebServer()
    upstream.start()
    try {
      upstream.enqueue(
        MockResponse()
          .setResponseCode(206)
          .setHeader("Content-Type", "video/mp4")
          .setHeader("Content-Range", "bytes 2-5/10")
          .setBody("2345")
      )
      val server = CastMediaServer(
        bindAddress = loopback,
        token = "token",
        sourceUrl = upstream.url("/video.mp4").toString(),
        sourceHeaders = mapOf("Referer" to "https://provider.example/"),
        format = CastFormat.PROGRESSIVE
      )
      val url = server.start()
      try {
        val response = client.newCall(
          Request.Builder()
            .url(url)
            .header("Range", "bytes=2-5")
            .build()
        ).execute()
        assertEquals(206, response.code)
        assertEquals("2345", response.body?.string())
        val recorded = upstream.takeRequest()
        assertEquals("bytes=2-5", recorded.getHeader("Range"))
        assertEquals("https://provider.example/", recorded.getHeader("Referer"))
        assertEquals("identity", recorded.getHeader("Accept-Encoding"))
      } finally {
        server.stop()
      }
    } finally {
      upstream.shutdown()
    }
  }

  @Test
  fun hlsPlaylistAndChildrenStayOnThePhone() {
    val upstream = MockWebServer()
    upstream.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        return when (request.path) {
          "/show/master.m3u8" -> MockResponse()
            .setHeader("Content-Type", "application/vnd.apple.mpegurl")
            .setBody(
              """
              #EXTM3U
              #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1280x720
              video.m3u8
              """.trimIndent()
            )
          "/show/video.m3u8" -> MockResponse()
            .setHeader("Content-Type", "application/vnd.apple.mpegurl")
            .setBody(
              """
              #EXTM3U
              #EXT-X-KEY:METHOD=AES-128,URI="key.bin"
              #EXTINF:4.0,
              seg.ts
              #EXT-X-ENDLIST
              """.trimIndent()
            )
          "/show/key.bin" -> MockResponse().setBody("key")
          "/show/seg.ts" -> MockResponse()
            .setHeader("Content-Type", "video/mp2t")
            .setBody("SEGMENT")
          else -> MockResponse().setResponseCode(404)
        }
      }
    }
    upstream.start()
    try {
      val server = CastMediaServer(
        bindAddress = loopback,
        token = "token",
        sourceUrl = upstream.url("/show/master.m3u8").toString(),
        sourceHeaders = emptyMap(),
        format = CastFormat.HLS
      )
      val masterUrl = server.start()
      try {
        val upstreamBase = "http://${upstream.hostName}:${upstream.port}"
        val master = get(masterUrl)
        assertFalse(master.contains(upstreamBase))
        assertTrue(master.contains("/c/token/hls/"))

        val variantUrl = resources(master).first()
        val variant = get(variantUrl)
        assertFalse(variant.contains(upstreamBase))

        val variantResources = resources(variant)
        assertEquals(2, variantResources.size)
        val keyBody = get(variantResources[0])
        val segmentBody = get(variantResources[1])
        assertEquals("key", keyBody)
        assertEquals("SEGMENT", segmentBody)
      } finally {
        server.stop()
      }
    } finally {
      upstream.shutdown()
    }
  }

  @Test
  fun wrongTokenIsRejected() {
    val upstream = MockWebServer()
    upstream.start()
    try {
      upstream.enqueue(MockResponse().setBody("data"))
      val server = CastMediaServer(
        bindAddress = loopback,
        token = "right",
        sourceUrl = upstream.url("/data").toString(),
        sourceHeaders = emptyMap(),
        format = CastFormat.PROGRESSIVE
      )
      val mediaUrl = server.start()
      try {
        val wrongUrl = mediaUrl.replace("/c/right/", "/c/wrong/")
        val response = client.newCall(Request.Builder().url(wrongUrl).build()).execute()
        assertEquals(403, response.code)
        response.close()
      } finally {
        server.stop()
      }
    } finally {
      upstream.shutdown()
    }
  }

  @Test
  fun dashManifestAndChildrenStayOnThePhone() {
    val upstream = MockWebServer()
    upstream.start()
    try {
      val upstreamBase = "http://${upstream.hostName}:${upstream.port}/dash"
      val mpd = """
        <?xml version="1.0" encoding="UTF-8"?>
        <MPD type="static">
          <Period>
            <AdaptationSet mimeType="video/mp4">
              <Representation id="rel">
                <BaseURL>video/</BaseURL>
                <SegmentTemplate media="seg-${'$'}Number${'$'}.m4s" />
              </Representation>
              <Representation id="abs">
                <BaseURL>$upstreamBase/abs/</BaseURL>
                <SegmentTemplate media="$upstreamBase/abs/seg-${'$'}Number${'$'}.m4s" />
              </Representation>
            </AdaptationSet>
          </Period>
        </MPD>
      """.trimIndent()
      upstream.dispatcher = object : Dispatcher() {
        override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
          "/dash/manifest.mpd" -> MockResponse()
            .setHeader("Content-Type", "application/dash+xml")
            .setBody(mpd)
          "/dash/video/seg-1.m4s" -> MockResponse().setBody("RELSEG")
          "/dash/abs/init.mp4" -> MockResponse().setBody("ABSINIT")
          "/dash/abs/seg-1.m4s" -> MockResponse().setBody("ABSSEG")
          else -> MockResponse().setResponseCode(404)
        }
      }
      val server = CastMediaServer(
        bindAddress = loopback,
        token = "token",
        sourceUrl = "$upstreamBase/manifest.mpd",
        sourceHeaders = emptyMap(),
        format = CastFormat.DASH
      )
      val manifestUrl = server.start()
      try {
        assertTrue(manifestUrl.endsWith("/manifest.mpd"))
        val manifest = get(manifestUrl)
        assertFalse(manifest.contains(upstreamBase))
        assertTrue(manifest.contains("/c/token/dash-abs/"))
        assertTrue(manifest.contains("/c/token/dash-tpl/"))

        val absBase = Regex(
          """<BaseURL>(http://127\.0\.0\.1:\d+/c/token/dash-abs/[0-9a-f]+/)</BaseURL>"""
        ).find(manifest)?.groupValues?.get(1) ?: error("missing localized directory BaseURL")
        assertEquals("ABSINIT", get(absBase + "init.mp4"))

        val mediaUrl = Regex("""media="(http://127\.0\.0\.1:\d+/c/token/dash-tpl/[^"]+)"""")
          .find(manifest)?.groupValues?.get(1) ?: error("missing localized template")
        assertEquals("ABSSEG", get(mediaUrl.replace("\$Number\$", "1")))

        assertEquals(
          "RELSEG",
          get(manifestUrl.replace("manifest.mpd", "video/seg-1.m4s"))
        )
      } finally {
        server.stop()
      }
    } finally {
      upstream.shutdown()
    }
  }

  private fun get(url: String): String =
    client.newCall(Request.Builder().url(url).build()).execute().use { response ->
      assertEquals(200, response.code)
      response.body?.string().orEmpty()
    }

  private fun resources(playlist: String): List<String> =
    Regex("""(http://127\.0\.0\.1:\d+/c/token/hls/[0-9a-f]+)""")
      .findAll(playlist)
      .map { it.groupValues[1] }
      .toList()
}
