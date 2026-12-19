package io.github.askairt.cineratv.data.provider

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudStreamTitleMatchTest {

  @Test
  fun `case punctuation and a trailing year are ignored`() {
    assertTrue(catalogTitleMatches("Dune (2021)", "DUNE"))
    assertTrue(catalogTitleMatches("Spider-Man: No Way Home", "Spider Man No Way Home"))
  }

  @Test
  fun `sequels do not match their base title`() {
    assertFalse(catalogTitleMatches("Dune", "Dune: Part Two"))
    assertFalse(catalogTitleMatches("The Matrix", "The Matrix Reloaded"))
  }
}
