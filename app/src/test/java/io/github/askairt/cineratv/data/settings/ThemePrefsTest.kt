package io.github.askairt.cineratv.data.settings

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import io.github.askairt.cineratv.ui.theme.CineraPaletteId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemePrefsTest {

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  private fun prefs() =
    context.getSharedPreferences(ThemePrefs.PREFS_NAME, Context.MODE_PRIVATE)

  @Before
  fun setUp() {
    prefs().edit().clear().commit()
    ThemePrefs.attach(context)
  }

  @Test
  fun `the defaults keep the original dark midnight look`() {
    assertEquals(ThemeMode.DARK, ThemePrefs.mode)
    assertEquals(CineraPaletteId.MIDNIGHT, ThemePrefs.palette)
    assertTrue(ThemePrefs.isDark(context))
  }

  @Test
  fun `an explicit light mode is resolved as light`() {
    ThemePrefs.setMode(ThemeMode.LIGHT)
    assertFalse(ThemePrefs.isDark(context))
  }

  @Test
  fun `system mode follows the device night configuration`() {
    ThemePrefs.setMode(ThemeMode.SYSTEM)

    val dayConfig = Configuration(context.resources.configuration).apply {
      uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        Configuration.UI_MODE_NIGHT_NO
    }
    val nightConfig = Configuration(context.resources.configuration).apply {
      uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        Configuration.UI_MODE_NIGHT_YES
    }

    assertFalse(ThemePrefs.isDark(context.createConfigurationContext(dayConfig)))
    assertTrue(ThemePrefs.isDark(context.createConfigurationContext(nightConfig)))
  }

  @Test
  fun `mode and palette round-trip through shared preferences`() {
    ThemePrefs.setMode(ThemeMode.LIGHT)
    ThemePrefs.setPalette(CineraPaletteId.OCEAN)

    // Simulate a process restart: only disk survives.
    ThemePrefs.attach(context)

    assertEquals(ThemeMode.LIGHT, ThemePrefs.mode)
    assertEquals(CineraPaletteId.OCEAN, ThemePrefs.palette)
    assertEquals("LIGHT", prefs().getString(ThemePrefs.KEY_MODE, null))
    assertEquals("OCEAN", prefs().getString(ThemePrefs.KEY_PALETTE, null))
  }

  @Test
  fun `unknown stored values fall back to the defaults`() {
    prefs().edit()
      .putString(ThemePrefs.KEY_MODE, "SEPIA")
      .putString(ThemePrefs.KEY_PALETTE, "NEON")
      .commit()

    ThemePrefs.attach(context)

    assertEquals(ThemeMode.DARK, ThemePrefs.mode)
    assertEquals(CineraPaletteId.MIDNIGHT, ThemePrefs.palette)
  }

  @Test
  fun `resolved tokens match the selected palette and mode`() {
    ThemePrefs.setPalette(CineraPaletteId.VIOLET)
    ThemePrefs.setMode(ThemeMode.LIGHT)

    val tokens = ThemePrefs.tokens(context)

    assertFalse(tokens.dark)
    assertEquals(CineraPaletteId.VIOLET.tokens(dark = false).primary, tokens.primary)
  }

  @Test
  fun `dynamic colour is off by default and round-trips through shared preferences`() {
    assertFalse(ThemePrefs.dynamicColor)

    ThemePrefs.setDynamicColor(true)
    ThemePrefs.attach(context)
    assertTrue(ThemePrefs.dynamicColor)

    ThemePrefs.setDynamicColor(false)
    ThemePrefs.attach(context)
    assertFalse(ThemePrefs.dynamicColor)
  }

  @Test
  fun `dynamic colour reads back from disk even when written directly`() {
    prefs().edit().putBoolean(ThemePrefs.KEY_DYNAMIC_COLOR, true).commit()
    ThemePrefs.attach(context)
    assertTrue(ThemePrefs.dynamicColor)
  }
}