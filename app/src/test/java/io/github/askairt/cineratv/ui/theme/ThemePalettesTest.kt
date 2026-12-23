package io.github.askairt.cineratv.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the editorial non-neon palette matrix: every curated palette must
 * exist in both modes, stay distinct, pass WCAG contrast minimums, and keep
 * Criterion Brass (MIDNIGHT) pinned as the default dark-room identity.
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
  fun `the midnight dark palette is the Criterion Brass editorial default`() {
    val midnight = CineraPaletteId.MIDNIGHT.tokens(dark = true)

    assertEquals(Color(0xFF0F0E0D), midnight.background)
    assertEquals(Color(0xFF1B1917), midnight.surface)
    assertEquals(Color(0xFFC9A46B), midnight.primary)
    assertEquals(Color(0xFFEFECE6), midnight.onBackground)
    assertEquals(Color(0xFF7FA382), midnight.success)
    assertEquals(Color(0xFFC46D6A), midnight.error)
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
      assertEquals(palette.tokens(true).background, swatches.last())
    }
  }

  @Test
  fun `dynamic tokens project the material you scheme roles`() {
    val scheme = darkColorScheme(
      primary = Color(0xFF88AAFF),
      background = Color(0xFF101418),
      surface = Color(0xFF181C20),
      surfaceVariant = Color(0xFF20252A),
      surfaceContainerHigh = Color(0xFF2A3036),
      outline = Color(0xFF3A4048),
      primaryContainer = Color(0xFF1E2C4A),
      secondary = Color(0xFF99B0CC),
      onBackground = Color(0xFFE6EAF0),
      onSurfaceVariant = Color(0xFFA0A8B2),
      tertiary = Color(0xFF7FCFA0),
      error = Color(0xFFD07070)
    )

    val tokens = dynamicTokens(dark = true, scheme = scheme)

    assertTrue(tokens.dark)
    assertEquals(scheme.background, tokens.background)
    assertEquals(scheme.surface, tokens.surface)
    assertEquals(scheme.primary, tokens.primary)
    assertEquals(scheme.primaryContainer, tokens.primaryContainer)
    assertEquals(scheme.secondary, tokens.secondary)
    assertEquals(scheme.onBackground, tokens.onBackground)
    assertEquals(scheme.onSurfaceVariant, tokens.onSurfaceVariant)
    assertEquals(scheme.tertiary, tokens.success)
    assertEquals(scheme.error, tokens.error)
    assertNotEquals(tokens.primary, tokens.primaryBright)
  }

  private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
  }
}
