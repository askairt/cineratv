package io.github.askairt.cineratv.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Consumer
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubtitleOffsetParserFactoryTest {

  private val srt = """
    1
    00:00:01,000 --> 00:00:03,000
    First cue

    2
    00:00:04,000 --> 00:00:05,500
    Second cue
  """.trimIndent() + "\n"

  private val singleCueSrt = """
    1
    00:00:01,000 --> 00:00:02,000
    Only cue
  """.trimIndent() + "\n"

  private val seekSrt = """
    1
    00:00:09,800 --> 00:00:10,000
    Just before the seek target

    2
    00:00:10,200 --> 00:00:10,800
    Just after the seek target

    3
    00:00:11,000 --> 00:00:12,000
    Later
  """.trimIndent() + "\n"

  private val subripFormat: Format =
    Format.Builder().setSampleMimeType(MimeTypes.APPLICATION_SUBRIP).build()

  // Embedded tracks carry a container MIME type; the extractor then treats
  // parser timestamps as relative to the container sample timestamp.
  private val embeddedSubripFormat: Format =
    Format.Builder()
      .setSampleMimeType(MimeTypes.APPLICATION_SUBRIP)
      .setContainerMimeType(MimeTypes.VIDEO_MATROSKA)
      .build()

  // Matroska rewrites the end time of S_TEXT/UTF8 blocks from the block
  // duration, leaving the start at zero relative to the block timestamp.
  private val embeddedBlockSrt = """
    1
    00:00:00,000 --> 00:00:02,000
    Embedded cue
  """.trimIndent() + "\n"

  private fun newFactory(offsetMs: Int) = SubtitleOffsetParserFactory(AtomicInteger(offsetMs))

  private fun parse(
    factory: SubtitleOffsetParserFactory,
    payload: String = srt,
    format: Format = subripFormat
  ): List<CuesWithTiming> {
    val parser = factory.create(format)
    val bytes = payload.toByteArray(Charsets.UTF_8)
    val cues = mutableListOf<CuesWithTiming>()
    parser.parse(
      bytes,
      0,
      bytes.size,
      SubtitleParser.OutputOptions.allCues(),
      Consumer { cues += it }
    )
    return cues
  }

  @Test
  fun `zero offset preserves Media3 cue timing and text`() {
    val cues = parse(newFactory(0))

    assertEquals(2, cues.size)
    assertEquals(1_000_000L, cues[0].startTimeUs)
    assertEquals(2_000_000L, cues[0].durationUs)
    assertEquals(3_000_000L, cues[0].endTimeUs)
    assertEquals("First cue", cues[0].cues.single().text?.toString())
    assertEquals(4_000_000L, cues[1].startTimeUs)
    assertEquals(1_500_000L, cues[1].durationUs)
    assertEquals(5_500_000L, cues[1].endTimeUs)
    assertEquals("Second cue", cues[1].cues.single().text?.toString())
  }

  @Test
  fun `positive offset delays cue start and end by the same amount`() {
    val cues = parse(newFactory(500))

    assertEquals(2, cues.size)
    assertEquals(1_500_000L, cues[0].startTimeUs)
    assertEquals(2_000_000L, cues[0].durationUs)
    assertEquals(3_500_000L, cues[0].endTimeUs)
    assertEquals(4_500_000L, cues[1].startTimeUs)
    assertEquals(1_500_000L, cues[1].durationUs)
    assertEquals(6_000_000L, cues[1].endTimeUs)
  }

  @Test
  fun `negative offset advances cues and clamps a crossing start to zero`() {
    val cues = parse(newFactory(-1_500))

    assertEquals(2, cues.size)
    // 1.0s..3.0s moved 1.5s earlier becomes 0.0s..1.5s.
    assertEquals(0L, cues[0].startTimeUs)
    assertEquals(1_500_000L, cues[0].durationUs)
    assertEquals(1_500_000L, cues[0].endTimeUs)
    // 4.0s..5.5s moved 1.5s earlier; full duration is kept.
    assertEquals(2_500_000L, cues[1].startTimeUs)
    assertEquals(1_500_000L, cues[1].durationUs)
    assertEquals(4_000_000L, cues[1].endTimeUs)
  }

  @Test
  fun `offset is clamped to the supported range`() {
    assertEquals(5_000, SubtitleOffsetParserFactory.clampOffsetMs(99_999))
    assertEquals(-5_000, SubtitleOffsetParserFactory.clampOffsetMs(-99_999))
    assertEquals(5_000, SubtitleOffsetParserFactory.clampOffsetMs(SubtitleOffsetParserFactory.MAX_OFFSET_MS))
    assertEquals(-5_000, SubtitleOffsetParserFactory.clampOffsetMs(SubtitleOffsetParserFactory.MIN_OFFSET_MS))

    val delayed = parse(newFactory(99_999))
    assertEquals(2, delayed.size)
    assertEquals(6_000_000L, delayed[0].startTimeUs)
    assertEquals(8_000_000L, delayed[0].endTimeUs)
    assertEquals(9_000_000L, delayed[1].startTimeUs)
    assertEquals(10_500_000L, delayed[1].endTimeUs)

    // -5s pushes the 1s..3s cue entirely before position zero and drops it.
    val advanced = parse(newFactory(-99_999))
    assertEquals(1, advanced.size)
    assertEquals(0L, advanced[0].startTimeUs)
    assertEquals(500_000L, advanced[0].durationUs)
    assertEquals(500_000L, advanced[0].endTimeUs)
  }

  @Test
  fun `seek output options are translated to the unshifted timeline`() {
    val bytes = seekSrt.toByteArray(Charsets.UTF_8)

    fun parseWith(offsetMs: Int, options: SubtitleParser.OutputOptions): List<Long> {
      val parser = newFactory(offsetMs).create(subripFormat)
      val starts = mutableListOf<Long>()
      parser.parse(bytes, 0, bytes.size, options) { cues -> starts += cues.startTimeUs }
      return starts
    }

    // +0.5s delay, seek to 10.0s: the cue at 9.8s now starts at 10.3s, so it
    // belongs to the "after seek target" batch and must be emitted in order
    // with the other delayed cues (10.3s, 10.7s, 11.5s).
    assertEquals(
      listOf(10_300_000L, 10_700_000L, 11_500_000L),
      parseWith(500, SubtitleParser.OutputOptions.cuesAfterThenRemainingCuesBefore(10_000_000L))
    )
    assertEquals(
      listOf(10_300_000L, 10_700_000L, 11_500_000L),
      parseWith(500, SubtitleParser.OutputOptions.onlyCuesAfter(10_000_000L))
    )

    // -0.5s advance, seek to 10.0s: the 11.0s cue becomes 10.5s and is the
    // only one at/after the target; the earlier two follow as the "remaining"
    // batch for the extractor to sort and write.
    assertEquals(
      listOf(10_500_000L, 9_300_000L, 9_700_000L),
      parseWith(-500, SubtitleParser.OutputOptions.cuesAfterThenRemainingCuesBefore(10_000_000L))
    )
    assertEquals(
      listOf(10_500_000L),
      parseWith(-500, SubtitleParser.OutputOptions.onlyCuesAfter(10_000_000L))
    )
  }

  @Test
  fun `cues advanced completely before zero are dropped while a partial cue is kept`() {
    assertTrue(parse(newFactory(-3_000), singleCueSrt).isEmpty())
    // 1s..2s shifted by -2s ends exactly at zero.
    assertTrue(parse(newFactory(-2_000), singleCueSrt).isEmpty())

    val partial = parse(newFactory(-1_500), singleCueSrt)
    assertEquals(1, partial.size)
    assertEquals(0L, partial[0].startTimeUs)
    assertEquals(500_000L, partial[0].durationUs)
    assertEquals(500_000L, partial[0].endTimeUs)
  }

  @Test
  fun `existing parser instance reads the updated offset holder`() {
    val holder = AtomicInteger(0)
    val factory = SubtitleOffsetParserFactory(holder)
    val parser = factory.create(subripFormat)
    val bytes = srt.toByteArray(Charsets.UTF_8)

    fun collect(): List<CuesWithTiming> {
      val cues = mutableListOf<CuesWithTiming>()
      parser.parse(
        bytes,
        0,
        bytes.size,
        SubtitleParser.OutputOptions.allCues(),
        Consumer { cues += it }
      )
      return cues
    }

    assertEquals(1_000_000L, collect().first().startTimeUs)
    holder.set(500)
    assertEquals(1_500_000L, collect().first().startTimeUs)
    holder.set(-250)
    assertEquals(750_000L, collect().first().startTimeUs)
  }

  @Test
  fun `embedded tracks shift relative timestamps in both directions`() {
    // Delay: relative start 0 becomes +0.5s; the extractor adds the container
    // sample timestamp, so the cue is scheduled half a second later.
    val delayed = parse(newFactory(500), embeddedBlockSrt, embeddedSubripFormat)
    assertEquals(1, delayed.size)
    assertEquals(500_000L, delayed[0].startTimeUs)
    assertEquals(2_000_000L, delayed[0].durationUs)
    assertEquals(2_500_000L, delayed[0].endTimeUs)

    // Advance: relative start 0 becomes -0.5s rather than clamping to zero,
    // which is what lets an embedded cue start before its container sample
    // timestamp.
    val advanced = parse(newFactory(-500), embeddedBlockSrt, embeddedSubripFormat)
    assertEquals(1, advanced.size)
    assertEquals(-500_000L, advanced[0].startTimeUs)
    assertEquals(2_000_000L, advanced[0].durationUs)
    assertEquals(1_500_000L, advanced[0].endTimeUs)

    // A relative cue is never dropped for "ending before zero": the container
    // sample timestamp may still place it well inside playback.
    val farAdvanced = parse(newFactory(-3_000), embeddedBlockSrt, embeddedSubripFormat)
    assertEquals(1, farAdvanced.size)
    assertEquals(-3_000_000L, farAdvanced[0].startTimeUs)
    assertEquals(2_000_000L, farAdvanced[0].durationUs)
    assertEquals(-1_000_000L, farAdvanced[0].endTimeUs)
  }

  @Test
  fun `embedded cues with unset start use the offset as their relative start`() {
    // MP4 tx3g and wvtt parsers emit start/duration C.TIME_UNSET and rely on
    // the extractor's sample timestamp; the offset becomes that relative start.
    val unsetCue = CuesWithTiming(emptyList(), C.TIME_UNSET, C.TIME_UNSET)

    val delayed = shiftCues(unsetCue, 500_000L, relativeTimeline = true)
    assertNotNull(delayed)
    assertEquals(500_000L, delayed!!.startTimeUs)
    assertEquals(C.TIME_UNSET, delayed.durationUs)
    assertEquals(C.TIME_UNSET, delayed.endTimeUs)

    val advanced = shiftCues(unsetCue, -500_000L, relativeTimeline = true)
    assertNotNull(advanced)
    assertEquals(-500_000L, advanced!!.startTimeUs)
    assertEquals(C.TIME_UNSET, advanced.durationUs)

    val finiteDuration = CuesWithTiming(emptyList(), C.TIME_UNSET, 2_000_000L)
    val shifted = shiftCues(finiteDuration, 500_000L, relativeTimeline = true)
    assertEquals(500_000L, shifted!!.startTimeUs)
    assertEquals(2_000_000L, shifted.durationUs)
    assertEquals(2_500_000L, shifted.endTimeUs)
  }

  @Test
  fun `supportsFormat and cue replacement behavior delegate to Media3 defaults`() {
    val factory = newFactory(0)

    assertTrue(factory.supportsFormat(subripFormat))
    assertFalse(
      factory.supportsFormat(
        Format.Builder().setSampleMimeType(MimeTypes.VIDEO_MP4).build()
      )
    )
    // SubRip cues replace each other; Media3's SubripParser reports 1.
    assertEquals(1, factory.getCueReplacementBehavior(subripFormat))
  }

  @Test
  fun `parseToLegacySubtitle routes through the shifted parse`() {
    val factory = newFactory(500)
    val parser = factory.create(subripFormat)
    val bytes = srt.toByteArray(Charsets.UTF_8)

    val legacy = parser.parseToLegacySubtitle(bytes, 0, bytes.size)
    val eventTimes = (0 until legacy.eventTimeCount).map { legacy.getEventTime(it) }

    assertNotNull(legacy)
    assertTrue(eventTimes.contains(1_500_000L))
    assertTrue(eventTimes.contains(3_500_000L))
    assertFalse(eventTimes.contains(1_000_000L))
  }

  @Test
  fun `open ended and unknown start cues keep their timing semantics`() {
    val openEnded = CuesWithTiming(emptyList(), 1_000_000L, C.TIME_UNSET)
    val shiftedOpenEnded = shiftCues(openEnded, 500_000L)
    assertNotNull(shiftedOpenEnded)
    assertEquals(1_500_000L, shiftedOpenEnded!!.startTimeUs)
    assertEquals(C.TIME_UNSET, shiftedOpenEnded.durationUs)
    assertEquals(C.TIME_UNSET, shiftedOpenEnded.endTimeUs)

    val unknownStart = CuesWithTiming(emptyList(), C.TIME_UNSET, 0L)
    assertNull(shiftCues(unknownStart, 500_000L)?.takeIf { it.startTimeUs != C.TIME_UNSET })
    assertEquals(unknownStart, shiftCues(unknownStart, 500_000L))
  }

  @Test
  fun `offset labels are signed seconds and are clamped`() {
    assertEquals("0.0 s", formatSubtitleOffsetLabel(0))
    assertEquals("+0.1 s", formatSubtitleOffsetLabel(100))
    assertEquals("+0.2 s", formatSubtitleOffsetLabel(200))
    assertEquals("+0.5 s", formatSubtitleOffsetLabel(500))
    assertEquals("-0.3 s", formatSubtitleOffsetLabel(-300))
    assertEquals("-5.0 s", formatSubtitleOffsetLabel(-5_000))
    assertEquals("+5.0 s", formatSubtitleOffsetLabel(99_999))
    assertEquals("+1.05 s", formatSubtitleOffsetLabel(1_050))
  }
}
