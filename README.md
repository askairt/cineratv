# Cinera TV

Android TV media center: Stremio-compatible stream addons, BitTorrent streaming,
and CloudStream (`.cs3`) extension providers.

## License

Cinera TV is licensed under the **GNU General Public License v3.0**. See [LICENSE](LICENSE).

This is a consequence of architecture, not a preference. The app links against the
CloudStream extension API (`library/`), which is GPL-3.0, and loads `.cs3`
extensions that are built against it. A binary that combines those parts has to be
distributed under the same terms.

### Third-party components

| Component | Location | License |
|---|---|---|
| CloudStream extension API (vendored from `recloudstream/cloudstream`) | `library/` | GPL-3.0, see `library/LICENSE` and `library/NOTICE-CloudStream.md` |
| CloudStream host-compatibility layer (derived from `itswill00/bitstream`) | `app/src/main/java/com/lagradost/` | GPL-3.0 |
| libtorrent4j | Gradle dependency | BSD-3-Clause |

Files under `library/` and `app/src/main/java/com/lagradost/` are upstream-derived.
Do not strip their notices, and prefer keeping them close to upstream so real
extensions keep linking against the expected binary surface.

## Content sources

Cinera TV ships **no media sources**. It ships one extension, `MegaProvider`,
which registers community extension repositories. Which providers get installed is
a user decision made in the Sources screen; the app contains no baked-in provider
list and no API keys for content services.

The built-in Open Cinema catalog contains only Creative Commons and public-domain
films.
