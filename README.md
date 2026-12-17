# Cinera TV

![CI](https://github.com/askairt/cineratv/actions/workflows/ci.yml/badge.svg)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)

Android TV and phone media center. Browse a catalogue, plug in your favourite
streaming addons, and play — with a lean, gesture-driven player that works on a
10-foot screen or in your hand.

- **Stremio-compatible addons** — install community addons and play their streams.
- **CloudStream (`.cs3`) extension providers** — a Sources tab installs `.cs3`
  addons from community repositories and plays their results.
- **BitTorrent streaming** — open a magnet link or pick a torrent stream and play
  it with Media3 (torrents need Android 9+; direct streams work on Android 6+).
- **Official watch links** — "where to watch" links open in your browser or other apps.
- **Gesture-first player** — double-tap to seek or play/pause, swipe for volume
  and brightness, and a compact bottom transport dock with audio/subtitle/screen
  mode/speed/episode settings.
- **Customisable subtitles** — colour, size and background presets that persist,
  with correct "Off" that also silences embedded captions.
- **Picture-in-picture** on phones; Android TV leanback launcher support.

## Download

Grab the latest signed APK from the
[Releases page](https://github.com/askairt/cineratv/releases).

> Sideloading note: the APK is signed with a release keystore; if you see an
> "unknown source" prompt, allow the browser/file manager to install apps. The
> app has no Play Store listing.

**Minimum:** Android 6.0 (API 23). Torrent playback additionally needs Android
9.0 (API 28) or newer — older devices fall back to direct/addon streams.

## Content sources

Cinera TV ships **no media sources**. It ships one extension, `MegaProvider`,
which registers community extension repositories. Which providers get installed
is a user decision made in the Sources screen; the app contains no baked-in
provider list and no API keys for content services.

The built-in Open Cinema catalogue contains only Creative Commons and
public-domain films.

## Build from source

Requirements: JDK 17+ (21 recommended for Robolectric tests), Android SDK with
platform 36.

```sh
./gradlew :app:assembleDebug      # unsigned debug APK
./gradlew :app:testDebugUnitTest  # unit tests (Robolectric needs JDK 21)
./gradlew :app:assembleRelease    # signed release APK if a keystore is configured
```

### Release signing & CI

Release builds are signed from either:

1. **GitHub Actions** (automatic, for every `v*` tag) — the workflow decodes the
   `KEYSTORE_BASE64` secret into a temporary keystore and signs with the
   `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` secrets, then publishes a
   release with the signed APK and App Bundle.
2. **Locally** — put a `release-keystore.jks` in the project root and a
   `keystore.properties` next to it (both gitignored):

   ```properties
   storeFile=release-keystore.jks
   storePassword=your-store-password
   keyAlias=cineratv
   keyPassword=your-key-password
   ```

   Back up the keystore and passwords: losing them means a future update can't be
   installed over an existing install. The same values go into the GitHub
   Actions secrets (`KEYSTORE_BASE64` is the base64 of the `.jks`).

## Changelog

See [CHANGELOG.md](CHANGELOG.md) for the full release history.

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
| Incremental link resolution & `LinkCache` pattern (inspired by `itswill00/bitstream`) | `app/src/main/java/io/github/askairt/cineratv/data/provider/LinkCache.kt`, `CloudStreamResolver.kt` | GPL-3.0 |
| libtorrent4j | Gradle dependency | BSD-3-Clause |

Files under `library/` and `app/src/main/java/com/lagradost/` are upstream-derived.
Do not strip their notices, and prefer keeping them close to upstream so real
extensions keep linking against the expected binary surface.
