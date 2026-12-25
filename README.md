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
- **Cast to an old TV** — pair an Android 6+ receiver app over the LAN; the phone
  resolves CloudStream/addon/torrent sources and relays the media, so the TV
  never runs extensions, a WebView or a torrent engine.
- **Official watch links** — "where to watch" links open in your browser or other apps.
- **Gesture-first player** — double-tap to seek or play/pause, swipe for volume
  and brightness, and a compact bottom transport dock with audio/subtitle/screen
  mode/speed/episode settings.
- **Editorial UI & Themes** — 6 non-neon dark-room palettes (*Criterion Brass*
  through *Leica Monochrome*), optional Android 12+ Material You dynamic colour,
  zero-glow double-ring TV focus, and an animated Home hero carousel.
- **Auto-play Detail trailers & Cast portraits** — muted looping trailer
  previews on Detail pages (with scroll-pause and an auto-hiding audio toggle),
  plus actor portraits in Cast & Crew.
- **Player X-Ray (Cast & Trivia)** — Prime Video–style translucent overlay in
  the player showing cast portraits and production trivia (including
  episode-specific trivia for series) without interrupting playback.
- **Default Audio & Subtitle languages** — set preferred audio and subtitle
  languages in Settings; the player auto-selects matching embedded subtitles
  first, falling back to online subtitles.
- **Customisable subtitles** — colour, size and background presets with a live
  preview in Settings, a ±5 s timing offset in the player, and correct "Off"
  that also silences embedded captions.
- **Configurable Home & Discover** — toggle Trending, Top Rated, New Releases,
  Kids and genre shelves in Settings → Home; choose a Trending or Random
  rotating hero banner; Discover has a Kids category and a source filter for
  installed CloudStream plugins.
- **Kids Mode / parental lock** — a 4-digit PIN locks Home to the Kids shelf,
  restricts Discover and search to Family & Animation, hides Library/Add-ons and
  CS3 provider browsing, and can optionally switch on at every launch.
- **Plugin browsing** — pick an installed CloudStream plugin in Discover to
  browse its own catalogue, open its title detail page, and resolve only that
  plugin's links.
- **Cast queue and reconnect** — cast a series and the phone queues upcoming
  episodes, auto-advances, and reconnects through short network drops; a
  mini-player keeps controls visible while you browse.
- **Personalized Home** — Up Next and Because You Watched rows from local
  history, with an option to hide finished titles.
- **Backup & Restore** — export or restore settings, library, watch history,
  installed add-ons, recent streams and cast pairings as a JSON file through
  Android's document picker; Kids Mode PIN and Simkl tokens are excluded.
- **Picture-in-picture** on phones; Android TV leanback launcher support.

## Download

Grab the latest signed APK from the
[Releases page](https://github.com/askairt/cineratv/releases). Releases publish
ABI-specific split APKs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) plus a
universal APK that runs on any device, the Android App Bundle and
`SHA256SUMS.txt` checksums. The in-app updater downloads the split APK that
matches your device's ABI automatically; the universal APK
(`CineraTV-v<version>-release.apk`) is the manual fallback when sideloading or
if your device's ABI has no split.

The release also publishes **Cinera TV Receiver**, a separate small APK for the
TV. Install it on the TV, keep it open, and pair it from the phone.

> Sideloading note: the APK is signed with a release keystore; if you see an
> "unknown source" prompt, allow the browser/file manager to install apps. The
> app has no Play Store listing.

**Minimum:** Android 6.0 (API 23). Torrent playback additionally needs Android
9.0 (API 28) or newer — older devices fall back to direct/addon streams.

## Cast to a TV

1. Install `CineraTV-Receiver-*.apk` on the TV and open it. It shows a 6-digit
   pairing code and its LAN address.
2. On the phone, open **Settings → TV Casting → Pair / manage TVs** (or the
   player's **Cast** chip), enter the code, and pair the discovered TV. If mDNS
   is blocked, add the TV's IP and port manually.
3. Pick a title/episode and source on the phone, then choose **Play on TV**.
   Alternatively play locally and use the **Cast** chip.
4. The phone resolves the source, starts a foreground media relay and sends the
   TV only phone-local URLs. Locking the phone does not stop the cast.

While casting, the phone's cast screen controls the seek bar, ±30s, play/pause,
speed, TV player volume, aspect mode, subtitles and audio tracks. On the TV
remote, **Up** or **Menu** opens the on-screen control panel; Up/Down moves
between rows, OK activates, Left/Right seeks ±10s, and Back closes it. The
notification also has Back/Play-Pause/Forward/Stop actions.

The receiver does not contain CloudStream providers, a torrent engine, a
catalogue or accounts. A provider that is incompatible with the phone (or a link
that cannot be resolved) still cannot be cast — the phone is the resolver.
Casting is direct-play: there is no transcode, so a TV decoder that rejects
HEVC/DTS/AC3 can fail even when the phone plays the same source. VOD HLS, live
HLS, DASH and progressive HTTP are supported (the phone relays the manifest and
segments); DRM-protected streams are not supported.
Casting a series queues upcoming episodes and auto-advances when an episode
ends; the remote also has a **Next episode** action. A short network drop
reconnects while the TV keeps playing and waits up to 20 seconds for the phone.
Casting uses cleartext HTTP/WebSocket on the LAN only —
never expose the phone's cast port to the internet.
Continue Watching progress is saved from cast sessions. Subtitles and audio
tracks can be changed in the phone's cast screen or from the TV-side OSD while
casting.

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
./gradlew :receiver:assembleDebug # Android 6+ TV receiver APK
./gradlew :receiver:testDebugUnitTest
```

### Release signing & CI

Release builds are signed from either:

1. **GitHub Actions** — run **Android Release CI** from the Actions tab (optionally
   passing `custom_version` as `YYMMDD-HHMM`) or push a `v*` tag. Version
   resolution lives in `scripts/release-version.sh`:
   - A tag push uses the tag name without the leading `v` (`v261225-0022` →
     `261225-0022`). Tags must be `YYMMDD-HHMM`, and `CHANGELOG.md` must have a
     matching `## [YYMMDD-HHMM]` section; a tag push without one fails before
     the build starts.
   - A manual run uses `custom_version` when given; otherwise it starts at the
     current UTC minute and bumps one minute past the newest `vYYMMDD-HHMM` tag,
     so back-to-back runs stay monotonic. Manual runs do not require a changelog
     section and fall back to GitHub's generated notes when one is missing.
   - `versionName` is `YYMMDD-HHMM` and `versionCode` is `(YY-20)MMDDHHMM`
     (`261225-0022` → `612250022`); two-digit years before `20` are rejected.
     Run `scripts/test-release-version.sh` to exercise these rules locally; CI
     runs the same suite.

   The workflow decodes the `KEYSTORE_BASE64` secret into a temporary keystore
   and signs with the `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` secrets.
   It copies the Gradle release outputs to the published asset names:
   `CineraTV-v<version>-release.apk` (universal), the ABI splits
   `CineraTV-v<version>-{arm64-v8a,armeabi-v7a,x86,x86_64}-release.apk`,
   `CineraTV-v<version>-release.aab` and
   `CineraTV-Receiver-v<version>-release.apk`, failing clearly if the universal
   APK, any expected split, the AAB or the receiver APK is missing. Each app APK
   (universal and all four splits) and the receiver APK is signature-verified
   and checked with `aapt2` for package name, `versionName` and `versionCode`.
   The release also attaches `SHA256SUMS.txt` covering all seven APK/AAB files
   (verify downloads with `sha256sum -c SHA256SUMS.txt`). Release notes come
   from the matching `## [YYMMDD-HHMM]` section in `CHANGELOG.md`.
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

CI (`.github/workflows/ci.yml`) runs the release version tests, unit tests,
Android Lint (`:app:lintDebug :receiver:lintDebug`) and debug APK builds on
every push and pull request to `main`. Dependabot checks Gradle and GitHub
Actions dependencies weekly against `main` (`.github/dependabot.yml`).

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
| Java-WebSocket | Gradle dependency (TV receiver control socket) | MIT |

Files under `library/` and `app/src/main/java/com/lagradost/` are upstream-derived.
Do not strip their notices, and prefer keeping them close to upstream so real
extensions keep linking against the expected binary surface.
