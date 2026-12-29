package io.github.askairt.cineratv.model

/**
 * One entry in the Discover page's source switcher.
 *
 * [key] is what the UI and the view model select on:
 * - `"stremio"` for the built-in Cinemeta + Open Cinema metadata source
 * - `"addon:<installed addon id>"` for an installed Stremio addon with catalogs
 * - `"cs3:<provider name>"` for an installed CloudStream (.cs3) provider
 */
data class DiscoverSourceOption(
  val key: String,
  val label: String,
  val subtitle: String = "",
  val kind: DiscoverSourceKind = DiscoverSourceKind.STREMIO
)

enum class DiscoverSourceKind {
  STREMIO,
  STREMIO_ADDON,
  CS3_PROVIDER
}

/** Shared keys and helpers for the Discover source switcher. */
object DiscoverSources {
  const val STREMIO_KEY = "stremio"
  const val ADDON_PREFIX = "addon:"
  const val CS3_PREFIX = "cs3:"

  fun stremioKey(): String = STREMIO_KEY
  fun addonKey(addonId: String): String = "$ADDON_PREFIX$addonId"
  fun providerKey(providerName: String): String = "$CS3_PREFIX$providerName"

  fun stremioOption(): DiscoverSourceOption = DiscoverSourceOption(
    key = STREMIO_KEY,
    label = "Stremio",
    subtitle = "Cinemeta + OpenCinema",
    kind = DiscoverSourceKind.STREMIO
  )

  /** The provider name encoded in [key], or null when [key] is not a CS3 source. */
  fun providerNameOf(key: String?): String? =
    key?.takeIf { it.startsWith(CS3_PREFIX) }?.removePrefix(CS3_PREFIX)?.takeIf { it.isNotBlank() }

  /** The installed addon id encoded in [key], or null when [key] is not a Stremio addon source. */
  fun addonIdOf(key: String?): String? =
    key?.takeIf { it.startsWith(ADDON_PREFIX) }?.removePrefix(ADDON_PREFIX)?.takeIf { it.isNotBlank() }

  fun isStremio(key: String?): Boolean = key.isNullOrBlank() || key == STREMIO_KEY

  fun isCs3(key: String?): Boolean = key?.startsWith(CS3_PREFIX) == true

  fun isAddon(key: String?): Boolean = key?.startsWith(ADDON_PREFIX) == true
}
