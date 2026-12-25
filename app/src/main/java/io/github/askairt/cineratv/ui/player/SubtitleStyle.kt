package io.github.askairt.cineratv.ui.player

import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color

enum class SubtitleColorOption(val label: String, val value: Color) {
  WHITE("White", Color.White),
  YELLOW("Yellow", Color(0xFFFFE45C)),
  CYAN("Cyan", Color(0xFF6FE7F2)),
  GREEN("Green", Color(0xFF9BE564)),
  PINK("Pink", Color(0xFFFF9EC4))
}

enum class SubtitleSizeOption(val label: String, val fontSizeSp: Float) {
  SMALL("S", 16f),
  MEDIUM("M", 20f),
  LARGE("L", 24f),
  XLARGE("XL", 29f)
}

enum class SubtitleBackgroundOption(val label: String, val alpha: Float) {
  NONE("None", 0f),
  DIM("Dim", 0.55f),
  SOLID("Solid", 0.88f)
}

/** Bounds for the in-player subtitle timing offset, in milliseconds. */
internal const val MIN_SUBTITLE_OFFSET_MS = -5_000
internal const val MAX_SUBTITLE_OFFSET_MS = 5_000

internal fun clampSubtitleOffsetMs(offsetMs: Int): Int =
  offsetMs.coerceIn(MIN_SUBTITLE_OFFSET_MS, MAX_SUBTITLE_OFFSET_MS)

data class SubtitleStyle(
  val color: SubtitleColorOption = SubtitleColorOption.WHITE,
  val size: SubtitleSizeOption = SubtitleSizeOption.MEDIUM,
  val background: SubtitleBackgroundOption = SubtitleBackgroundOption.DIM,
  val subtitleOffsetMs: Int = 0
) {
  fun save(prefs: SharedPreferences) {
    prefs.edit()
      .putString(KEY_COLOR, color.name)
      .putString(KEY_SIZE, size.name)
      .putString(KEY_BACKGROUND, background.name)
      .putInt(KEY_OFFSET_MS, clampSubtitleOffsetMs(subtitleOffsetMs))
      .apply()
  }

  companion object {
    private const val KEY_COLOR = "player_subtitle_color"
    private const val KEY_SIZE = "player_subtitle_size"
    private const val KEY_BACKGROUND = "player_subtitle_background"
    private const val KEY_OFFSET_MS = "player_subtitle_offset_ms"

    fun load(prefs: SharedPreferences): SubtitleStyle = SubtitleStyle(
      color = enumOrDefault(prefs.getString(KEY_COLOR, null), SubtitleColorOption.WHITE),
      size = enumOrDefault(prefs.getString(KEY_SIZE, null), SubtitleSizeOption.MEDIUM),
      background = enumOrDefault(prefs.getString(KEY_BACKGROUND, null), SubtitleBackgroundOption.DIM),
      subtitleOffsetMs = clampSubtitleOffsetMs(prefs.getInt(KEY_OFFSET_MS, 0))
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
      enumValues<T>().firstOrNull { it.name == name } ?: default
  }
}
