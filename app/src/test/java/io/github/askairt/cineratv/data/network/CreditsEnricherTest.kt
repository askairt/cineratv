package io.github.askairt.cineratv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CreditsEnricherTest {

  @Test
  fun `parseTvMazeCredits extracts full cast with portraits and crew names`() {
    val json = """
      {
        "_embedded": {
          "cast": [
            {
              "person": {
                "name": "Bryan Cranston",
                "image": { "medium": "https://static.tvmaze.com/1.jpg" }
              },
              "character": { "name": "Walter White" }
            },
            {
              "person": { "name": "Aaron Paul" },
              "character": { "name": "Jesse Pinkman" }
            }
          ],
          "crew": [
            { "type": "Creator", "person": { "name": "Vince Gilligan" } },
            { "type": "Executive Producer", "person": { "name": "Mark Johnson" } },
            { "type": "Producer", "person": { "name": "Melissa Bernstein" } },
            { "type": "Director", "person": { "name": "Michelle MacLaren" } },
            { "type": "Music", "person": { "name": "Dave Porter" } }
          ]
        }
      }
    """.trimIndent()

    val credits = CreditsEnricher.parseTvMazeCredits(json)
    assertNotNull(credits)
    assertEquals(2, credits!!.castMembers.size)
    assertEquals("Bryan Cranston", credits.castMembers[0].name)
    assertEquals("Walter White", credits.castMembers[0].character)
    assertEquals("https://static.tvmaze.com/1.jpg", credits.castMembers[0].photoUrl)
    assertNull(credits.castMembers[1].photoUrl)
    assertEquals(listOf("Michelle MacLaren"), credits.directors)
    assertEquals(listOf("Vince Gilligan", "Mark Johnson", "Melissa Bernstein"), credits.producers)
  }

  @Test
  fun `parseWikidataCredits deduplicates cast skips QIDs and normalizes commons thumbs`() {
    val json = """
      {
        "results": {
          "bindings": [
            {
              "kind": { "value": "cast" },
              "personLabel": { "value": "Josh Brolin" },
              "roleLabel": { "value": "Gurney Halleck" },
              "image": { "value": "http://commons.wikimedia.org/wiki/Special:FilePath/Josh_Brolin.jpg" }
            },
            {
              "kind": { "value": "cast" },
              "personLabel": { "value": "Josh Brolin" }
            },
            {
              "kind": { "value": "cast" },
              "personLabel": { "value": "Q123456" }
            },
            {
              "kind": { "value": "director" },
              "personLabel": { "value": "Denis Villeneuve" }
            },
            {
              "kind": { "value": "producer" },
              "personLabel": { "value": "Mary Parent" }
            }
          ]
        }
      }
    """.trimIndent()

    val credits = CreditsEnricher.parseWikidataCredits(json)
    assertNotNull(credits)
    assertEquals(1, credits!!.castMembers.size)
    assertEquals("Josh Brolin", credits.castMembers[0].name)
    assertEquals("Gurney Halleck", credits.castMembers[0].character)
    assertEquals(
      "https://commons.wikimedia.org/wiki/Special:FilePath/Josh_Brolin.jpg?width=300",
      credits.castMembers[0].photoUrl
    )
    assertEquals(listOf("Denis Villeneuve"), credits.directors)
    assertEquals(listOf("Mary Parent"), credits.producers)
  }
}
