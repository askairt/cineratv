package io.github.askairt.cineratv.ui.player

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubtitleStyleTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private fun prefs() = context.getSharedPreferences("cinera_prefs", Context.MODE_PRIVATE)

  @Before
  fun setUp() {
    prefs().edit().clear().commit()
  }

  @Test
  fun `default style has zero timing offset`() {
    assertEquals(0, SubtitleStyle.load(prefs()).subtitleOffsetMs)
  }

  @Test
  fun `style and timing offset round-trip through preferences`() {
    SubtitleStyle(
      color = SubtitleColorOption.YELLOW,
      size = SubtitleSizeOption.LARGE,
      background = SubtitleBackgroundOption.SOLID,
      subtitleOffsetMs = 350
    ).save(prefs())

    val loaded = SubtitleStyle.load(prefs())
    assertEquals(SubtitleColorOption.YELLOW, loaded.color)
    assertEquals(SubtitleSizeOption.LARGE, loaded.size)
    assertEquals(SubtitleBackgroundOption.SOLID, loaded.background)
    assertEquals(350, loaded.subtitleOffsetMs)
  }

  @Test
  fun `offset is clamped on save and on load`() {
    SubtitleStyle(subtitleOffsetMs = 99_999).save(prefs())
    assertEquals(5_000, prefs().getInt("player_subtitle_offset_ms", 0))
    assertEquals(5_000, SubtitleStyle.load(prefs()).subtitleOffsetMs)

    SubtitleStyle(subtitleOffsetMs = -99_999).save(prefs())
    assertEquals(-5_000, prefs().getInt("player_subtitle_offset_ms", 0))
    assertEquals(-5_000, SubtitleStyle.load(prefs()).subtitleOffsetMs)

    // A value written out of range by an older or external writer is still
    // clamped when loaded.
    prefs().edit().putInt("player_subtitle_offset_ms", 42_000).commit()
    assertEquals(5_000, SubtitleStyle.load(prefs()).subtitleOffsetMs)

    prefs().edit().putInt("player_subtitle_offset_ms", -42_000).commit()
    assertEquals(-5_000, SubtitleStyle.load(prefs()).subtitleOffsetMs)
  }
}
