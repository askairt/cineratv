package io.github.askairt.cineratv.data.diagnostics

import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IssueReportBuilderTest {

  @Test
  fun `redactSensitive strips auth headers, cookies, bearer tokens, and query secrets`() {
    val raw = """
      Authorization: Bearer super_secret_token_123456
      Cookie: session=abc123; theme=dark
      GET https://example.test/api?token=my_secret_tok&api_key=key9876&password=pw123&ok=1
    """.trimIndent()

    val redacted = IssueReportBuilder.redactSensitive(raw)
    assertFalse(redacted.contains("super_secret_token_123456"))
    assertFalse(redacted.contains("abc123"))
    assertFalse(redacted.contains("my_secret_tok"))
    assertFalse(redacted.contains("key9876"))
    assertFalse(redacted.contains("pw123"))
    assertTrue(redacted.contains("[REDACTED]"))
    assertTrue(redacted.contains("ok=1"))
  }

  @Test
  fun `buildIssueBody keeps newest log tail when exceeding maxChars`() {
    val oldLogs = (1..80).joinToString("\n") { "line-$it-padding-to-trigger-truncation-earlier" }
    val body = IssueReportBuilder.buildIssueBody(
      description = "Playback fails on Fire TV",
      environment = "App: Cinera TV 261229-0907",
      crashLog = null,
      recentLogs = oldLogs,
      includeLogs = true,
      maxChars = 600
    )

    assertTrue(body.length <= 600)
    assertTrue(body.contains("Playback fails on Fire TV"))
    assertTrue(body.contains("... (earlier lines truncated; full log copied/saved)"))
    assertTrue(body.contains("line-80-padding-to-trigger-truncation-earlier"))
    assertFalse(body.contains("line-1-padding-to-trigger-truncation-earlier"))
  }

  @Test
  fun `buildIssueBody omits logs when includeLogs is false`() {
    val body = IssueReportBuilder.buildIssueBody(
      description = "UI issue",
      environment = "Device: Pixel",
      crashLog = "Exception here",
      recentLogs = "Log line",
      includeLogs = false
    )

    assertTrue(body.contains("UI issue"))
    assertTrue(body.contains("Device: Pixel"))
    assertFalse(body.contains("Exception here"))
    assertFalse(body.contains("Log line"))
  }

  @Test
  fun `buildGitHubIssueUrl encodes title, body, and bug label`() {
    val url = IssueReportBuilder.buildGitHubIssueUrl(
      title = "Fire TV remote broken",
      body = "Line 1\nLine 2"
    )

    assertTrue(url.startsWith("${IssueReportBuilder.GITHUB_NEW_ISSUE_URL}?"))
    assertTrue(url.contains("title=Fire%20TV%20remote%20broken"))
    assertTrue(url.contains("labels=bug"))
    val decodedBody = URLDecoder.decode(url.substringAfter("body=").substringBefore("&"), "UTF-8")
    assertEquals("Line 1\nLine 2", decodedBody)
  }
}
