package io.github.askairt.cineratv.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateParserTest {

  @Test
  fun `newer semantic version is detected`() {
    assertTrue(AppUpdateParser.isNewer("1.2.1", "1.2.0"))
    assertTrue(AppUpdateParser.isNewer("1.10.0", "1.2.0"))
    assertTrue(AppUpdateParser.isNewer("2.0", "1.9.9"))
    assertTrue(AppUpdateParser.isNewer("v1.3.0", "1.2.0"))
    assertFalse(AppUpdateParser.isNewer("1.2.0", "1.2.0"))
    assertFalse(AppUpdateParser.isNewer("1.1.9", "1.2.0"))
    assertFalse(AppUpdateParser.isNewer("1.2.0", "1.2"))
  }

  @Test
  fun `newer date-based version including same-day suffix is detected`() {
    assertTrue(AppUpdateParser.isNewer("261224-11", "261224-10"))
    assertTrue(AppUpdateParser.isNewer("261224-10", "1.9.2"))
    assertFalse(AppUpdateParser.isNewer("261224-10", "261224-10"))
    assertFalse(AppUpdateParser.isNewer("261223-99", "261224-10"))
  }

  @Test
  fun `time-based YYMMDD-HHMM versions compare against earlier two-digit suffixes`() {
    assertTrue(AppUpdateParser.isNewer("261225-0022", "261224-73"))
    assertTrue(AppUpdateParser.isNewer("261225-0023", "261225-0022"))
    assertTrue(AppUpdateParser.isNewer("261225-1230", "261225-0022"))
    assertFalse(AppUpdateParser.isNewer("261225-0022", "261225-0022"))
    assertFalse(AppUpdateParser.isNewer("261225-0022", "261225-0023"))
  }

  @Test
  fun `receiver apk is never chosen as the phone update`() {
    val json = """
      {
        "tag_name": "v261224-10",
        "name": "Cinera TV v261224-10",
        "assets": [
          {
            "name": "CineraTV-Receiver-v261224-10-release.apk",
            "size": 111,
            "browser_download_url": "https://example.test/CineraTV-Receiver-v261224-10-release.apk"
          },
          {
            "name": "CineraTV-v261224-10-release.apk",
            "size": 222,
            "browser_download_url": "https://example.test/CineraTV-v261224-10-release.apk"
          }
        ]
      }
    """.trimIndent()

    val info = AppUpdateParser.parseRelease(json)
    assertNotNull(info)
    assertEquals("https://example.test/CineraTV-v261224-10-release.apk", info!!.apkUrl)
    assertEquals(222L, info.apkSizeBytes)
  }

  @Test
  fun `release json is parsed with apk asset and changelog`() {
    val json = """
      {
        "tag_name": "v1.3.0",
        "name": "Cinera TV v1.3.0",
        "body": "### Added\n- In-app updates",
        "html_url": "https://github.com/askairt/cineratv/releases/tag/v1.3.0",
        "assets": [
          {
            "name": "CineraTV-1.3.0.aab",
            "size": 111,
            "browser_download_url": "https://example.test/CineraTV-1.3.0.aab"
          },
          {
            "name": "CineraTV-1.3.0.apk",
            "size": 222,
            "browser_download_url": "https://example.test/CineraTV-1.3.0.apk"
          }
        ]
      }
    """.trimIndent()

    val info = AppUpdateParser.parseRelease(json)
    assertNotNull(info)
    info!!
    assertEquals("1.3.0", info.version)
    assertEquals("v1.3.0", info.tagName)
    assertEquals("Cinera TV v1.3.0", info.title)
    assertEquals("### Added\n- In-app updates", info.changelog)
    assertEquals("https://example.test/CineraTV-1.3.0.apk", info.apkUrl)
    assertEquals(222L, info.apkSizeBytes)
    assertEquals("https://github.com/askairt/cineratv/releases/tag/v1.3.0", info.htmlUrl)
  }

  @Test
  fun `release without apk asset still parses with null url`() {
    val json = """
      {
        "tag_name": "v1.3.0",
        "body": "",
        "assets": [
          { "name": "notes.txt", "size": 5, "browser_download_url": "https://example.test/notes.txt" }
        ]
      }
    """.trimIndent()

    val info = AppUpdateParser.parseRelease(json)
    assertNotNull(info)
    assertNull(info!!.apkUrl)
    assertEquals(0L, info.apkSizeBytes)
  }

  @Test
  fun `invalid payload yields null`() {
    assertNull(AppUpdateParser.parseRelease("not json"))
    assertNull(AppUpdateParser.parseRelease("{}"))
  }
}
