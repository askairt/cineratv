package io.github.askairt.cineratv.ui.player

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import io.github.askairt.cineratv.player.TorrentStreamState
import io.github.askairt.cineratv.ui.components.TvActionButton
import io.github.askairt.cineratv.ui.theme.CineraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp")
class PlayerOverlayRemoteTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun `select button on focused play pause toggles playback instead of backing out`() {
    var backClicks = 0
    var playToggleClicks = 0
    val playPauseRequester = FocusRequester()

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        PlayerOverlay(
          title = "Test Movie",
          subtitle = "1080p",
          isPlaying = true,
          isBuffering = false,
          currentPositionMs = 10_000L,
          durationMs = 120_000L,
          playbackSpeed = 1.0f,
          screenMode = PlayerScreenMode.FIT,
          telemetryEnabled = false,
          torrentState = TorrentStreamState.Idle,
          isSeries = false,
          audioTrackCount = 1,
          subtitleLabel = null,
          onBack = { backClicks++ },
          onCast = {},
          onPictureInPicture = {},
          onTogglePlay = { playToggleClicks++ },
          onSeek = {},
          onSeekRelative = {},
          onOpenAudio = {},
          onOpenSubtitles = {},
          onToggleTelemetry = {},
          onCycleScreenMode = {},
          onCycleSpeed = {},
          onOpenEpisodes = {},
          onOpenSources = {},
          playPauseFocusRequester = playPauseRequester
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.runOnIdle { playPauseRequester.requestFocus() }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("player_play_pause_button")
      .assertIsFocused()
      .performKeyInput { pressKey(Key.DirectionCenter) }
    composeRule.waitForIdle()

    assertEquals(1, playToggleClicks)
    assertEquals(0, backClicks)
  }

  @Test
  fun `select button on focused rail chip triggers action`() {
    var subtitleClicks = 0
    var backClicks = 0

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        PlayerOverlay(
          title = "Test Movie",
          subtitle = "",
          isPlaying = true,
          isBuffering = false,
          currentPositionMs = 0L,
          durationMs = 100_000L,
          playbackSpeed = 1.0f,
          screenMode = PlayerScreenMode.FIT,
          telemetryEnabled = false,
          torrentState = TorrentStreamState.Idle,
          isSeries = false,
          audioTrackCount = 1,
          subtitleLabel = null,
          onBack = { backClicks++ },
          onCast = {},
          onPictureInPicture = {},
          onTogglePlay = {},
          onSeek = {},
          onSeekRelative = {},
          onOpenAudio = {},
          onOpenSubtitles = { subtitleClicks++ },
          onToggleTelemetry = {},
          onCycleScreenMode = {},
          onCycleSpeed = {},
          onOpenEpisodes = {},
          onOpenSources = {}
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("player_subtitles_button")
      .requestFocus()
      .assertIsFocused()
      .performKeyInput { pressKey(Key.DirectionCenter) }
    composeRule.waitForIdle()

    assertEquals(1, subtitleClicks)
    assertEquals(0, backClicks)
  }

  @Test
  fun `select button on focused TvActionButton triggers click`() {
    var clicks = 0

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        TvActionButton(
          label = "Skip Intro",
          onClick = { clicks++ },
          tag = "test_tv_action"
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("test_tv_action")
      .onChild()
      .requestFocus()
      .assertIsFocused()
      .performKeyInput { pressKey(Key.DirectionCenter) }
    composeRule.waitForIdle()

    assertEquals(1, clicks)
  }
}
