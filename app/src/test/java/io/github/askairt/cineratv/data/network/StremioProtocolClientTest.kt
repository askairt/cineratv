package io.github.askairt.cineratv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * WatchHub-style guide links carry several targets. The TV deep link is the one
 * that opens the installed streaming app, so it must win over the web page.
 */
class StremioProtocolClientTest {

  @Test
  fun `the android tv deep link is preferred`() {
    assertEquals(
      "intent://www.netflix.com/watch/1#Intent;end",
      StremioProtocolClient.externalLinkTarget(
        androidTvUrl = "intent://www.netflix.com/watch/1#Intent;end",
        androidUrl = "https://www.netflix.com/watch/1",
        externalUrl = "https://www.netflix.com/title/1"
      )
    )
  }

  @Test
  fun `the plain android url is the first fallback`() {
    assertEquals(
      "https://play.max.com/video/watch/1",
      StremioProtocolClient.externalLinkTarget(
        androidTvUrl = null,
        androidUrl = "https://play.max.com/video/watch/1",
        externalUrl = "https://play.max.com/video/watch/1?utm_source=universal_search"
      )
    )
  }

  @Test
  fun `the generic external url is the last fallback`() {
    assertEquals(
      "https://www.primevideo.com/detail/1",
      StremioProtocolClient.externalLinkTarget(
        androidTvUrl = null,
        androidUrl = null,
        externalUrl = "https://www.primevideo.com/detail/1"
      )
    )
  }

  @Test
  fun `no target means no link`() {
    assertNull(StremioProtocolClient.externalLinkTarget(null, null, null))
  }
}