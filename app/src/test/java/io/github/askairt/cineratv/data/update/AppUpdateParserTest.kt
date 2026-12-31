package io.github.askairt.cineratv.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateParserTest {

  private val version = "261225-0023"
  private val tag = "v$version"

  private fun releaseJson(vararg assets: Pair<String, Long>): String {
    val assetJson = assets.joinToString(",") { (name, size) ->
      """{"name":"$name","size":$size,"browser_download_url":"https://example.test/$name"}"""
    }
    return """
      {
        "tag_name": "$tag",
        "name": "Cinera TV $tag",
        "body": "",
        "html_url": "https://github.com/askairt/cineratv/releases/tag/$tag",
        "assets": [$assetJson]
      }
    """.trimIndent()
  }

  private fun url(name: String) = "https://example.test/$name"

  private val receiverName = "CineraTV-Receiver-$tag-release.apk"
  private val universalName = "CineraTV-$tag-release.apk"
  private val arm64Name = "CineraTV-$tag-arm64-v8a-release.apk"
  private val armv7Name = "CineraTV-$tag-armeabi-v7a-release.apk"
  private val x86Name = "CineraTV-$tag-x86-release.apk"
  private val x86_64Name = "CineraTV-$tag-x86_64-release.apk"

  private fun splitReleaseJson(vararg extraNames: String): String {
    val assets = buildList {
      add(receiverName to 100L)
      add(universalName to 200L)
      add(arm64Name to 201L)
      add(armv7Name to 202L)
      add(x86Name to 203L)
      add(x86_64Name to 204L)
      extraNames.forEach { add(it to 300L) }
    }
    return releaseJson(*assets.toTypedArray())
  }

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

  @Test
  fun `arm64 device picks arm64 split over universal`() {
    val info = AppUpdateParser.parseRelease(
      splitReleaseJson(),
      supportedAbis = listOf("arm64-v8a")
    )
    assertNotNull(info)
    assertEquals(url(arm64Name), info!!.apkUrl)
    assertEquals(201L, info.apkSizeBytes)
  }

  @Test
  fun `device abi preference order wins over asset order`() {
    val info = AppUpdateParser.parseRelease(
      splitReleaseJson(),
      supportedAbis = listOf("armeabi-v7a", "arm64-v8a")
    )
    assertNotNull(info)
    assertEquals(url(armv7Name), info!!.apkUrl)
    assertEquals(202L, info.apkSizeBytes)
  }

  @Test
  fun `x86_64 device prefers x86_64 split and does not pick x86`() {
    val info = AppUpdateParser.parseRelease(
      splitReleaseJson(),
      supportedAbis = listOf("x86_64", "x86")
    )
    assertNotNull(info)
    assertEquals(url(x86_64Name), info!!.apkUrl)
    assertEquals(204L, info.apkSizeBytes)
  }

  @Test
  fun `x86_64 device falls back to universal instead of x86 split`() {
    val json = releaseJson(
      receiverName to 100L,
      x86Name to 203L,
      universalName to 200L
    )
    val info = AppUpdateParser.parseRelease(json, supportedAbis = listOf("x86_64"))
    assertNotNull(info)
    assertEquals(url(universalName), info!!.apkUrl)
    assertEquals(200L, info.apkSizeBytes)
  }

  @Test
  fun `falls back to universal when device abi has no split`() {
    val info = AppUpdateParser.parseRelease(
      splitReleaseJson(),
      supportedAbis = listOf("riscv64")
    )
    assertNotNull(info)
    assertEquals(url(universalName), info!!.apkUrl)
    assertEquals(200L, info.apkSizeBytes)
  }

  @Test
  fun `legacy single apk release still works with abi list`() {
    val legacyName = "CineraTV-$tag-release.apk"
    val json = releaseJson(
      receiverName to 100L,
      legacyName to 222L
    )
    val info = AppUpdateParser.parseRelease(json, supportedAbis = listOf("arm64-v8a"))
    assertNotNull(info)
    assertEquals(url(legacyName), info!!.apkUrl)
    assertEquals(222L, info.apkSizeBytes)
  }

  @Test
  fun `receiver apk is never selected even when it matches requested abi`() {
    val json = releaseJson(
      "CineraTV-Receiver-$tag-arm64-v8a-release.apk" to 100L,
      arm64Name to 201L
    )
    val info = AppUpdateParser.parseRelease(json, supportedAbis = listOf("arm64-v8a"))
    assertNotNull(info)
    assertEquals(url(arm64Name), info!!.apkUrl)
    assertEquals(201L, info.apkSizeBytes)
  }

  @Test
  fun `receiver only release yields no apk`() {
    val json = releaseJson(receiverName to 100L)
    val info = AppUpdateParser.parseRelease(json, supportedAbis = listOf("arm64-v8a"))
    assertNotNull(info)
    assertNull(info!!.apkUrl)
    assertEquals(0L, info.apkSizeBytes)
  }

  @Test
  fun `empty or unknown supported abis picks universal over splits`() {
    val json = splitReleaseJson()
    assertEquals(url(universalName), AppUpdateParser.parseRelease(json)!!.apkUrl)
    assertEquals(
      url(universalName),
      AppUpdateParser.parseRelease(json, supportedAbis = emptyList())!!.apkUrl
    )
    assertEquals(
      url(universalName),
      AppUpdateParser.parseRelease(json, supportedAbis = listOf("unknown-abi"))!!.apkUrl
    )
  }

  @Test
  fun `forced update and min-version directives are parsed and stripped from changelog`() {
    val json = """
      {
        "tag_name": "v261230-1200",
        "name": "Cinera TV v261230-1200",
        "body": "<!-- force-update: true -->\n<!-- min-version: 261229-0907 -->\n### Fixed\n- Fire TV remote navigation\n- TAMILMV Gson crash",
        "html_url": "https://github.com/askairt/cineratv/releases/tag/v261230-1200",
        "assets": [
          {
            "name": "CineraTV-v261230-1200-release.apk",
            "size": 500,
            "browser_download_url": "https://example.test/CineraTV-v261230-1200-release.apk"
          }
        ]
      }
    """.trimIndent()

    val info = AppUpdateParser.parseRelease(json)!!
    assertTrue(info.forceUpdate)
    assertEquals("261229-0907", info.minVersion)
    assertEquals("### Fixed\n- Fire TV remote navigation\n- TAMILMV Gson crash", info.changelog)
  }

  @Test
  fun `title or body tag enables forced update without min version`() {
    val json = """
      {
        "tag_name": "v261230-1200",
        "name": "Cinera TV v261230-1200 [FORCE UPDATE]",
        "body": "### Fixed\n- Critical patch",
        "assets": []
      }
    """.trimIndent()

    val info = AppUpdateParser.parseRelease(json)!!
    assertTrue(info.forceUpdate)
    assertNull(info.minVersion)
    assertEquals("### Fixed\n- Critical patch", info.changelog)
  }

  @Test
  fun `isForced honors forceUpdate flag and minVersion threshold`() {
    val flagForced = UpdateInfo(
      version = "261230-1200",
      tagName = "v261230-1200",
      title = "Cinera TV",
      changelog = "",
      apkUrl = null,
      apkSizeBytes = 0L,
      htmlUrl = "",
      forceUpdate = true
    )
    assertTrue(AppUpdateParser.isForced(flagForced, "261225-1012"))
    assertFalse(AppUpdateParser.isForced(flagForced, "261230-1200"))
    assertFalse(AppUpdateParser.isForced(flagForced, "261231-0001"))

    val minVerForced = UpdateInfo(
      version = "261230-1200",
      tagName = "v261230-1200",
      title = "Cinera TV",
      changelog = "",
      apkUrl = null,
      apkSizeBytes = 0L,
      htmlUrl = "",
      forceUpdate = false,
      minVersion = "261229-0907"
    )
    assertTrue(AppUpdateParser.isForced(minVerForced, "261225-1012"))
    assertFalse(AppUpdateParser.isForced(minVerForced, "261229-0907"))
    assertFalse(AppUpdateParser.isForced(minVerForced, "261230-0100"))
  }
}
