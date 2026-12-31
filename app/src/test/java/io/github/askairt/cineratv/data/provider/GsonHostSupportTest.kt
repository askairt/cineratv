package io.github.askairt.cineratv.data.provider

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Test

class GsonHostSupportTest {

  private data class SamplePayload(
    val title: String,
    val year: Int,
    val tags: List<String>
  )

  @Test
  fun `gson host library serializes and deserializes extension payloads`() {
    val gson = Gson()
    val original = SamplePayload(title = "TamilMV", year = 2026, tags = listOf("hd", "ta"))
    val json = gson.toJson(original)
    val decoded = gson.fromJson(json, SamplePayload::class.java)
    assertEquals(original, decoded)

    val listType = object : TypeToken<List<SamplePayload>>() {}.type
    val listJson = gson.toJson(listOf(original))
    val decodedList: List<SamplePayload> = gson.fromJson(listJson, listType)
    assertEquals(listOf(original), decodedList)
  }
}
