package io.github.askairt.cineratv.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.askairt.cineratv.data.update.UpdateInfo
import io.github.askairt.cineratv.ui.theme.CineraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1000dp-h800dp")
class AppUpdateDialogTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val sampleInfo = UpdateInfo(
    version = "261231-2330",
    tagName = "v261231-2330",
    title = "Cinera TV v261231-2330",
    changelog = "### Fixed\n- Fire TV remote navigation\n- TAMILMV plugin loading",
    apkUrl = "https://example.test/CineraTV-v261231-2330-release.apk",
    apkSizeBytes = 12_500_000L,
    htmlUrl = "https://github.com/askairt/cineratv/releases/tag/v261231-2330"
  )

  @Test
  fun `optional update shows changelog, Update Now, and Later buttons`() {
    var updateClicks = 0
    var laterClicks = 0

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        AppUpdateDialog(
          info = sampleInfo,
          currentVersion = "261229-0907",
          isForced = false,
          isDownloading = false,
          bytesDone = 0L,
          bytesTotal = sampleInfo.apkSizeBytes,
          readyToInstall = false,
          statusMessage = null,
          isError = false,
          onUpdateNow = { updateClicks++ },
          onInstallNow = {},
          onLater = { laterClicks++ }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("update_dialog").assertExists()
    composeRule.onNodeWithText("Update Available").assertExists()
    composeRule.onNodeWithTag("update_dialog_changelog").assertExists()
    composeRule.onNodeWithText(sampleInfo.changelog).assertExists()
    composeRule.onNodeWithTag("update_dialog_later").assertExists()
    composeRule.onNodeWithTag("update_dialog_update").assertExists()

    composeRule.onNodeWithTag("update_dialog_update").performClick()
    composeRule.waitForIdle()
    assertEquals(1, updateClicks)

    composeRule.onNodeWithTag("update_dialog_later").performClick()
    composeRule.waitForIdle()
    assertEquals(1, laterClicks)
  }

  @Test
  fun `forced update hides Later button and shows required notice`() {
    var updateClicks = 0

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        AppUpdateDialog(
          info = sampleInfo.copy(forceUpdate = true),
          currentVersion = "261229-0907",
          isForced = true,
          isDownloading = false,
          bytesDone = 0L,
          bytesTotal = sampleInfo.apkSizeBytes,
          readyToInstall = false,
          statusMessage = null,
          isError = false,
          onUpdateNow = { updateClicks++ },
          onInstallNow = {},
          onLater = {}
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithText("Update Required").assertExists()
    composeRule.onNodeWithTag("update_dialog_forced_notice").assertExists()
    composeRule.onNodeWithTag("update_dialog_later").assertDoesNotExist()
    composeRule.onNodeWithTag("update_dialog_update").performClick()
    composeRule.waitForIdle()
    assertEquals(1, updateClicks)
  }

  @Test
  fun `downloading and ready states show progress and install action`() {
    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        AppUpdateDialog(
          info = sampleInfo,
          currentVersion = "261229-0907",
          isForced = false,
          isDownloading = true,
          bytesDone = 6_250_000L,
          bytesTotal = 12_500_000L,
          readyToInstall = false,
          statusMessage = "Downloading 261231-2330…",
          isError = false,
          onUpdateNow = {},
          onInstallNow = {},
          onLater = {}
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("update_dialog_progress").assertExists()
    composeRule.onNodeWithTag("update_dialog_later").assertDoesNotExist()
    composeRule.onNodeWithTag("update_dialog_update").assertDoesNotExist()
  }

  @Test
  fun `ready to install state triggers onInstallNow`() {
    var installClicks = 0

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        AppUpdateDialog(
          info = sampleInfo,
          currentVersion = "261229-0907",
          isForced = true,
          isDownloading = false,
          bytesDone = 12_500_000L,
          bytesTotal = 12_500_000L,
          readyToInstall = true,
          statusMessage = "Download complete. Starting installer…",
          isError = false,
          onUpdateNow = {},
          onInstallNow = { installClicks++ },
          onLater = {}
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("update_dialog_install").performClick()
    composeRule.waitForIdle()
    assertEquals(1, installClicks)
  }
}
