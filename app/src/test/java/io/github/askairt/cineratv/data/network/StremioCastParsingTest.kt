package io.github.askairt.cineratv.data.network

import io.github.askairt.cineratv.model.CastMember
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StremioCastParsingTest {

  private val client = StremioProtocolClient()

  @Test
  fun `cast details objects carry character and portrait`() {
    val meta = JSONObject(
      """
      {
        "cast": ["Jane Doe"],
        "castDetails": [
          {"name": "Jane Doe", "character": "Detective", "profile_path": "/jane.jpg"},
          {"name": "John Roe", "role": "Partner", "photo": "https://img.example/john.jpg"}
        ]
      }
      """.trimIndent()
    )

    val members = client.parseCastMembers(meta)

    assertEquals(2, members.size)
    assertEquals(
      CastMember("Jane Doe", "Detective", "https://image.tmdb.org/t/p/w185/jane.jpg"),
      members[0]
    )
    assertEquals(
      CastMember("John Roe", "Partner", "https://img.example/john.jpg"),
      members[1]
    )
  }

  @Test
  fun `plain cinemeta cast names produce monogram-only members`() {
    val meta = JSONObject("""{"cast": ["Jane Doe", "John Roe"]}""")

    val members = client.parseCastMembers(meta)

    assertEquals(listOf("Jane Doe", "John Roe"), members.map { it.name })
    assertEquals(listOf(null, null), members.map { it.character })
    assertEquals(listOf(null, null), members.map { it.photoUrl })
  }

  @Test
  fun `credits cast array and protocol relative photos are parsed`() {
    val meta = JSONObject(
      """{"credits": {"cast": [{"name": "Sam Lee", "character": "Pilot", "image": "//cdn.example/sam.png"}]}}"""
    )

    val members = client.parseCastMembers(meta)

    assertEquals(1, members.size)
    assertEquals("Sam Lee", members[0].name)
    assertEquals("Pilot", members[0].character)
    assertEquals("https://cdn.example/sam.png", members[0].photoUrl)
  }

  @Test
  fun `portrait url normalization handles blanks and relative fragments`() {
    assertNull(client.normalizePortraitUrl(null))
    assertNull(client.normalizePortraitUrl("   "))
    assertNull(client.normalizePortraitUrl("not-a-url"))
    assertEquals("/abc.jpg", client.normalizePortraitUrl("/abc.jpg")?.substringAfter("w185"))
  }
}
