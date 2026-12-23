package io.github.askairt.cineratv.data.network

import io.github.askairt.cineratv.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TriviaResolverTest {

  @Test
  fun `extract builds editorial facts from intro and preferred sections`() {
    val text = """
      Inception is a 2010 science fiction action film written and directed by Christopher Nolan.[1] It stars Leonardo DiCaprio as a professional thief who steals information by infiltrating the subconscious.

      == Plot ==
      Dom Cobb and his team execute a heist inside a target's mind. The plot section should never be shown as trivia.

      == Production ==
      Principal photography began in June 2009 and lasted six months.[2] The cast trained for weeks to perform their own stunts. Filming took place in six countries, including Canada, France, and Japan.<ref name="x">ref</ref>

      == Cast ==
      Leonardo DiCaprio as Dom Cobb.

      == Reception ==
      The film grossed over ${'$'}836 million worldwide.[3] Critics praised its originality and visual effects.
    """.trimIndent()

    val facts = TriviaResolver.extractFactsFromExtract(text)

    assertTrue("expected 3-6 facts but got ${facts.size}", facts.size in 3..6)
    assertTrue(facts.any { it.category == "BACKGROUND" })
    assertTrue(facts.any { it.category == "PRODUCTION" })
    assertTrue(facts.any { it.category == "RECEPTION" })
    assertFalse(facts.any { it.text.contains("heist inside a target") })
    assertFalse(facts.any { it.text.contains("Leonardo DiCaprio as Dom Cobb") })
    assertFalse(facts.any { it.text.contains("[1]") || it.text.contains("[2]") || it.text.contains("[3]") })
    assertFalse(facts.any { it.text.contains("<ref") || it.text.contains("&nbsp;") })
    assertFalse(facts.any { it.text.contains("  ") })
  }

  @Test
  fun `sanitize strips citations tags templates entities and extra whitespace`() {
    val raw = "  Filming&nbsp;began in <b>June 2009</b>.[1][nb 2] &quot;Tokyo&quot; &#8212; {{cite web}}  Done.  "

    val clean = TriviaResolver.sanitizeFactText(raw)

    assertEquals(
      "Filming began in June 2009. \"Tokyo\" — Done.",
      clean
    )
    assertFalse(clean.contains("&nbsp;"))
    assertFalse(clean.contains("<b>"))
    assertFalse(clean.contains("[1]"))
    assertFalse(clean.contains("[nb 2]"))
    assertFalse(clean.contains("  "))
    assertTrue(clean.contains("\"Tokyo\""))
    assertTrue(clean.contains("—"))
  }

  @Test
  fun `parse response json handles formatversion two arrays and legacy maps`() {
    val modern = """
      {
        "query": {
          "pages": [
            {
              "title": "Test Film",
              "extract": "Test Film is a 2020 drama film directed by A. Director.\n\n== Production ==\nFilming took place in Vienna during the summer of 2019.[1] The crew built practical sets.\n\n== Release ==\nThe film premiered at a festival in September 2020. It opened in theatres the next month."
            }
          ]
        }
      }
    """.trimIndent()
    val legacy = """
      {
        "query": {
          "pages": {
            "12345": {
              "title": "Legacy Film",
              "extract": "Legacy Film is a 1995 thriller film.\n\n== Production ==\nThe movie was shot on location in Chicago. Principal photography wrapped in eight weeks during the winter."
            }
          }
        }
      }
    """.trimIndent()

    val modernFacts = TriviaResolver.parseResponseJson(modern)
    val legacyFacts = TriviaResolver.parseResponseJson(legacy)

    assertTrue(modernFacts.size in 3..6)
    assertTrue(modernFacts.any { it.category == "PRODUCTION" })
    assertTrue(modernFacts.any { it.text.contains("Vienna") })
    assertTrue(legacyFacts.isNotEmpty())
    assertTrue(legacyFacts.any { it.text.contains("Chicago") })
  }

  @Test
  fun `malformed and empty responses fail silently`() {
    assertTrue(TriviaResolver.parseResponseJson("").isEmpty())
    assertTrue(TriviaResolver.parseResponseJson("{not json").isEmpty())
    assertTrue(TriviaResolver.parseResponseJson("""{"query":{"pages":[]}}""").isEmpty())
    assertTrue(TriviaResolver.extractFactsFromExtract("   ").isEmpty())
  }

  @Test
  fun `facts are deduped capped at six and stay within length budget`() {
    val longSentence = "This production note describes an unusually detailed sequence of events that keeps going with extra clauses and context so that the resulting editorial fact must be trimmed to fit within a single comfortable card width for the X-Ray panel on a phone screen while still reading naturally."
    val sections = buildString {
      appendLine("Test Film is a 2020 drama film written and directed by A. Director. It was produced by B. Producer.")
      appendLine()
      appendLine("== Production ==")
      appendLine("$longSentence.")
      appendLine("The cast rehearsed for six weeks before shooting began.[1] The score was recorded with a full orchestra.")
      appendLine("The cast rehearsed for six weeks before shooting began.[2] Additional photography happened a year later.")
      appendLine()
      appendLine("== Development ==")
      appendLine("The script was written in 2015 and revised several times. A second draft added the heist subplot.")
      appendLine()
      appendLine("== Legacy ==")
      appendLine("The film influenced a wave of similar thrillers. It is frequently cited in retrospectives.")
      appendLine()
      appendLine("== References ==")
      appendLine("Reference entry should never appear in trivia cards.")
    }

    val facts = TriviaResolver.extractFactsFromExtract(sections)

    assertTrue("expected at least 3 facts but got ${facts.size}", facts.size >= 3)
    assertTrue("facts must be capped at 6 but got ${facts.size}", facts.size <= 6)
    assertEquals(facts.size, facts.map { it.text.lowercase() }.distinct().size)
    assertTrue(facts.all { it.text.length <= 241 })
    assertFalse(facts.any { it.text.contains("Reference entry") })
  }

  @Test
  fun `sentences split around abbreviations and initials correctly`() {
    val sentences = TriviaResolver.splitSentences(
      "The scene was shot at a U.S. Army base in Texas. Director J. Smith praised the crew. It won two awards."
    )

    assertEquals(3, sentences.size)
    assertTrue(sentences[0].contains("U.S. Army base"))
    assertTrue(sentences[1].contains("J. Smith"))
  }

  @Test
  fun `heading categories map to editorial badges`() {
    assertEquals("BACKGROUND", TriviaResolver.categoryForHeading(null))
    assertEquals("BACKGROUND", TriviaResolver.categoryForHeading("Background"))
    assertEquals("PRODUCTION", TriviaResolver.categoryForHeading("Production"))
    assertEquals("PRODUCTION", TriviaResolver.categoryForHeading("Filming"))
    assertEquals("CASTING", TriviaResolver.categoryForHeading("Casting"))
    assertEquals("MUSIC", TriviaResolver.categoryForHeading("Music"))
    assertEquals("RELEASE", TriviaResolver.categoryForHeading("Release"))
    assertEquals("RECEPTION", TriviaResolver.categoryForHeading("Box office"))
    assertEquals("LEGACY", TriviaResolver.categoryForHeading("Legacy"))
    assertEquals("TRIVIA", TriviaResolver.categoryForHeading("Trivia"))
  }

  @Test
  fun `episode subtitle parses title and steers series search query`() {
    assertEquals("The Pilot", TriviaResolver.parseEpisodeTitle("S01E02 • The Pilot"))
    assertEquals("Half Loop", TriviaResolver.parseEpisodeTitle("S2E9 - Half Loop"))
    assertEquals(null, TriviaResolver.parseEpisodeTitle("BluRay 1080p"))
    assertEquals(null, TriviaResolver.parseEpisodeTitle(null))

    assertEquals(
      "Severance Half Loop TV episode",
      TriviaResolver.buildSearchQuery("Severance", "2022", MediaType.SERIES, "Half Loop")
    )
    assertEquals(
      "The Matrix 1999 film",
      TriviaResolver.buildSearchQuery("The Matrix", "1999", MediaType.MOVIE, "Opening Scene")
    )
  }

  @Test
  fun `search query and url include year media type and user agent endpoint`() {
    assertEquals(
      "The Matrix 1999 film",
      TriviaResolver.buildSearchQuery("  The Matrix  ", "1999", MediaType.MOVIE)
    )
    assertEquals(
      "Severance 2022 TV series",
      TriviaResolver.buildSearchQuery("Severance", "2022", MediaType.SERIES)
    )
    assertEquals(
      "Dune",
      TriviaResolver.buildSearchQuery("Dune", "unknown", null)
    )

    val url = TriviaResolver.buildSearchUrl("The Matrix 1999 film")
    assertTrue(url.startsWith("https://en.wikipedia.org/w/api.php?"))
    assertTrue(url.contains("explaintext=1"))
    assertTrue(url.contains("generator=search"))
    assertTrue(url.contains("The+Matrix+1999+film"))
  }
}
