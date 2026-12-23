package io.github.askairt.cineratv.ui.player

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import io.github.askairt.cineratv.model.PlaybackRequest
import io.github.askairt.cineratv.model.SubtitleTrack

/**
 * Result returned by common Android external video players (MX Player, Just
 * Player, Nova Video Player, VLC, mpv-android) when playback exits or finishes.
 */
data class ExternalPlayerResult(
  val positionMs: Long?,
  val durationMs: Long?,
  val completed: Boolean
)

/**
 * Builds `ACTION_VIEW` intents packed with metadata extras understood by major
 * Android video players (VLC, mpv-android, MX Player, Just Player, Nova) and
 * parses their result extras when the user returns to CineraTV.
 */
object ExternalPlayerHelper {

  /** Builds a human-readable display title combining series/movie title and episode label. */
  fun formatDisplayTitle(title: String, subtitle: String?): String {
    val cleanTitle = title.trim()
    val cleanSub = subtitle?.trim().orEmpty()
    return when {
      cleanTitle.isBlank() -> cleanSub.ifBlank { "Video" }
      cleanSub.isBlank() -> cleanTitle
      cleanSub.equals(cleanTitle, ignoreCase = true) -> cleanTitle
      cleanSub.contains("S", ignoreCase = true) && cleanSub.contains("E", ignoreCase = true) ->
        "$cleanTitle — $cleanSub"
      else -> cleanTitle
    }
  }

  /**
   * Builds a chooser-ready `ACTION_VIEW` intent for [streamUrl] carrying title,
   * episode metadata, HTTP headers, resume position, optional subtitle URL, and
   * `return_result = true` so the player reports final progress on exit.
   */
  fun buildIntent(
    streamUrl: String,
    request: PlaybackRequest,
    positionMs: Long,
    selectedSubtitle: SubtitleTrack? = null,
    headers: Map<String, String> = request.headers
  ): Intent {
    val uri = Uri.parse(streamUrl)
    val displayTitle = formatDisplayTitle(request.title, request.subtitle)
    val safePosMs = positionMs.coerceAtLeast(0L)
    val safePosInt = safePosMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val mimeType = inferVideoMimeType(streamUrl)

    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, mimeType)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

      // Title / metadata (MX Player, Just Player, mpv, VLC, Nova)
      putExtra("title", displayTitle)
      putExtra("name", displayTitle)
      putExtra(Intent.EXTRA_TITLE, displayTitle)
      if (request.subtitle.isNotBlank()) {
        putExtra("subtitle", request.subtitle)
      }
      if (!request.releaseYear.isNullOrBlank()) {
        putExtra("year", request.releaseYear)
      }
      if (!request.posterUrl.isNullOrBlank()) {
        putExtra("poster", request.posterUrl)
        putExtra("thumbnail", request.posterUrl)
      }

      // Resume position & result callback
      if (safePosMs > 3_000L) {
        putExtra("position", safePosInt) // MX Player / Just Player / Nova / mpv
        putExtra("from_start", false) // VLC
      }
      putExtra("return_result", true)

      // HTTP headers (MX Player / mpv / Nova use alternating key/value array)
      val cleanHeaders = headers.entries
        .filter { it.key.isNotBlank() && it.value.isNotBlank() }
      if (cleanHeaders.isNotEmpty()) {
        val headerArray = cleanHeaders.flatMap { listOf(it.key, it.value) }.toTypedArray()
        putExtra("headers", headerArray)
        cleanHeaders.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value?.let {
          putExtra("http-user-agent", it)
        }
        cleanHeaders.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value?.let {
          putExtra("http-referrer", it)
        }
      }

      // Online subtitle track if selected
      val subUrl = selectedSubtitle?.url?.takeIf { it.isNotBlank() }
      if (subUrl != null) {
        val subUri = Uri.parse(subUrl)
        putExtra("subtitles_location", subUri) // VLC
        putExtra("subs", arrayOf(subUri)) // MX Player / Just Player / Nova
        putExtra("subs.name", arrayOf(selectedSubtitle.displayLanguage))
        putExtra("subs.enable", arrayOf(subUri))
      }
    }
  }

  /**
   * Parses returned extras from MX Player, Just Player, Nova, mpv-android, or
   * VLC. Returns null when no usable playback position or completion flag was sent.
   */
  fun parseResult(data: Intent?): ExternalPlayerResult? = parseResultExtras(data?.extras)

  internal fun parseResultExtras(extras: Bundle?): ExternalPlayerResult? {
    if (extras == null) return null
    val endBy = extras.getString("end_by")?.trim().orEmpty()
    val completed = endBy.equals("playback_completion", ignoreCase = true) ||
      endBy.equals("completed", ignoreCase = true) ||
      extras.getBoolean("completed", false)

    val posMs = readLongExtra(extras, "position")
      ?: readLongExtra(extras, "extra_position")
    val durMs = readLongExtra(extras, "duration")
      ?: readLongExtra(extras, "extra_duration")

    if (!completed && posMs == null && durMs == null) return null
    return ExternalPlayerResult(
      positionMs = posMs?.coerceAtLeast(0L),
      durationMs = durMs?.coerceAtLeast(0L),
      completed = completed
    )
  }

  private fun readLongExtra(extras: Bundle, key: String): Long? {
    if (!extras.containsKey(key)) return null
    return when (val value = @Suppress("DEPRECATION") extras.get(key)) {
      is Long -> value
      is Int -> value.toLong()
      is Double -> value.toLong()
      is Float -> value.toLong()
      is String -> value.toLongOrNull()
      else -> null
    }
  }

  private fun inferVideoMimeType(url: String): String {
    val lower = url.substringBefore('?').substringBefore('#').lowercase()
    return when {
      lower.endsWith(".m3u8") -> "application/x-mpegURL"
      lower.endsWith(".mpd") -> "application/dash+xml"
      lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
      lower.endsWith(".mkv") -> "video/x-matroska"
      lower.endsWith(".webm") -> "video/webm"
      else -> "video/*"
    }
  }
}
