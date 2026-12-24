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
      subtitleLanguage = "en",
      nextTitle = "S1E2 • Next"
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

  @Test
  fun phaseOneControlMessagesRoundTrip() {
    val messages = listOf(
      SetSpeed("s1", 1.5f),
      SetVolume("s1", 0.4f, muted = true),
      SetAspect("s1", AspectMode.FILL),
      SetSubtitle("s1", "http://phone/sub/1", "application/x-subrip", "en"),
      SetAudio("s1", 2, 1),
      TracksState(
        sessionId = "s1",
        audioTracks = listOf(CastAudioTrack(2, 1, "English 5.1", "en", selected = true))
      )
    )
    messages.forEach { message ->
      assertEquals(message, CastProtocol.decode(CastProtocol.encode(message)))
    }
  }

  @Test
  fun playbackStateCarriesControlValues() {
    val state = PlaybackState(
      sessionId = "s1",
      positionMs = 1_000L,
      durationMs = 10_000L,
      isPlaying = true,
      speed = 1.25f,
      volume = 0.6f,
      muted = false,
      aspect = AspectMode.STRETCH,
      subtitleUrl = "http://phone/sub/0",
      isLive = true
    )
    assertEquals(state, CastProtocol.decode(CastProtocol.encode(state)))
  }

  @Test
  fun dashPlayRoundTrips() {
    val play = Play(
      sessionId = "s1",
      url = "http://192.168.1.10:4321/c/token/manifest.mpd",
      title = "DASH example",
      format = CastFormat.DASH
    )
    assertEquals(play, CastProtocol.decode(CastProtocol.encode(play)))
  }
}
