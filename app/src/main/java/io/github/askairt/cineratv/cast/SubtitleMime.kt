package io.github.askairt.cineratv.cast

/**
 * One MIME guess for subtitles, shared by the local player and the LAN cast
 * relay.
 *
 * OpenSubtitles URLs look like `https://subs5.strem.io/en/download/.../36919`
 * with no file extension, so the previous cast-path default of WebVTT made
 * ExoPlayer parse SubRip bytes with a WebVTT parser and render nothing. The
 * default is therefore SubRip, which is what every extensionless subtitle
 * source in this app actually serves.
 */
object SubtitleMime {
  const val SUBRIP = "application/x-subrip"
  const val VTT = "text/vtt"
  const val SSA = "text/x-ssa"
  const val TTML = "application/ttml+xml"

  fun infer(url: String, label: String = ""): String {
    val lower = "$url $label".lowercase()
    return when {
      VTT_HINT.containsMatchIn(lower) -> VTT
      SSA_HINT.containsMatchIn(lower) -> SSA
      TTML_HINT.containsMatchIn(lower) -> TTML
      else -> SUBRIP
    }
  }

  private val VTT_HINT = Regex("""(\.vtt\b|\bvtt\b)""")
  private val SSA_HINT = Regex("""(\.ass\b|\.ssa\b|\bass\b|\bssa\b)""")
  private val TTML_HINT = Regex("""(\.ttml\b|\.xml\b|\bttml\b)""")
}
