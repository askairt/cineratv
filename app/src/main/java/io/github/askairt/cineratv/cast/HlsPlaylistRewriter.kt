package io.github.askairt.cineratv.cast

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest

enum class HlsResourceKind {
  PLAYLIST,
  SEGMENT,
  KEY,
  INIT
}

data class HlsResource(
  val url: String,
  val kind: HlsResourceKind
)

/**
 * Maps upstream HLS resource URLs to short, stable ids. The id is derived from
 * the URL so a live playlist that is fetched repeatedly reuses the same ids
 * instead of growing the map on every reload.
 */
class HlsResourceStore {
  private val resources = object : LinkedHashMap<String, HlsResource>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HlsResource>?): Boolean =
      size > MAX_RESOURCES
  }

  @Synchronized
  fun register(url: String, kind: HlsResourceKind): String {
    val id = sha256(url)
    resources[id] = HlsResource(url, kind)
    return id
  }

  @Synchronized
  fun get(id: String): HlsResource? = resources[id]

  private fun sha256(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.take(12).joinToString("") { "%02x".format(it) }
  }

  private companion object {
    const val MAX_RESOURCES = 20_000
  }
}

/**
 * Rewrites every URI in an HLS playlist so the TV only talks to the phone.
 * It handles master playlists, media playlists, alternate renditions, keys,
 * init maps, I-frame playlists and relative/query-bearing URLs.
 */
class HlsPlaylistRewriter(
  private val publicBaseUrl: String,
  private val resources: HlsResourceStore
) {
  private val uriAttribute = Regex("URI=\"([^\"]*)\"")

  fun rewrite(playlistUrl: String, playlist: String): String {
    val base = playlistUrl.toHttpUrlOrNull() ?: return playlist
    val out = StringBuilder(playlist.length + 512)
    var nextUriIsPlaylist = false

    playlist.lineSequence().forEach { line ->
      val trimmed = line.trim()
      when {
        trimmed.isEmpty() -> out.append('\n')
        trimmed.startsWith("#") -> {
          val tag = trimmed.substringBefore(':')
          val rewritten = uriAttribute.replace(trimmed) { match ->
            val raw = match.groupValues[1]
            val upstream = resolve(base, raw) ?: return@replace match.value
            val kind = when (tag) {
              "#EXT-X-KEY", "#EXT-X-SESSION-KEY" -> HlsResourceKind.KEY
              "#EXT-X-MAP" -> HlsResourceKind.INIT
              "#EXT-X-MEDIA", "#EXT-X-I-FRAME-STREAM-INF",
              "#EXT-X-RENDITION-REPORT" -> HlsResourceKind.PLAYLIST
              else -> HlsResourceKind.SEGMENT
            }
            "URI=\"${localUrl(upstream, kind)}\""
          }
          out.append(rewritten).append('\n')
          if (tag == "#EXT-X-STREAM-INF") {
            nextUriIsPlaylist = true
          }
        }
        else -> {
          val upstream = resolve(base, trimmed)
          if (upstream == null) {
            out.append(line).append('\n')
            return@forEach
          }
          val kind = if (nextUriIsPlaylist) HlsResourceKind.PLAYLIST else HlsResourceKind.SEGMENT
          out.append(localUrl(upstream, kind)).append('\n')
          nextUriIsPlaylist = false
        }
      }
    }
    return out.toString()
  }

  private fun localUrl(upstream: String, kind: HlsResourceKind): String {
    val id = resources.register(upstream, kind)
    return "$publicBaseUrl/hls/$id"
  }

  private fun resolve(base: HttpUrl, raw: String): String? {
    val value = raw.trim()
    if (value.isEmpty() || value.startsWith("data:", true) || value.startsWith("skd:", true)) {
      return null
    }
    return base.resolve(value)?.toString()
  }
}
