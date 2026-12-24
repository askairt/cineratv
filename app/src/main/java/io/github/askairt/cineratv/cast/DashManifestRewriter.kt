package io.github.askairt.cineratv.cast

import java.security.MessageDigest

enum class DashResourceKind {
  FILE,
  DIRECTORY,
  TEMPLATE
}

data class DashResource(
  val url: String,
  val kind: DashResourceKind
)

/**
 * Maps absolute URLs found in DASH manifests to short ids. Relative URLs are
 * left alone and resolved against the proxied manifest URL by the player; the
 * local server then resolves them against the upstream manifest URL.
 */
class DashResourceStore {
  private val resources = object : LinkedHashMap<String, DashResource>(64, 0.75f, true) {
    override fun removeEldestEntry(
      eldest: MutableMap.MutableEntry<String, DashResource>?
    ): Boolean = size > MAX_RESOURCES
  }

  @Synchronized
  fun register(url: String, kind: DashResourceKind): String {
    val id = sha256(url)
    resources[id] = DashResource(url, kind)
    return id
  }

  @Synchronized
  fun get(id: String): DashResource? = resources[id]

  private fun sha256(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
    return digest.take(12).joinToString("") { "%02x".format(it) }
  }

  private companion object {
    const val MAX_RESOURCES = 20_000
  }
}

/**
 * Localizes absolute URLs in an MPD so the TV only talks to the phone.
 *
 * - `https://cdn/root/` (directory) becomes `/dash-abs/{id}/`; nested relative
 *   URLs keep working because they resolve under that local prefix.
 * - an absolute file URL becomes `/dash-file/{id}` and is proxied verbatim.
 * - an absolute segment template keeps its `$Number$` placeholders after
 *   `/dash-tpl/{id}/`; the server reconstructs the exact upstream URL from the
 *   requested concrete segment name.
 *
 * Relative URLs are deliberately not rewritten: they resolve against the local
 * manifest URL, and the media server maps any such path back to the upstream
 * manifest's directory.
 */
class DashManifestRewriter(
  private val publicBaseUrl: String,
  private val resources: DashResourceStore
) {
  private val absoluteUrl = Regex("""https?://[^\s"'<>]+""")
  private val placeholder = Regex("""\$[A-Za-z0-9_%\-]+\$""")

  fun rewrite(manifest: String): String =
    absoluteUrl.replace(manifest) { match ->
      val raw = unescapeXml(match.value)
      when {
        placeholder.containsMatchIn(raw) -> {
          val first = placeholder.find(raw) ?: return@replace match.value
          val id = resources.register(raw, DashResourceKind.TEMPLATE)
          "$publicBaseUrl/dash-tpl/$id/${escapeXml(raw.substring(first.range.first))}"
        }
        raw.endsWith("/") -> {
          val id = resources.register(raw, DashResourceKind.DIRECTORY)
          "$publicBaseUrl/dash-abs/$id/"
        }
        else -> {
          val id = resources.register(raw, DashResourceKind.FILE)
          "$publicBaseUrl/dash-file/$id"
        }
      }
    }

  /**
   * Rebuilds the upstream URL for a local template request. [localTail] is the
   * request path after `/dash-tpl/{id}/`, with the player's placeholders already
   * expanded. Returns null when the tail does not match the template.
   */
  fun resolveTemplate(template: String, localTail: String): String? {
    val first = placeholder.find(template) ?: return null
    val localTemplate = template.substring(first.range.first)
    val parts = mutableListOf<Pair<Boolean, String>>()
    var index = 0
    placeholder.findAll(localTemplate).forEach { match ->
      if (match.range.first > index) {
        parts.add(false to localTemplate.substring(index, match.range.first))
      }
      parts.add(true to match.value)
      index = match.range.last + 1
    }
    if (index < localTemplate.length) {
      parts.add(false to localTemplate.substring(index))
    }
    val pattern = buildString {
      append('^')
      parts.forEach { (isPlaceholder, text) ->
        if (isPlaceholder) append("(.+?)") else append(Regex.escape(text))
      }
      append('$')
    }
    val match = Regex(pattern).matchEntire(localTail) ?: return null
    val captures = match.groupValues.drop(1)
    var captureIndex = 0
    return placeholder.replace(template) { result ->
      captures.getOrNull(captureIndex++) ?: result.value
    }
  }

  private fun unescapeXml(value: String): String =
    value
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&apos;", "'")

  private fun escapeXml(value: String): String =
    value
      .replace("&", "&amp;")
      .replace("\"", "&quot;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
}
