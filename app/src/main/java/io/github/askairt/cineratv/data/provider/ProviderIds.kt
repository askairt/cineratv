package io.github.askairt.cineratv.data.provider

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Synthetic ids for plugin-owned titles. The provider's own URL is carried in
 * the id so Home/Continue Watching can reopen the exact provider detail later
 * without a database migration.
 */
object ProviderIds {
  private const val PREFIX = "provider:"

  fun encode(providerName: String, providerUrl: String): String =
    PREFIX + URLEncoder.encode(providerName, "UTF-8") +
      ":" + URLEncoder.encode(providerUrl, "UTF-8")

  fun decode(id: String): Pair<String, String>? {
    if (!id.startsWith(PREFIX)) return null
    val rest = id.removePrefix(PREFIX)
    val separator = rest.indexOf(':')
    if (separator <= 0 || separator == rest.lastIndex) return null
    return runCatching {
      URLDecoder.decode(rest.substring(0, separator), "UTF-8") to
        URLDecoder.decode(rest.substring(separator + 1), "UTF-8")
    }.getOrNull()
  }
}
