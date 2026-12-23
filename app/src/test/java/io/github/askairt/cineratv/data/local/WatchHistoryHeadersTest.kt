package io.github.askairt.cineratv.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WatchHistoryHeadersTest {

  @Test
  fun `empty headers encode to null and null decodes to empty map`() {
    assertNull(encodeHeadersJson(emptyMap()))
    assertTrue(decodeHeadersJson(null).isEmpty())
    assertTrue(decodeHeadersJson("").isEmpty())
    assertTrue(decodeHeadersJson("not-json").isEmpty())
  }

  @Test
  fun `headers round-trip through json preserving referer and origin`() {
    val input = mapOf(
      "Referer" to "https://vidhost.example/embed/123",
      "Origin" to "https://vidhost.example",
      "User-Agent" to "CineraTV/1.8"
    )
    val encoded = encodeHeadersJson(input)
    val decoded = decodeHeadersJson(encoded)
    assertEquals(input, decoded)
  }
}
