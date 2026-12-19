package io.github.askairt.cineratv.data.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderIdsTest {

  @Test
  fun `provider name and URL round-trip`() {
    val id = ProviderIds.encode("Stream Play", "https://example.com/title?id=7&lang=en")
    assertEquals(
      "Stream Play" to "https://example.com/title?id=7&lang=en",
      ProviderIds.decode(id)
    )
  }

  @Test
  fun `unrelated ids are ignored`() {
    assertNull(ProviderIds.decode("tt1375666"))
    assertNull(ProviderIds.decode("provider:only-one-part"))
  }
}
