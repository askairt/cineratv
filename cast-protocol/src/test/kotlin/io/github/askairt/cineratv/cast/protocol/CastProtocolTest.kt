package io.github.askairt.cineratv.cast.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CastProtocolTest {

  @Test
  fun playRoundTripsWithSubtitle() {
    val message = Play(
      sessionId = "session-1",
      url = "http://192.168.1.10:4321/c/token/master.m3u8",
      title = "Example",
      format = CastFormat.HLS,
      startPositionMs = 12_000L,
      mediaId = "tt123",
      episodeId = "tt123:1:2",
      subtitleUrl = "http://192.168.1.10:4321/c/token/subtitle",
      subtitleMime = "text/vtt",
      subtitleLanguage = "en"
    )
    assertEquals(message, CastProtocol.decode(CastProtocol.encode(message)))
  }

  @Test
  fun unknownFieldsAreIgnored() {
    val decoded = CastProtocol.decode(
      """{"type":"pause","sessionId":"abc","futureField":true}"""
    )
    assertEquals(Pause("abc"), decoded)
  }

  @Test
  fun malformedOrUnknownMessagesReturnNull() {
    assertNull(CastProtocol.decode("not json"))
    assertNull(CastProtocol.decode("""{"type":"not_a_message"}"""))
  }
}
