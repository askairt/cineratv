package io.github.askairt.cineratv.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.askairt.cineratv.ui.theme.CineraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubtitleTimingControlsTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun setPanel(initial: SubtitleStyle = SubtitleStyle()): () -> SubtitleStyle {
    val state = mutableStateOf(initial)
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        Box(modifier = Modifier.size(1280.dp, 800.dp)) {
          PlayerSubtitlePanel(
            visible = true,
            subtitles = emptyList(),
            selectedUrl = null,
            isLoading = false,
            style = state.value,
            onStyleChange = { next -> state.value = next },
            onSelect = {},
            onRefresh = {},
            onDismiss = {}
          )
        }
      }
    }
    composeRule.waitForIdle()
    return { state.value }
  }

  @Test
  fun `timing row shows the current offset and applies 100ms and 500ms steps`() {
    @Suppress("UNUSED_VARIABLE")
    val readStyle = setPanel()

    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("0.0 s")
    // Reset is highlighted while the offset is zero.
    composeRule.onNodeWithTag("player_subtitle_timing_reset").assertExists()

    composeRule.onNodeWithTag("player_subtitle_timing_plus_500").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("+0.5 s")
    composeRule.runOnIdle { assertEquals(500, readStyle().subtitleOffsetMs) }

    composeRule.onNodeWithTag("player_subtitle_timing_plus_100").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("+0.6 s")

    composeRule.onNodeWithTag("player_subtitle_timing_minus_100").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("+0.5 s")

    composeRule.onNodeWithTag("player_subtitle_timing_minus_500").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("0.0 s")

    composeRule.onNodeWithTag("player_subtitle_timing_minus_500").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("-0.5 s")
    composeRule.runOnIdle { assertEquals(-500, readStyle().subtitleOffsetMs) }

    composeRule.onNodeWithTag("player_subtitle_timing_reset").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("0.0 s")
    composeRule.runOnIdle { assertEquals(0, readStyle().subtitleOffsetMs) }
  }

  @Test
  fun `timing controls clamp at plus and minus five seconds`() {
    @Suppress("UNUSED_VARIABLE")
    val readStyle = setPanel(SubtitleStyle(subtitleOffsetMs = 4_800))

    composeRule.onNodeWithTag("player_subtitle_timing_plus_500").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("+5.0 s")
    composeRule.runOnIdle { assertEquals(5_000, readStyle().subtitleOffsetMs) }

    composeRule.onNodeWithTag("player_subtitle_timing_plus_100").performClick()
    composeRule.waitForIdle()
    composeRule.runOnIdle { assertEquals(5_000, readStyle().subtitleOffsetMs) }

    composeRule.onNodeWithTag("player_subtitle_timing_reset").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_minus_500").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("-0.5 s")
  }

  @Test
  fun `style changes preserve the timing offset`() {
    @Suppress("UNUSED_VARIABLE")
    val readStyle = setPanel(SubtitleStyle(subtitleOffsetMs = 300))

    composeRule.onNodeWithTag("player_subtitle_size_large").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("player_subtitle_timing_value").assertTextEquals("+0.3 s")
    val style = readStyle()
    assertEquals(300, style.subtitleOffsetMs)
    assertEquals(SubtitleSizeOption.LARGE, style.size)
  }
}
