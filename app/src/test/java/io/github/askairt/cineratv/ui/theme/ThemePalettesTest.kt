package io.github.askairt.cineratv.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the palette matrix: every curated palette must exist in both modes,
 * actually differ from the others, and keep its background on the correct side
 * of the light/dark divide so text contrast does not silently collapse.
 */
class ThemePalettesTest {

  @Test
  fun `every palette provides a dark and a light variant`() {
    assertEquals(6, CineraPaletteId.entries.size)
    CineraPaletteId.entries.forEach { palette ->
      val dark = palette.tokens(dark = true)
      val light = palette.tokens(dark = false)

      assertTrue("${palette.label} dark flag", dark.dark)
      assertTrue("${palette.label} light flag", !light.dark)
      assertNotEquals("${palette.label} background should differ", dark.background, light.background)
      assertNotEquals("${palette.label} accent should differ", dark.primary, light.primary)
    }
  }

  @Test
  fun `dark backgrounds stay dark and light backgrounds stay light`() {
    CineraPaletteId.entries.forEach { palette ->
      val dark = palette.tokens(dark = true)
      val light = palette.tokens(dark = false)

      assertTrue(
        "${palette.label} dark background was ${dark.background.luminance()}",
        dark.background.luminance() < 0.08f
      )
      assertTrue(
        "${palette.label} light background was ${light.background.luminance()}",
        light.background.luminance() > 0.6f
      )
      // Body text has to be readable against the surface in both modes.
      assertTrue("${palette.label} dark text", dark.onBackground.luminance() > 0.5f)
      assertTrue("${palette.label} light text", light.onBackground.luminance() < 0.15f)
    }
  }

  @Test
  fun `palette accents are distinct within a mode`() {
    val darkPrimaries = CineraPaletteId.entries.map { it.tokens(dark = true).primary }
    val lightPrimaries = CineraPaletteId.entries.map { it.tokens(dark = false).primary }

    assertEquals(darkPrimaries.size, darkPrimaries.distinct().size)
    assertEquals(lightPrimaries.size, lightPrimaries.distinct().size)
  }

  @Test
  fun `the midnight dark palette is the original Cinema look`() {
    val midnight = CineraPaletteId.MIDNIGHT.tokens(dark = true)

    // Regression guard: the default must not drift, or upgrading users would see
    // their app change colour on first launch.
    assertEquals(Color(0xFF0D0E12), midnight.background)
    assertEquals(Color(0xFF161820), midnight.surface)
    assertEquals(Color(0xFFF5A623), midnight.primary)
    assertEquals(Color(0xFFF5F3EE), midnight.onBackground)
    assertEquals(Color(0xFF34D399), midnight.success)
    assertEquals(Color(0xFFEF4444), midnight.error)
  }

  @Test
  fun `the material scheme pins the palette and suppresses surface tint`() {
    CineraPaletteId.entries.forEach { palette ->
      listOf(true, false).forEach { dark ->
        val tokens = palette.tokens(dark)
        val scheme = tokens.toColorScheme()

        assertEquals(tokens.primary, scheme.primary)
        assertEquals(tokens.background, scheme.background)
        assertEquals(tokens.surface, scheme.surface)
        assertEquals(tokens.onBackground, scheme.onBackground)
        assertEquals(tokens.outline, scheme.outline)
        assertEquals(tokens.error, scheme.error)
        // Material 3 tints elevated surfaces with surfaceTint; a tinted accent
        // would repaint cards in a colour the palette never chose.
        assertEquals(Color.Transparent, scheme.surfaceTint)
      }
    }
  }

  @Test
  fun `accent text keeps a usable contrast against the background`() {
    CineraPaletteId.entries.forEach { palette ->
      listOf(true, false).forEach { dark ->
        val tokens = palette.tokens(dark)
        val ratio = contrast(tokens.background, tokens.primary)
        assertTrue(
          "${palette.label} (dark=$dark) primary contrast was $ratio",
          ratio >= 3.0f
        )
      }
    }
  }

  @Test
  fun `the palette preview exposes four swatches`() {
    CineraPaletteId.entries.forEach { palette ->
      val swatches = palette.preview(dark = true)
      assertEquals(4, swatches.size)
      // Accent, secondary, success, background: the last is the base surface.
      assertEquals(palette.tokens(true).background, swatches.last())
    }
  }

  private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
  }
}