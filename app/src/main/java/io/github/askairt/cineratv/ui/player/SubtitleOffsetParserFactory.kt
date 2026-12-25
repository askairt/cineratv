package io.github.askairt.cineratv.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.Consumer
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser
import java.util.concurrent.atomic.AtomicInteger

/**
 * Wraps Media3's default subtitle parsers and shifts every parsed cue by the
 * current subtitle delay.
 *
 * The offset is read from [offsetMs] at parse time rather than at factory
 * creation time, so a single factory (and a single ExoPlayer) can serve every
 * track while the user changes the timing. Already-parsed cues are immutable,
 * so applying a new value still requires re-preparing the current media item
 * (see `PlayerScreen`), but embedded tracks (Matroska/MP4/TS/AVI), HLS/DASH
 * text tracks and side-loaded subtitles all flow through the same parser
 * factory.
 *
 * Section tracks (`Format.containerMimeType != null`) use sample-relative
 * timestamps, which the extractor adds to the container timestamp; side-loaded
 * subtitles have absolute timestamps. [shiftCues] handles the two timelines
 * differently so negative offsets work on both.
 *
 * A positive offset delays subtitles ("+0.5 s" shows cues half a second later);
 * a negative offset advances them. Values are clamped to
 * [MIN_OFFSET_MS]..[MAX_OFFSET_MS].
 */
@UnstableApi
class SubtitleOffsetParserFactory(
  private val offsetMs: AtomicInteger,
  private val delegate: SubtitleParser.Factory = DefaultSubtitleParserFactory()
) : SubtitleParser.Factory {

  override fun supportsFormat(format: Format): Boolean = delegate.supportsFormat(format)

  override fun getCueReplacementBehavior(format: Format): Int =
    delegate.getCueReplacementBehavior(format)

  override fun create(format: Format): SubtitleParser =
    OffsetSubtitleParser(
      delegate = delegate.create(format),
      offsetMs = offsetMs,
      relativeTimeline = !format.containerMimeType.isNullOrEmpty()
    )

  companion object {
    const val MIN_OFFSET_MS = MIN_SUBTITLE_OFFSET_MS
    const val MAX_OFFSET_MS = MAX_SUBTITLE_OFFSET_MS

    fun clampOffsetMs(offsetMs: Int): Int = clampSubtitleOffsetMs(offsetMs)
  }
}

@UnstableApi
internal class OffsetSubtitleParser(
  private val delegate: SubtitleParser,
  private val offsetMs: AtomicInteger,
  private val relativeTimeline: Boolean
) : SubtitleParser {

  override fun getCueReplacementBehavior(): Int = delegate.getCueReplacementBehavior()

  override fun reset() = delegate.reset()

  override fun parse(
    data: ByteArray,
    offset: Int,
    length: Int,
    outputOptions: SubtitleParser.OutputOptions,
    output: Consumer<CuesWithTiming>
  ) {
    val shiftUs = clampSubtitleOffsetMs(offsetMs.get()) * 1_000L
    // Media3 parsers split cues around OutputOptions.startTimeUs on the
    // unshifted timeline ("after" first, then the rest). Ask them to split at
    // the equivalent unshifted instant so the batches still line up with the
    // shifted timestamps the extractor sees; otherwise a delayed cue from just
    // before the seek target would be emitted after later cues.
    val delegateOptions = when {
      outputOptions.startTimeUs == C.TIME_UNSET -> outputOptions
      outputOptions.outputAllCues -> SubtitleParser.OutputOptions
        .cuesAfterThenRemainingCuesBefore(outputOptions.startTimeUs - shiftUs)
      else -> SubtitleParser.OutputOptions.onlyCuesAfter(outputOptions.startTimeUs - shiftUs)
    }
    delegate.parse(
      data,
      offset,
      length,
      delegateOptions
    ) { cues ->
      // Cues that wholly fall before zero on the absolute timeline are
      // dropped; every other cue keeps its slot, so ordering is preserved.
      shiftCues(cues, shiftUs, relativeTimeline)?.let(output::accept)
    }
  }

  // parseToLegacySubtitle is intentionally not delegated: the interface's
  // default implementation collects cues through this parser's shifted
  // parse(), which keeps the offset applied on that legacy path too.
}

/**
 * Shifts [cues] by [shiftUs].
 *
 * Side-loaded subtitles run through `SubtitleExtractor` with absolute cue
 * timestamps, so start/end are clamped at zero and cues that end at or before
 * zero are dropped.
 *
 * Embedded tracks (Matroska, MP4, TS, AVI, HLS, DASH) run through
 * `SubtitleTranscodingTrackOutput`, which adds the container/segment sample
 * timestamp to `CuesWithTiming.startTimeUs`. There, the parser's timestamps are
 * relative to the sample, so the shift stays signed: that is the only way a
 * negative offset can advance an embedded cue. `C.TIME_UNSET` starts (used by
 * MP4 tx3g/wvtt) mean "at the sample timestamp" and become `shiftUs`.
 */
@UnstableApi
internal fun shiftCues(
  cues: CuesWithTiming,
  shiftUs: Long,
  relativeTimeline: Boolean = false
): CuesWithTiming? {
  val originalStartUs = cues.startTimeUs
  val originalDurationUs = cues.durationUs

  if (relativeTimeline) {
    val shiftedStartUs = if (originalStartUs == C.TIME_UNSET) {
      shiftUs
    } else {
      originalStartUs + shiftUs
    }
    val shiftedDurationUs = if (originalDurationUs == C.TIME_UNSET) {
      C.TIME_UNSET
    } else {
      originalDurationUs.coerceAtLeast(0L)
    }
    return CuesWithTiming(cues.cues, shiftedStartUs, shiftedDurationUs)
  }

  if (originalStartUs == C.TIME_UNSET) return cues

  val shiftedStartUs = (originalStartUs + shiftUs).coerceAtLeast(0L)
  if (originalDurationUs == C.TIME_UNSET) {
    return CuesWithTiming(cues.cues, shiftedStartUs, C.TIME_UNSET)
  }

  val originalEndUs = originalStartUs + originalDurationUs
  val shiftedEndUs = (originalEndUs + shiftUs).coerceAtLeast(0L)
  if (originalDurationUs > 0L && shiftedEndUs == 0L) {
    // The whole cue now sits before position zero; showing it at 0 with zero
    // duration would only flash a stale caption.
    return null
  }
  val shiftedDurationUs = (shiftedEndUs - shiftedStartUs).coerceAtLeast(0L)
  return CuesWithTiming(cues.cues, shiftedStartUs, shiftedDurationUs)
}

/** Formats an offset for the timing controls: `0.0 s`, `+0.2 s`, `-0.3 s`. */
internal fun formatSubtitleOffsetLabel(offsetMs: Int): String {
  val clamped = clampSubtitleOffsetMs(offsetMs)
  if (clamped == 0) return "0.0 s"
  val sign = if (clamped > 0) "+" else "-"
  val abs = kotlin.math.abs(clamped)
  return if (abs % 100 == 0) {
    "$sign${abs / 1_000}.${(abs % 1_000) / 100} s"
  } else {
    "$sign${abs / 1_000}.${(abs % 1_000).toString().padStart(3, '0').trimEnd('0')} s"
  }
}
