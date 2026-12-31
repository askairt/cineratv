package io.github.askairt.cineratv.ui.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import io.github.askairt.cineratv.data.diagnostics.DiagnosticReport
import io.github.askairt.cineratv.ui.theme.CineraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1000dp-h800dp")
class IssueReportDialogTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val sampleReport = DiagnosticReport(
    environment = "App: Cinera TV 261229-0907",
    crashLog = null,
    recentLogs = "12-31 23:00:00 I/CineraPlayer: ready",
    fullText = "## Environment\nApp: Cinera TV 261229-0907\n\n## Recent Logs\n```\n12-31 23:00:00 I/CineraPlayer: ready\n```"
  )

  @Test
  fun `dialog collects logs, toggles log inclusion, and invokes GitHub, copy, share, and close actions`() {
    var openedTitle = ""
    var openedDesc = ""
    var openedIncludeLogs = false
    var copied = 0
    var shared = 0
    var closed = 0

    composeRule.setContent {
      CineraTheme(darkTheme = true) {
        IssueReportDialog(
          onDismiss = { closed++ },
          collectReport = { sampleReport },
          onOpenGitHub = { title, desc, includeLogs, _ ->
            openedTitle = title
            openedDesc = desc
            openedIncludeLogs = includeLogs
            "Opened GitHub issue page."
          },
          onCopyLog = {
            copied++
            "Copied log."
          },
          onShareLog = {
            shared++
            "Shared log."
          }
        )
      }
    }
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("issue_report_dialog").assertExists()
    composeRule.onNodeWithTag("issue_report_log_preview").assertExists()

    composeRule.onNodeWithTag("issue_report_title").performTextInput("Stream fails")
    composeRule.onNodeWithTag("issue_report_description").performTextInput("404 on TamilMV")
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("issue_report_copy_log").performClick()
    composeRule.waitForIdle()
    assertEquals(1, copied)
    composeRule.onNodeWithText("Copied log.").assertExists()

    composeRule.onNodeWithTag("issue_report_share_log").performClick()
    composeRule.waitForIdle()
    assertEquals(1, shared)
    composeRule.onNodeWithText("Shared log.").assertExists()

    // Toggle logs off and verify preview hides
    composeRule.onNodeWithTag("issue_report_include_logs").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("issue_report_log_preview").assertDoesNotExist()

    // Toggle logs back on and submit GitHub issue
    composeRule.onNodeWithTag("issue_report_include_logs").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("issue_report_open_github").performClick()
    composeRule.waitForIdle()

    assertEquals("Stream fails", openedTitle)
    assertEquals("404 on TamilMV", openedDesc)
    assertTrue(openedIncludeLogs)
    composeRule.onNodeWithText("Opened GitHub issue page.").assertExists()

    composeRule.onNodeWithTag("issue_report_close").performClick()
    composeRule.waitForIdle()
    assertEquals(1, closed)
  }
}
