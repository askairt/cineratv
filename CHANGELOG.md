# Changelog

All notable changes to Cinera TV are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [270102-0439] - 2027-01-02

### Added

- **One-click SmoothMotion & Enhance presets.** Added **Quick Presets** (`Off`,
  `Cinema`, `Anime`, `Sports`) to the in-player **Enhance** drawer with atomic
  persistence and active-preset highlighting.
- **Optional compact telemetry HUD pill.** Added a **Stats HUD: On/Off** toggle
  in the **Enhance** drawer and a corner `SmoothMotionHudPill` overlay showing
  live FPS and backend status (or high-FPS bypass).
- **High-FPS auto-bypass (>= 50 FPS).** Automatically skips optical-flow
  interpolation on ≥ 50 FPS streams to save GPU/battery while keeping active GPU
  Video Enhance shaders running on native frames.

### Improved

- **Pause-aware `keepScreenOn`.** Tied `keepScreenOn` on both `PlayerView` and
  `SmoothMotionSurface` to `isPlaying || isBuffering` so displays can sleep
  normally when paused to prevent OLED burn-in.

## [270102-0327] - 2027-01-02

### Fixed

- **Screen dimming / sleep during SmoothMotion playback.** Set
  `keepScreenOn = true` on `SmoothMotionSurface` (`CineraGLSurfaceView`),
  matching `PlayerView`, so Android does not dim or sleep the display while
  SmoothMotion or GPU Video Enhance is active.

## [270101-1124] - 2027-01-01

### Added

- **SmoothMotion Optical-Flow Interpolation (`flowsync`).** Ported real-time
  optical-flow frame interpolation (`Off`, `Auto Hz`, `60 FPS`, `90 FPS`, `120 FPS`,
  `2× Source`), motion profiles (`Adaptive`, `Cinema Film`, `Sports`, `Anime`),
  compute backend selector (`Auto`, `GPU`, `CPU`), `Choreographer` VSync pacer,
  and live FPS/compute telemetry into the video player (`Enhance` chip & drawer)
  and **Settings > Player & Subtitles**.
- **Fused GPU Video Enhance.** Single-pass OpenGL ES shader pipeline supporting
  `CAS Sharp` and `Anime4K-lite` upscalers, 8-bit `Deband`, Cinema `Color Look`
  presets (`Neutral`, `OLED Punch`, `Anime Vibrant`, `Warm 35mm`, `Night Eye-Care`),
  ACES HDR-to-SDR tone-mapping, and dynamic `Ambilight` letterbox glow.
- **Zero-overhead default.** SmoothMotion and GPU Video Enhance default to `Off`,
  keeping standard `PlayerView` active unless enabled, with dual-surface live
  switching and API 23+ guarded display/thermal hooks.

## [270101-0735] - 2027-01-01

### Fixed

- **Discover Asian Drama pagination.** `asianDramaCatalog` now advances Cinemeta
  `imdbRating`/`Drama` `skip` offsets in 200-item batches (`0..150`, `200..350`,
  `400..550`, ...) across **Show more** pages instead of repeating page 1.
- **API 23 Lint compatibility in IssueReporter.** Guarded
  `Process.waitFor(timeout)` / `destroyForcibly()` behind API 26 checks.

## [261231-1735] - 2026-12-31

### Fixed

- **Fire TV remote Select & player controls (#4).** Removed duplicate nested
  `.focusable()` modifiers before `.clickable()`/`.combinedClickable()` across TV
  components so `DPAD_CENTER` / `ENTER` / `NUMPAD_ENTER` activate focused items,
  focused `Play/Pause` when the player overlay appears, styled `player_back_button`
  with a visible focus ring, and prevented accidental `Select` cancellation while
  the initial buffering screen is active unless `Cancel` is explicitly focused.
- **TAMILMV and Gson-based `.cs3` plugin loading (#3).** Bundled
  `com.google.code.gson:gson` (`2.11.0`) and kept `com.google.gson.**` through R8
  so third-party CloudStream extensions referencing Gson install and load cleanly.
- **CloudStream / Stremio addon catalog metadata routing (#2).** Tracked each
  catalog item's origin addon URL and enabled `meta`-capable addons so non-IMDb
  IDs (such as `cnc:...`) resolve against their source/meta addons instead of
  failing with a Cinemeta HTTP 404.

### Added

- **In-app update popup & forced update support.** Added `AppUpdateDialog` with
  a scrollable changelog, `"Update Now"` / `"Later"` actions, 24-hour snooze for
  optional updates, and forced-update directives (`force-update: true` /
  `min-version: <ver>`) in GitHub release notes.
- **In-app GitHub issue reporter with diagnostic logs.** Added `IssueReporter`
  and `IssueReportDialog` under **Settings → About** (plus a `"Report on GitHub"`
  button on the crash screen) to collect device/environment info, crash traces,
  and redacted `logcat` output, copy/share `.txt` logs, and open prefilled
  GitHub issues.

## [261229-0907] - 2026-12-29

### Added

- **Discover source picker is now dynamic.** The Discover dropdown reads the actual
  installed Stremio add-ons (each add-on's catalog) and the installed CloudStream
  providers instead of only the hardcoded "Stremio (Cinemeta + OpenCinema)" entry.
- **Asian Drama category in Discover.** Cinemeta has no Asian Drama genre, so the
  new chip scans the top-rated Drama pages, keeps titles whose production country is
  East/Southeast Asian (using the Cinemeta `country` field), and drops animation.

## [261229-0356] - 2026-12-29

### Fixed

- **Home crash from duplicate catalog items.** Addons that repeat the same meta id
  inside one catalog page (for example K-Drama Crush) crashed the Home LazyRow with
  `Key "addon_..." was already used`. Catalog items are now de-duplicated by id, and
  shelves are de-duplicated by id before rendering.

### Added

- **Online Stremio add-on library from stremio-addons.net.** The Add-ons tab
  now loads the community catalogue from
  `https://stremio-addons.net/api/addon_catalog/all/stremio-addons.net.json`
  (651 add-ons at the time of writing) with search, category and type filters,
  paging, addon logos and one-tap install of any manifest.

### Fixed

- **Setup Wizard CloudStream Refresh only showed "Mega repository".** The
  refresh now installs/loads the bundled MegaProvider first and imports the
  community repository index (`repos-db.json`) inline via
  `RepositoryManager.ensureCommunityRepositories()` instead of racing
  MegaProvider's asynchronous `load()` coroutine, so community repositories and
  the provider list appear on first run.

## [261225-1012] - 2026-12-25

### Added

- **Stremio-compatible catalog addons on Home (AIOmetadata).** Persisted addon
  catalog definitions in Room (`installed_addons.catalogsJson`, `MIGRATION_2_3`)
  with backup/restore support, automatic one-time manifest backfill for existing
  installs, `extra[].isRequired` filtering, custom catalog type fetching, and
  **Addon catalogs** / **Replace Cinemeta with addons** toggles in Settings → Home.
- **HW / SW decoder badge & toggle.** Added a clickable `HW` / `SW` pill in the
  player top bar with **Auto (HW preferred)**, **Force Software (FFmpeg)**, and
  **Open External Player** options. Switching modes rebuilds ExoPlayer cleanly
  while preserving position and active torrent streams.
- **Skip Intro / Recap / Outro.** Added `SkipSegmentsResolver` (IntroDB primary
  with `api.ani.zip` → AniSkip fallback for anime) and a floating, D-pad
  focusable skip CTA button in `PlayerScreen`.
- **Episode progress bars.** Partially watched series episodes now show a
  `3.dp` amber progress bar on `EpisodeCardRow` (emerald when watched).
- **Similar Movies / Series.** Detail screens now load and display a horizontal
  genre-matched **Similar Movies / Similar Series** shelf linking straight into
  the selected title's detail screen.

### Changed

- Cleared deprecated `AutoMirrored` icon warnings (`VolumeOff`, `VolumeUp`,
  `OpenInNew`) and unnecessary safe-calls on non-null OkHttp 5 `Response.body`.
- Skipped Cinemeta catalog requests early when **Replace Cinemeta with addons**
  is enabled and addon shelves are returned.

## [261225-0830] - 2026-12-25

### Added

- **Backup & Restore.** Settings → Storage & Updates can export a JSON backup
  of settings, library, watch history, installed add-ons, recent streams and
  cast pairings through Android's document picker, and restore it after
  validation and an overwrite confirmation. Kids Mode (PIN) and Simkl tokens
  are never included and stay untouched.
- **Subtitle timing offset.** The in-player subtitle panel can delay or advance
  captions by up to ±5 s; the choice is saved and applied live to embedded and
  online tracks.
- **ABI-split release APKs.** Releases now publish `arm64-v8a`, `armeabi-v7a`,
  `x86` and `x86_64` split APKs alongside the universal APK, and the in-app
  updater picks the matching ABI automatically.
- **Release integrity checks.** `SHA256SUMS.txt` is published with every
  release, and CI verifies every APK's signature, package name, `versionName`
  and `versionCode` before publishing.

### Changed

- **Much smaller downloads.** R8 minification and resource shrinking are now
  enabled for app and receiver release builds: the universal APK drops from
  90.8 MB to about 77 MB, split APKs are about 23–31 MB, the receiver APK drops
  below 2 MB, and the AAB from 48.6 MB to about 42.7 MB. Release AABs no longer
  embed native debug symbols.
- **Release CI hardening.** Version resolution moved to
  `scripts/release-version.sh` with a 101-case test suite run in CI; tag pushes
  fail early when `CHANGELOG.md` has no matching section; action versions were
  updated to current majors; Android Lint runs in CI against committed
  baselines; Dependabot tracks Gradle and GitHub Actions dependencies weekly.
- **Single-source version defaults.** Default `versionName`/`versionCode` now
  live in `gradle.properties` and are shared by the app and receiver modules.

### Fixed

- **In-app updater on multi-APK releases.** Asset selection is now ABI-aware so
  the updater downloads the correct split APK and never the TV receiver build.

## [261225-0022] - 2026-12-25

### Changed

- **Monotonic `YYMMDD-HHMM` versioning.** Updated `AppUpdateParser` to accept
  2–4 digit suffixes (`^(\d{6})-(\d{2,4})$`) so time-based releases compare
  cleanly against earlier `YYMMDD-XX` builds.
- **Re-release of Kids Mode (`261224-42`).** Uses `versionCode = 612250022`
  (`(YY-20)MMDDHHMM`) so devices on `261224-73` can detect and install the update.

### Fixed

- **Release CI version validation.** The workflow now accepts `YYMMDD-HHMM`
  tags and derives the 9-digit `versionCode`, so the `v261225-0022` tag builds
  instead of failing at "Determine version".

## [261224-42] - 2026-12-24

### Added

- **Kids Mode / parental lock.** Settings → Kids Mode sets a 4-digit PIN
  (stored hashed) and can be enabled, exited or PIN-changed only with that PIN.
  An optional **Start in Kids Mode** toggle enables it on every launch.
- **Locked content surface.** While Kids Mode is on, Home shows only the Kids
  shelf (Continue Watching, Up Next and Because You Watched are hidden),
  Discover is forced to the Kids category with provider switching hidden, and
  search returns only Family & Animation catalog titles. Library, Add-ons and
  CS3 provider browsing are hidden and blocked.
- **Exit banners.** Home and Discover show a Kids Mode banner with an Exit
  button that requires the PIN.

## [261224-73] - 2026-12-24

### Added

- **DASH casting.** The phone media relay now proxies DASH manifests and
  segments: relative MPD URLs, absolute BaseURL directories, absolute file
  URLs, and segment templates with `$Number$`/`$RepresentationID$` placeholders
  all stay on the phone. The receiver bundles Media3 DASH playback. Update both
  the phone and receiver APKs to use it.
- **Live HLS improvements.** The phone player skips the fixed pre-buffer wait
  when a live HLS window is detected. The receiver reports a new `isLive`
  playback flag; the phone cast remote and TV OSD show **LIVE** instead of a
  seek bar/total time.

## [261224-74] - 2026-12-24

### Added

- **Discover year and rating filters.** A cycling Year chip offers Any, 2020s,
  2010s, 2000s, 1990s and 1980s; a Rating chip offers Any, 6+, 7+ and 8+.
  Filters apply instantly to loaded results.
- **Newest sort.** The sort chip now cycles Popular, Rating, Newest and A-Z.
- **Show more pagination.** Discover appends the next Cinemeta (`skip=`) or
  CloudStream provider page instead of stopping at the first page. If filters
  hide the currently loaded titles, Show more remains available to fetch more.
- **Provider badge.** Poster cards for CS3 plugin results show the plugin name
  next to the title metadata.

## [261224-61] - 2026-12-24

### Security & Reliability

- **In-app updater verification.** A downloaded update is now validated before
  it can replace anything or start the installer: the APK must be
  `io.github.askairt.cineratv` and signed by the same certificate as the
  installed app. The TV receiver APK and unrelated packages are rejected.
- **Safe staging.** Downloads go to a temporary `.part` file and are verified
  before replacing the existing file. The newest previous APK is retained, and
  old downloads are pruned only after a verified update is in place.
- **Pre-download details.** Settings → Storage & Updates → App Update now shows
  the APK size, release changelog, and a note that the package and signing
  certificate are checked before installing.

## [261224-16] - 2026-12-24

### Added

- **Source Health & Diagnostics.** The Add-ons → Sources page now shows a
  per-provider health panel with a real search **Test** action, last outcome,
  last query/average response time, success count, last matched title/year and
  link count, and the last error message. Health persists across restarts.
- **Why no links? in the stream picker.** Every provider gets a report even when
  it returns nothing: no results, no title match, page failed to open, no
  playable links, timeout, or error. The picker shows the matched provider page
  title/year so mismatches are visible before playback.
- **Per-provider disable from the picker.** Any source can be disabled directly
  from its diagnostics row; it is excluded from the next search.
- **One-shot automatic source fallback.** When playback fails to start, the
  player fetches alternatives once and tries the next playable source at the
  current position, then shows the error card if that also fails.

## [261224-34] - 2026-12-24

### Fixed

- **In-app updater downloaded the TV receiver APK.** Update parsing now skips
  receiver APKs and prefers the phone `CineraTV-v<version>-release.apk` asset.
  Date-based versions also compare their `-XX` suffix, so same-day updates are
  detected correctly.

## [261224-10] - 2026-12-24

### Fixed

- **Dubbindo and other CS3 year-suffixed titles.** Four-digit release years in
  provider titles such as `Home Alone (1990) Dubbing Indonesia` are no longer
  mistaken for sequel numbers, and `dubbing` is recognized as a release tag.
  Dubbindo now appears in the Sources picker again and resolves Home Alone 1990
  correctly.

### Changed

- **Date-based release versioning.** Releases now use `versionName` `YYMMDD-XX`,
  `versionCode` `YYMMDDXX`, and tags `vYYMMDD-XX`. **Android Release CI** can be
  run manually with an optional `custom_version` override, or triggered by a
  `v*` tag, and publishes artifacts named
  `CineraTV-v<version>-release.apk` / `.aab`.

## [1.9.2] - 2026-12-24

### Fixed

- **Wrong CS3/CloudStream video selection.** Provider results are now chosen by
  title match first, with the year as a bonus rather than the deciding factor.
  Single-word titles must match exactly, sequel markers are rejected, bracketed
  release years are ignored, and the opened provider page's own title is
  re-checked. This stops cases such as `Up` resolving to `Up in the Air` and
  `Home Alone` resolving to a sequel.
- **Player frame flashing over the previous screen.** The video surface is now
  paused and detached immediately when leaving the player, instead of remaining
  visible during the navigation exit transition.

## [1.9.1] - 2026-12-24

### Added

- **Software HEVC 10-bit fallback (`nextlib-media3ext`).** Bundled NextLib's
  FFmpeg video/audio decoder for `arm64-v8a` only (+5.1 MB APK) with Media3
  `1.7.1`, configured via `NextRenderersFactory` (`EXTENSION_RENDERER_MODE_ON`
  + decoder fallback). Hardware `MediaCodec` stays primary; ExoPlayer falls
  back to CPU decode only when hardware cannot handle a format (e.g., 10-bit
  HEVC `NO_EXCEEDS_CAPABILITIES`).
- **Active video decoder logging.** Logs NextLib FFmpeg availability and the
  active video decoder name under the `CineraPlayer` logcat tag.

### Changed

- **Compact ExoPlayer overlay.** Moved the **P2P** toggle to the top bar with a
  distinct `Hub` icon and shorter telemetry readout, switched top-bar Cast/PiP
  to icon-only pills on compact viewports, tightened padding/transport/seek bar
  dimensions, and switched all bottom-rail chips to compact `dense` style with
  aligned subtitle and X-Ray snippet offsets.

## [1.9.0] - 2026-12-23

### Added

- **First-run Setup Wizard.** Guided 5-step onboarding for fresh installs
  covering stream/add-on setup (including inline `.cs3` repositories), quality
  limits, default audio & subtitle languages, and Material You theming.
- **Simkl Device/PIN OAuth & two-way IMDb sync.** Connect a free Simkl account
  from Settings → Storage & Updates with automatic watched-state push support.
- **Open in External Player with progress sync.** Launch VLC, mpv-android, MX
  Player, Just Player, or Nova Video Player from the player overlay or error
  card with full title/episode metadata, headers, resume position, and subtitle
  URLs, syncing completion or playback position back into Cinera TV on return.
- **ExoPlayer codec-unsupported hints.** Detects `MediaCodec` decode failures
  (e.g. 10-bit HEVC / HDR) and guides users to open an external player or pick
  an x264 / 8-bit source.
- **Series episode watched indicator & long-press menu.** Displays a check icon
  on watched episodes (on both Detail and Player episode lists) with a
  long-press / `MENU` dropdown to **Set as Watched** or **Unset Watched**.
- **Long-press card menus.** Added context menus for Continue Watching cards
  (Details, Clear Progress, Remove from Library, Mark as Watched) and poster
  cards (Details, Add/Remove from Library).
- **Full cast & crew enrichment.** Added `CreditsEnricher` using TVMaze (series)
  and Wikidata (movies/fallback) to load full cast lists with portraits and roles
  beyond Cinemeta's 3-actor cap, plus director and producer names.
- **X-Ray display mode & cycling.** Choose whether X-Ray trivia snippets appear
  with player controls or on pause, cycling facts on every re-open.
- **Direct HTTP / CloudStream pre-buffer.** Buffers ~3% of duration (clamped
  10s–45s) behind the logo-fill overlay before playback starts.

### Changed

- **Cleaner Detail screen.** Removed the redundant Details tab and always show
  the Cast & Crew section (director/producer names only + full horizontal cast
  portrait row) above Episodes for series.
- **Torrentio default directory URL.** Updated the curated Torrentio URL to
  `https://torrentio.strem.fun/manifest.json` so 1080p SDR streams are no longer
  filtered out by default.
- **CI memory headroom.** Raised Gradle daemon heap limit to `4096m` to avoid
  `ApkFlinger` OOM errors on GitHub Actions.

### Fixed

- Fixed Detail trailer `TextureView` deadlock preventing previews from showing.
- Fixed CloudStream resume HTTP `403` errors by persisting request headers in
  Room (`v2` migration) and keeping resume position on **Pick Source** recovery.
- Fixed Android 16 spatializer 5.1 AAC `AudioTrack` buffering loops by opting
  out of spatialization and adding a 2s post-buffer overlay safety release.

## [1.8.1] - 2026-12-23

### Added

- **Aperture C adaptive launcher icon & Material You monochrome layer.**
  Replaced the legacy raster launcher foreground across both `:app` and
  `:receiver` with crisp VectorDrawable artwork and Android 13+ `<monochrome>`
  themed icon support.
- **Dynamic theme-reactive rail logo.** Added `CineraDynamicLogoHeader` inside
  `TvCinemaNavRail`, rendered natively in Compose `Canvas` so the landscape logo
  adapts smoothly across all 6 curated palettes, Material You Dynamic Color, and
  Light/Dark mode.
- **Show buffering details setting.** Added `showBufferInfo` to `PlayerPrefs`
  and a **"Show buffering details"** toggle in Settings → Player & Subtitles to
  optionally hide peer count, speed, and connection status for a clean logo-only
  buffering screen.
- **Logo-Fill buffering for CloudStream & Direct HTTP streams.** Extended
  `LogoFillBufferingOverlay` to trigger during initial non-magnet buffering
  until `onRenderedFirstFrame()` fires; mid-stream rebuffers keep using the
  lightweight spinner.

### Changed

- **Zero-jitter double-ring focus.** Updated `Modifier.editorialDoubleRing` to
  draw both rings inside `drawWithContent` so D-pad focus changes never shrink
  or reflow card layouts.
- **Smooth 450ms trailer crossfade.** Switched Detail trailer previews to a
  `TextureView`-backed `PlayerView` (`view_trailer_texture_player.xml`) for true
  hardware-composited alpha crossfading.
- **Left-aligned 3–5 line X-Ray paused trivia snippet.** Replaced the
  full-width `TvFocusableSurface` wrapper on `PlayerTriviaSnippetChip` with a
  compact left-column container (`36%` width, `210..330dp`), subtle amber accent
  bar, translucent scrim, and clean alignment directly below Title & Subtitle.
- **Editorial typography consistency.** Applied `OutfitFontFamily` to section
  headings and `JetBrainsMonoFontFamily` to technical badges, ratings, URLs,
  cache counts, and version readouts across Discover, Library, Add-ons Hub,
  Settings, and the buffering loader.

## [1.8.0] - 2026-12-23

### Added

- **Editorial UI/UX overhaul.** Replaced neon accents with 6 curated dark-room
  palettes (*Criterion Brass*, *Velvet Matinee*, *Nordic Hi-Fi*, *Botanical
  Slate*, *Swiss Terracotta*, *Leica Monochrome*), crisp zero-glow double-ring
  TV focus, collapsible 64dp TV navigation rail, and a clean 58dp mobile bottom
  bar with active-only pill highlights.
- **Material You Dynamic Theme.** Added a **Dynamic colour (Material You)**
  toggle in Settings → Appearance for Android 12+ devices with graceful fallback
  to the curated palettes on older versions.
- **Animated Home hero carousel.** Compact above-the-fold hero with Ken Burns
  drift, 600ms backdrop crossfade, staggered typography reveal, and 7-second
  auto-advance pills that pause on focus.
- **Auto-play Detail trailers.** Detail pages resolve Cinemeta YouTube trailers
  via NewPipeExtractor, crossfade into a full-bleed muted preview after a 1.5s
  dwell, black out the backdrop during playback, pause automatically past 35%
  scroll, and feature an interactive auto-hiding `PREVIEW` audio toggle.
- **Cast portraits.** Detail Cast & Crew and Player X-Ray display rounded actor
  portraits resolved from Cinemeta/CloudStream metadata or Wikipedia's public
  API, with initials-monogram fallbacks.
- **Prime Video X-Ray–style Trivia & Cast overlay.** Tap **X-Ray** in the player
  HUD (or the translucent left-aligned `XRAY` trivia snippet when paused) to
  browse cast portraits and episode/title production trivia without interrupting
  playback.
- **Default Audio & Subtitle languages.** Configure preferred audio and subtitle
  languages in Settings → Player & Subtitles; the player automatically selects
  matching embedded subtitles first (preferring full non-forced tracks) with
  online subtitle fallback.
- **Live subtitle preview** in Settings → Player & Subtitles, plus refreshed
  Discover, Library, Add-ons Hub, and 5-category master-detail Settings screens.

### Changed

- **ExoPlayer P2P telemetry disabled by default** (can still be toggled on in
  the player HUD).
- **Landscape & TV layout polish** with `.clipToBounds()` on Home and Detail
  heroes, responsive viewport-clamped hero heights, and compact `TV` card labels
  on mobile so release years never truncate.

## [1.7.0] - 2026-12-19

### Added

- **Real plugin browsing.** The Discover source filter now shows an installed
  CloudStream plugin's own catalogue instead of intersecting it with Cinemeta.
  Provider titles open a detail page with the provider's plot, episodes and
  links, and streams resolve from that exact provider payload.
- **Cast queue and auto-next.** Casting a series builds a queue of upcoming
  episodes. The phone resolves the next episode when the current one ends, the
  remote has a **Next episode** action, and the TV shows an **Up Next** hint
  near the end.
- **Cast reconnect/resume.** A short Wi-Fi drop no longer tears down the relay.
  The phone reconnects while the TV keeps playing, and the receiver waits 20
  seconds for the controller before stopping.
- **Cast mini-player.** The active TV session stays visible above the bottom
  navigation while you browse the rest of the app.
- **Home personalization.** Adds an **Up Next** row, a **Because you watched**
  row from local history, and a **Hide finished titles** option. All are
  controlled in Settings → Home.

### Changed

- **Add-ons page redesigned** into four focused tabs: Sources, Add-ons, Import
  and Advanced. Cards and sections are grouped by task instead of one long pile.

### Removed

- **Trakt integration** and its build-time `TRAKT_CLIENT_ID` /
  `TRAKT_CLIENT_SECRET` fields. The feature was not usable without per-user API
  keys and has been removed from Settings and playback.

## [1.6.0] - 2026-12-19

### Added

- **Richer Home shelves.** Besides Popular and Top Rated, Home can show New
  Movies/Series for the current year, a Kids row (Family + Animation) and genre
  rows for Action, Comedy, Sci-Fi, Horror, Drama and Romance that mix movies and
  series. **Settings → Home** controls which groups appear.
- **Rotating hero banner.** The Home banner now rotates every 10 seconds. Choose
  **Trending** (cycles the popular movie/series pool) or **Random** (picks from
  all enabled shelves). Focusing a shelf card pins that title for 25 seconds.
- **Discover → Kids** category, combining Cinemeta Family and Animation titles
  sorted by IMDb rating.
- **Discover source filter.** Pick an installed CloudStream plugin (Streamplay,
  Dubindo, Layarkaca, …) to keep only Cinemeta titles that plugin currently
  lists in its search or main page. Torrentio is stream-only and exposes no
  catalogue, so it cannot be used as a Discover filter.

## [1.5.0] - 2026-12-19

### Added

- **Full cast remote.** The phone's now-playing cast screen now has a draggable
  seek bar, -30s/+30s, playback speed (0.5×–2×), TV player volume with mute,
  aspect mode (Fit/Fill/Stretch), subtitle switching, and audio track selection.
- **Mid-cast change controls.** New control messages let the phone change speed,
  volume, aspect, subtitle and audio track while casting. The phone relays every
  subtitle option through its local media server so the TV never fetches remote
  subtitle URLs.
- **TV-side OSD.** On the receiver, the TV remote's Up or Menu button opens a
  control panel with a progress bar and rows for play/pause, subtitles, audio,
  speed, aspect and stop. Up/Down selects a row, OK activates it, Left/Right
  seeks ±10s, and Back closes the panel.
- **Audio track reporting.** The receiver reports the audio renditions ExoPlayer
  exposes so the phone and TV OSD can switch between them.
- **Notification transport actions.** The cast notification now has Back 30s,
  Play/Pause, Forward 30s and Stop actions.

## [1.4.1] - 2026-12-19

### Fixed

- **Pairing code invisible on some TV boxes.** The receiver's waiting screen
  used a fixed-size card that could be clipped by the TV's reported density and
  height, leaving a dark rectangle where the code should be. The screen now
  scrolls, the code sits on a high-contrast amber plate, and the code is also
  echoed in the status line.
- **TV subtitles missing.** OpenSubtitles v3 serves SubRip from extensionless
  URLs, but the cast relay labelled them as WebVTT, so the TV's parser dropped
  every cue. Subtitle MIME guessing is now shared with the local player and
  defaults to SubRip.
- **No subtitle choice when casting from a source picker.** The cast dialog now
  loads the title's subtitle list and lets you pick a track (or Off) before
  casting; the player's currently selected subtitle is preselected.

### Changed

- The receiver's title/status banner now auto-hides after four seconds while
  playing. It stays visible while buffering, paused or in an error state.

## [1.4.0] - 2026-12-18

### Added

- **LAN casting to an Android 6+ TV receiver.** A new lightweight
  `CineraTV-Receiver` APK pairs with the phone over the local network. The phone
  keeps doing all resolution and transport work: CloudStream/addon headers,
  progressive HTTP, VOD HLS playlist/segment/key rewriting, torrent relays and
  external subtitles. The TV only plays phone-local URLs, so it needs no
  CloudStream extensions, WebView, torrent engine or accounts.
- **Pairing and control.** The receiver advertises over NSD and shows a 6-digit
  one-time code. The phone discovers it, pairs with a reusable token, and then
  controls play/pause/seek/stop while receiving playback position and state.
- **Background relay.** Casting runs in a foreground service with a partial wake
  lock and Wi-Fi lock; locking the phone or leaving the app keeps the TV playing.
- **TV remote support.** The receiver's D-pad can play/pause, seek +/-10s and
  stop; its state is reported back to the phone.

### Changed

- The player's Cast chip now opens the local TV pairing/device picker instead of
  Android's system cast settings.
- A **Play on TV** mode is available in the Watch Source picker, so a source can
  be cast without starting local playback first.
- `PlaybackRequest` carries the provider's container hint; CloudStream M3U8
  links are relayed as HLS instead of being treated as progressive files.

### Limitations

- Direct play only: no phone-side transcode, so HEVC/DTS/AC3 decoder support
  depends on the TV.
- VOD HLS and progressive HTTP are supported; DASH, DRM and live HLS are not.
- Torrent cast requires the phone to be Android 9+.
- Episode auto-next and automatic reconnect after a network drop are not in
  this first cut; pick the next episode or restart the cast from the phone.
- Casting is LAN-only cleartext HTTP/WebSocket; do not expose the phone's cast
  port to the internet.
- Cast sessions save Continue Watching progress, but do not send Trakt watched
  marks. Subtitle/audio switching during a cast is not available yet; the
  external subtitle selected before casting is forwarded.

## [1.3.3] - 2026-12-17

### Fixed

- **Startup crash on Android 7 and older.** The app called the Picture-in-Picture
  state check while opening, but that method exists only on Android 8+. The call
  now runs only on Android 8+ and the app opens on older TV boxes again.

## [1.3.2] - 2026-12-17

### Added

- **On-screen crash report.** If the app crashes, the next launch shows the
  saved error text (with app version, Android version and device model) so the
  cause can be read or photographed on a TV box without USB debugging. Press
  **Close and try again** to clear the report and restart the app.

## [1.3.1] - 2026-12-17

### Added

- **Trakt integration.** Settings has a new **Trakt** card. Sign in with Trakt's
  device-code login, read your recent watched history from Trakt, and
  automatically mark a movie or episode as watched on Trakt when playback
  reaches 85% of its duration. Trakt requires per-app API keys: paste your
  Client ID and Client Secret in Settings, or build with the `TRAKT_CLIENT_ID`
  and `TRAKT_CLIENT_SECRET` environment variables.

## [1.3.0] - 2026-12-17

### Added

- **In-app updates from GitHub Releases.** Settings has a new **App Update**
  card that checks the latest `askairt/cineratv` release, shows the new version
  and its changelog, downloads the APK with progress, and opens the system
  installer. It also shows the installed version and asks for the "Install
  unknown apps" permission on Android 8+.

## [1.2.0] - 2026-12-17

### Added

- **Incremental CloudStream link streaming & `LinkCache`.** CloudStream links
  now stream progressively into the Watch Source picker as each extractor
  finishes instead of waiting for all embed hosts to complete, backed by a
  10-minute bounded in-memory `LinkCache` (pattern inspired by
  [`itswill00/bitstream`](https://github.com/itswill00/bitstream)'s
  `PlaybackResolver` and `LinkCache`).
- **Unified quality filter & Watch Source filtering.** A single quality
  allow-list (`4K`, `1440p`, `1080p`, `720p`, `480p`, `360p`, `240p`, `144p`,
  `HLS`, `HD`) now governs both torrents and CloudStream sources (with HDR
  detection), drives the Watch Source quality tabs, and pairs with a dynamic
  provider dropdown (`All Providers`, `Torrentio`, `Streamplay`, etc.).
- **In-player Sources sidebar.** Added a **Sources** button to the player
  controls that opens a right-hand source picker drawer to switch streams
  without leaving playback.
- **Theme palettes & Light/Dark mode.** Added 6 curated theme color palettes
  with full Light, Dark, and System mode support.
- **App Settings tab.** Replaced the Magnet tab in the main navigation with
  **Settings** (Appearance, Stream & Quality Preferences, Link Cache
  management, and quick access to the Magnet launcher).
- **"Where to Watch" on detail screen.** WatchHub / official streaming service
  links (Netflix, Prime Video, Disney+, etc.) now appear directly on the
  movie/series detail screen instead of cluttering the Watch Source sidebar.

### Fixed

- Fixed CloudStream `qualityLabel()` mapping pixel heights (`144`–`2160`) and
  HDR tags instead of band indices.
- Removed redundant flat `search()` fallback and sequentialized detail-page
  fetches in `CloudStreamResolver` to reduce unnecessary network requests.

## [1.1.1] - 2026-12-17

### Changed

- **Faster stream search.** With many CloudStream providers installed, at most
  five query at the same time and the whole search stops after 40 seconds, so
  slow addons no longer stall the list. Per-provider timeouts are tighter
  (search 12s / detail 15s / links 30s) and results still stream in as they
  arrive.
- **Shorter source list.** Each provider group collapses to its best four links
  behind a "Show N more" row, and identical magnets/direct URLs returned by
  several providers are deduplicated.

## [1.1.0] - 2026-12-17

### Added

- **CloudStream (`.cs3`) extension providers.** New Sources tab installs addons
  from community repositories (the bundled `MegaProvider` registers them); their
  streams, official watch links and episode lists plug straight into the player.
- **Player gestures.** Single tap toggles the controls; double tap seeks -10s on
  the left / +10s on the right / toggles play-pause in the middle; a vertical
  swipe on the left edge adjusts volume and on the right edge adjusts brightness,
  each with an on-screen HUD.
- **Subtitle customization.** The subtitle drawer now has caption style controls
  (colour, size, background) that persist between sessions, and "Off" now also
  disables subtitles embedded in the stream container.
- **Fill-mode caption fix.** Captions are rendered in a Compose overlay, so the
  "Fill" screen mode no longer zooms and crops them off the edges.
- **Compact transport dock.** Rebuilt the player OSD with a bottom seek/transport
  dock, a settings rail (audio, subtitles, P2P, screen mode, speed, episodes) and
  a slimmer seek bar.
- **Phone support.** Responsive scaling for portrait phones, landscape-only
  immersive playback, and picture-in-picture that shows video only.
- **Android 6/7 compatibility.** Bundled ISRG Root X1/X2 certificates and a TLS
  1.2/1.3-capable socket wrapper so posters and metadata load from Let's Encrypt
  hosts on Android 6; torrent streaming is guarded with a clear "unsupported"
  message below Android 9 (the libtorrent4j native engine needs API 28+).
- **CI & signed releases.** GitHub Actions build/unit-test every push and publish
  a signed APK + Android App Bundle for every `v*` tag.

### Changed

- Stream picking moved into an edge-anchored, translucent right-side drawer that
  reuses the last provider/addon for the next episode.

### Fixed

- Subtitle "Off" actually turns off embedded captions.
- Fill screen mode no longer crops captions.
- Posters/downloads from Let's Encrypt hosts now load on Android 6/7.

## [1.0.0] - 2026-12-15

### Added

- Initial release: Android TV + phone app with an Open Cinema catalogue, Stremio
  addon support, BitTorrent (magnet) streaming via libtorrent4j and Media3
  playback with picture-in-picture.
