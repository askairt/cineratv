package io.github.askairt.cineratv.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerPrefsTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private fun prefs() =
    context.getSharedPreferences(PlayerPrefs.PREFS_NAME, Context.MODE_PRIVATE)

  @Before
  fun setUp() {
    prefs().edit().clear().commit()
    PlayerPrefs.attach(context)
  }

  @Test
  fun `defaults keep audio automatic, embedded subtitles off, and buffer info visible`() {
    val settings = PlayerPrefs.settings.value

    assertEquals(AudioLanguageOption.AUTO.name, settings.audioLanguage)
    assertEquals(SubtitleLanguageOption.OFF.name, settings.subtitleLanguage)
    assertTrue(settings.showBufferInfo)
    assertEquals(XRayDisplayMode.WITH_CONTROLS, settings.xrayMode)
    assertNull(settings.audioCode)
    assertEquals(PlayerPrefs.SUBTITLE_OFF_CODE, settings.subtitleCode)
  }

  @Test
  fun `language and buffer info choices round-trip through shared preferences`() {
    PlayerPrefs.setAudioLanguage(AudioLanguageOption.JAPANESE)
    PlayerPrefs.setSubtitleLanguage(SubtitleLanguageOption.INDONESIAN)
    PlayerPrefs.setShowBufferInfo(false)
    PlayerPrefs.setXRayDisplayMode(XRayDisplayMode.ON_PAUSE)

    // Simulate a process restart: only disk survives.
    PlayerPrefs.attach(context)

    val settings = PlayerPrefs.settings.value
    assertEquals(AudioLanguageOption.JAPANESE.name, settings.audioLanguage)
    assertEquals(SubtitleLanguageOption.INDONESIAN.name, settings.subtitleLanguage)
    assertFalse(settings.showBufferInfo)
    assertEquals(XRayDisplayMode.ON_PAUSE, settings.xrayMode)
    assertEquals("ja", settings.audioCode)
    assertEquals("id", settings.subtitleCode)
  }

  @Test
  fun `auto subtitle exposes a null code so exoplayer follows the device locale`() {
    PlayerPrefs.setSubtitleLanguage(SubtitleLanguageOption.AUTO)
    PlayerPrefs.attach(context)
    assertNull(PlayerPrefs.settings.value.subtitleCode)
  }

  @Test
  fun `unknown stored languages fall back to the defaults`() {
    prefs().edit()
      .putString("default_audio_language", "KLINGON")
      .putString("default_subtitle_language", "ELVISH")
      .putString("xray_display_mode", "UNKNOWN")
      .commit()

    PlayerPrefs.attach(context)

    val settings = PlayerPrefs.settings.value
    assertEquals(AudioLanguageOption.AUTO.name, settings.audioLanguage)
    assertEquals(SubtitleLanguageOption.OFF.name, settings.subtitleLanguage)
    assertTrue(settings.showBufferInfo)
    assertEquals(XRayDisplayMode.WITH_CONTROLS, settings.xrayMode)
  }
}
