package io.github.askairt.cineratv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipSegmentsResolverTest {

  @Test
  fun `parseIntroDbJson handles seconds and milliseconds and skips tiny segments`() {
    val json = """
      {
        "intro": { "start_sec": 5.5, "end_sec": 90.0 },
        "recap": { "start_ms": 0, "end_ms": 1500 },
        "credits": { "start_sec": 1320.0, "end_sec": 1410.0 }
      }
    """.trimIndent()

    val segments = SkipSegmentsResolver.parseIntroDbJson(json)
    assertEquals(2, segments.size)
    assertEquals(SkipSegmentType.INTRO, segments[0].type)
    assertEquals(5_500L, segments[0].startMs)
    assertEquals(90_000L, segments[0].endMs)
    assertEquals(SkipSegmentType.OUTRO, segments[1].type)
    assertEquals(1_320_000L, segments[1].startMs)
    assertEquals(1_410_000L, segments[1].endMs)
  }

  @Test
  fun `parseAniSkipJson parses op ed and recap and ignores not found`() {
    val foundJson = """
      {
        "found": true,
        "results": [
          { "skipType": "op", "interval": { "startTime": 10.2, "endTime": 100.0 } },
          { "skipType": "ed", "interval": { "startTime": 1300.0, "endTime": 1390.5 } },
          { "skipType": "recap", "interval": { "startTime": 0.0, "endTime": 8.0 } }
        ]
      }
    """.trimIndent()

    val segments = SkipSegmentsResolver.parseAniSkipJson(foundJson)
    assertEquals(3, segments.size)
    assertEquals(SkipSegmentType.RECAP, segments[0].type)
    assertEquals(SkipSegmentType.INTRO, segments[1].type)
    assertEquals(10_200L, segments[1].startMs)
    assertEquals(SkipSegmentType.OUTRO, segments[2].type)
    assertEquals(1_390_500L, segments[2].endMs)

    assertTrue(SkipSegmentsResolver.parseAniSkipJson("""{"found":false,"results":[]}""").isEmpty())
  }
}
