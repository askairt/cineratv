package io.github.askairt.cineratv.ui.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import io.github.askairt.cineratv.model.MediaType
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.SubtitleTrack
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExternalPlayerHelperTest {

  @Test
  fun `formatDisplayTitle appends episode label when present`() {
    assertEquals(
      "Attack on Titan — S4E1 • The Other Side of the Sea",
      ExternalPlayerHelper.formatDisplayTitle("Attack on Titan", "S4E1 • The Other Side of the Sea")
    )
    assertEquals("Dune", ExternalPlayerHelper.formatDisplayTitle("Dune", "1080p WEB-DL x264"))
    assertEquals("Dune", ExternalPlayerHelper.formatDisplayTitle("Dune", null))
    assertEquals("S1E1", ExternalPlayerHelper.formatDisplayTitle("", "S1E1"))
  }

  @Test
  @Suppress("DEPRECATION")
  fun `buildIntent packs metadata headers resume position subtitles and return_result`() {
    val request = PlaybackRequest(
      title = "Attack on Titan",
      subtitle = "S4E1 • The Other Side of the Sea",
      mediaId = "tt2560140",
      mediaType = MediaType.SERIES,
      episodeId = "tt2560140:4:1",
      posterUrl = "https://example.com/poster.jpg",
      backdropUrl = null,
      streamUrl = "https://cdn.example.com/video.mkv?token=1",
      magnetUri = null,
      fileIdx = null,
      releaseYear = "2020",
      headers = mapOf(
        "User-Agent" to "CineraTV/1.8",
        "Referer" to "https://cdn.example.com/"
      )
    )
    val sub = SubtitleTrack(
      id = "sub-1",
      url = "https://subs.example.com/en.srt",
      langCode = "eng",
      displayLanguage = "English",
      label = "English",
      sourceName = "OpenSubtitles"
    )

    val intent = ExternalPlayerHelper.buildIntent(
      streamUrl = "https://cdn.example.com/video.mkv?token=1",
      request = request,
      positionMs = 45_000L,
      selectedSubtitle = sub
    )

    assertEquals(Intent.ACTION_VIEW, intent.action)
    assertEquals("video/x-matroska", intent.type)
    assertEquals("Attack on Titan — S4E1 • The Other Side of the Sea", intent.getStringExtra("title"))
    assertEquals("Attack on Titan — S4E1 • The Other Side of the Sea", intent.getStringExtra("name"))
    assertEquals("Attack on Titan — S4E1 • The Other Side of the Sea", intent.getStringExtra(Intent.EXTRA_TITLE))
    assertEquals("S4E1 • The Other Side of the Sea", intent.getStringExtra("subtitle"))
    assertEquals("2020", intent.getStringExtra("year"))
    assertEquals("https://example.com/poster.jpg", intent.getStringExtra("poster"))
    assertEquals(45_000, intent.getIntExtra("position", 0))
    assertFalse(intent.getBooleanExtra("from_start", true))
    assertTrue(intent.getBooleanExtra("return_result", false))
    assertArrayEquals(
      arrayOf("User-Agent", "CineraTV/1.8", "Referer", "https://cdn.example.com/"),
      intent.getStringArrayExtra("headers")
    )
    assertEquals("CineraTV/1.8", intent.getStringExtra("http-user-agent"))
    assertEquals("https://cdn.example.com/", intent.getStringExtra("http-referrer"))
    assertEquals(Uri.parse(sub.url), intent.getParcelableExtra<Uri>("subtitles_location"))
  }

  @Test
  fun `buildIntent infers HLS and omits resume position near start`() {
    val request = PlaybackRequest(
      title = "Sample",
      subtitle = "",
      mediaId = "tt1",
      mediaType = MediaType.MOVIE,
      episodeId = null,
      posterUrl = null,
      backdropUrl = null,
      streamUrl = "https://cdn.example.com/master.m3u8",
      magnetUri = null,
      fileIdx = null
    )
    val intent = ExternalPlayerHelper.buildIntent(
      streamUrl = "https://cdn.example.com/master.m3u8",
      request = request,
      positionMs = 1_500L
    )
    assertEquals("application/x-mpegURL", intent.type)
    assertFalse(intent.hasExtra("position"))
    assertFalse(intent.hasExtra("from_start"))
    assertTrue(intent.getBooleanExtra("return_result", false))
  }

  @Test
  fun `parseResultExtras supports MX Player completion and VLC extra keys`() {
    val mxBundle = Bundle().apply {
      putInt("position", 1_440_000)
      putInt("duration", 1_450_000)
      putString("end_by", "playback_completion")
    }
    val mxResult = ExternalPlayerHelper.parseResultExtras(mxBundle)
    assertNotNull(mxResult)
    assertEquals(1_440_000L, mxResult!!.positionMs)
    assertEquals(1_450_000L, mxResult.durationMs)
    assertTrue(mxResult.completed)

    val vlcBundle = Bundle().apply {
      putLong("extra_position", 312_000L)
      putLong("extra_duration", 2_400_000L)
    }
    val vlcResult = ExternalPlayerHelper.parseResultExtras(vlcBundle)
    assertNotNull(vlcResult)
    assertEquals(312_000L, vlcResult!!.positionMs)
    assertEquals(2_400_000L, vlcResult.durationMs)
    assertFalse(vlcResult.completed)

    assertNull(ExternalPlayerHelper.parseResultExtras(null))
    assertNull(ExternalPlayerHelper.parseResultExtras(Bundle()))
  }
}
