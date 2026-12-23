package io.github.askairt.cineratv.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.askairt.cineratv.data.network.TriviaFact
import io.github.askairt.cineratv.model.CastMember
import io.github.askairt.cineratv.ui.theme.CineraTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerXRayOverlayTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `overlay shows cast tab and switches to trivia cards`() {
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        PlayerXRayOverlay(
          visible = true,
          title = "Editorial Test Film",
          cast = listOf(
            CastMember(
              name = "Ada Lovelace",
              character = "Mathematician",
              photoUrl = "file:///nonexistent.jpg"
            )
          ),
          castLoading = false,
          trivia = listOf(
            TriviaFact("PRODUCTION", "Filming began in June 2009 in Vienna.")
          ),
          triviaLoading = false,
          onDismiss = {},
          initialTab = PlayerXRayTab.CAST
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("player_xray_overlay").assertExists()
    composeRule.onNodeWithText("Ada Lovelace").assertExists()
    composeRule.onNodeWithText("MATHEMATICIAN").assertExists()

    composeRule.onNodeWithTag("player_xray_tab_trivia").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithText("PRODUCTION").assertExists()
    composeRule.onNodeWithText("Filming began in June 2009 in Vienna.").assertExists()
  }

  @Test
  fun `close button dismisses the overlay`() {
    var dismissed = false
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        var visible by remember { mutableStateOf(true) }
        PlayerXRayOverlay(
          visible = visible,
          title = "Editorial Test Film",
          cast = emptyList(),
          castLoading = false,
          trivia = emptyList(),
          triviaLoading = false,
          onDismiss = {
            dismissed = true
            visible = false
          }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("player_xray_close").performClick()
    composeRule.runOnIdle { assertTrue(dismissed) }

    composeRule.mainClock.advanceTimeBy(400L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("player_xray_overlay").assertDoesNotExist()
  }

  @Test
  fun `loading and empty states show editorial copy`() {
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        PlayerXRayOverlay(
          visible = true,
          title = "Empty Film",
          cast = emptyList(),
          castLoading = true,
          trivia = emptyList(),
          triviaLoading = false,
          onDismiss = {},
          initialTab = PlayerXRayTab.CAST
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Loading cast…").assertExists()

    composeRule.onNodeWithTag("player_xray_tab_trivia").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithText("No trivia yet").assertExists()
    composeRule.onNodeWithText("We couldn't find production notes for this title.").assertExists()
  }

  @Test
  fun `paused trivia snippet chip reports clicks`() {
    var clicked = false
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        PlayerTriviaSnippetChip(
          fact = TriviaFact("PRODUCTION", "Filming began in June 2009 in Vienna."),
          onClick = { clicked = true }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("player_trivia_chip").assertExists().performClick()
    composeRule.runOnIdle { assertTrue(clicked) }
  }
}
