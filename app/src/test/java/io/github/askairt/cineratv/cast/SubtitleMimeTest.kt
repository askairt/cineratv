package io.github.askairt.cineratv.cast

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleMimeTest {

  @Test
  fun extensionlessOpenSubtitlesUrlIsSubRip() {
    // The OpenSubtitles v3 addon serves SubRip from an extensionless URL; the
    // old WebVTT default made the TV parser drop every cue.
    assertEquals(
      SubtitleMime.SUBRIP,
      SubtitleMime.infer(
        "https://subs5.strem.io/en/download/subencoding-stremio-utf8/src-api/file/36919",
        "English (OpenSubtitles v3)"
      )
    )
  }

  @Test
  fun explicitExtensionsWin() {
    assertEquals(SubtitleMime.VTT, SubtitleMime.infer("https://host/a.vtt"))
    assertEquals(SubtitleMime.SSA, SubtitleMime.infer("https://host/a.ass"))
    assertEquals(SubtitleMime.TTML, SubtitleMime.infer("https://host/a.ttml"))
  }

  @Test
  fun labelCanCarryTheExtension() {
    assertEquals(SubtitleMime.VTT, SubtitleMime.infer("https://host/download/42", "English vtt"))
    assertEquals(SubtitleMime.SUBRIP, SubtitleMime.infer("https://host/download/42", "English srt"))
  }
}
