# Cinera TV

Cinera TV is an Android TV-first movie and TV show catalog and video player built for living-room remotes, mice, and touchscreens on Android 6.0 (API 23) and up. It combines Cinemeta's open metadata catalog, user-configured open Stremio-compatible addon URLs, a built-in Media3 ExoPlayer, and a local sequential BitTorrent streaming engine with on-device watchlist and watch-history tracking.

---

## User Review & Critical Decisions

> [!IMPORTANT]
> The plan incorporates all four choices you confirmed, alongside key platform and build decisions below. Please review and approve to begin building.

- **Metadata & Addon Sources (Confirmed)**: Powered by Cinemeta's open catalog API (`v3-cinemeta.strem.io`) for movies, TV shows, cast, directors, ratings, release info, and episode guides—plus an Addons Manager where you can install any standard Stremio-compatible HTTP addon manifest URL. No unauthorized piracy scrapers or Torrentio endpoints are pre-installed or hardcoded; instead, a built-in **Open Cinema** public-domain catalog is included so you can test playback immediately out of the box.
- **Video Player & Local Magnet Streaming (Confirmed)**: Built-in Jetpack Media3 ExoPlayer supporting HLS, DASH, MP4/MKV, subtitles, and resume-from-position, paired with an in-app `libtorrent4j` sequential streaming engine and loopback HTTP byte-range server for local playback of user-provided or addon-provided magnet links.
- **Local On-Device Storage (Confirmed)**: Watchlist, Continue Watching progress, installed custom addon manifests, and recent magnet/stream links are persisted locally on-device using Room (no account or sign-in required).
- **Visual Theme (Confirmed)**: **Cinema Dark** aesthetic with deep obsidian charcoal surfaces, warm amber focus rings and highlights, and high-contrast typography engineered for 10-foot TV viewing.
- **Android 6.0 Compatibility & Gradle APK Copy**: `minSdk` will be set to **23 (Android 6.0 Marshmallow)** with both `armeabi-v7a` and `arm64-v8a` (plus `x86`/`x86_64`) native support for `libtorrent4j`. A Gradle post-build copy task will automatically copy the generated APK to the project root directory after `assembleDebug` or `assembleRelease` succeeds without modifying Gradle's primary output paths.

---

## 1. Overview & Core Concept

- **What It Does**: Cinera TV delivers a unified living-room media hub where users browse trending and top-rated movies and TV series, inspect full detail pages (synopsis, cast, director, genres, ratings, and season-by-season episode lists), launch streams from installed open addons or direct magnet/HTTP URLs, and watch directly in an integrated TV-friendly video player.
- **Target Audience / Persona**: Android TV box owners (including legacy Android 6.0 hardware), tablet users, and phone users who want a fast, account-free, remote-friendly media browser and player that works smoothly with a D-pad remote, air mouse, or touchscreen.
- **Key Value**: Zero-account privacy, immediate 10-foot D-pad navigability, smooth local sequential magnet-to-ExoPlayer streaming without external apps, and automatic APK export to the project root for easy sideloading onto TV boxes.

---

## 2. User Experience & Visual Design

### Key User Flows

1. **Home & Discover (10-Foot Living Room Start)**:
   - Opens with a full-bleed **Featured Hero Backdrop** showcasing the currently focused movie or TV show (title, year, rating badge, runtime/genre pills, synopsis, and quick `Details` / `Add to Library` actions).
   - Below the hero sit horizontal poster shelves: **Continue Watching** (when progress exists), **Popular Movies**, **Popular TV Series**, **Top Rated Movies**, **Open Cinema (Ready to Stream)**, and shelves from any user-enabled custom catalog addons.
   - A compact **Left Navigation Rail** on TV/landscape screens (automatically adapting to a sleek bottom bar on narrow portrait phones) provides instant access to **Home**, **Discover**, **Library**, **Magnet / Direct URL**, and **Addons & Settings**.
2. **Search & Browse (Discover)**:
   - Filterable grid/rows across Movies and TV Series with D-pad-friendly search input, genre chips, and instant Cinemeta search results.
3. **Movie & TV Detail Experience**:
   - Full-bleed atmospheric backdrop gradient with poster artwork, release year, IMDb rating, runtime, genre tags, full overview, director credits, and a horizontal **Cast** strip.
   - For TV Series: an interactive **Season Selector** pill row paired with a scrollable **Episode List** displaying episode thumbnails, numbers, titles, air dates, and overviews.
   - **Stream Sources Drawer / Panel**: Selecting **Watch** (or clicking an episode) queries all enabled stream-capable addons (plus Open Cinema for public-domain titles) via the open Stremio stream endpoint, displaying available streams with quality, source badge, and stream type (HTTP/HLS or Magnet/InfoHash), alongside a quick **"Paste Magnet or Stream URL"** action.
4. **Built-In Video Player & Torrent Buffer HUD**:
   - Fullscreen Media3 ExoPlayer with custom Cinema Dark OSD controls tailored for both TV D-pad and touch/mouse:
     - **D-pad Left / Right**: Seek backward/forward 10s (with visual scrub preview bar).
     - **D-pad Center / Play-Pause**: Toggle playback and summon/dismiss the overlay.
     - **D-pad Up / Down**: Reveal overlay controls, subtitle/audio track selector, playback speed, and torrent telemetry pill.
     - **Magnet Buffering Overlay**: Displays live peer count, download speed (KB/s or MB/s), sequential buffer readiness %, active filename, and a Cancel button while the first sequential pieces load before auto-starting playback.
   - Automatically saves playback position to Room so users can pick up where they left off under **Continue Watching**.
5. **Addons & Magnet Launcher**:
   - **Magnet / URL Screen**: Clean form to paste any `magnet:?...` or direct `.mp4` / `.m3u8` URL and launch playback immediately, plus a **Recent Direct Streams** list for 1-click replay.
   - **Addons & Settings Screen**: Displays built-in **Cinemeta** (metadata) and **Open Cinema** (public domain streams), plus an **"Add Addon by Manifest URL"** dialog that fetches and validates `manifest.json`, enables/disables or removes custom addons, shows torrent cache size with a **Clear Cache** button, and lets users configure max download speed / sequential buffer size.

### Visual Identity & Theme

- **Aesthetic Direction**: **Cinema Dark** — theatrical warmth and editorial restraint inspired by boutique screening rooms. No sterile flat gray cards or harsh neon gradients; depth comes from subtle radial vignette gradients, warm obsidian elevation tiers, and crisp amber focus illumination.
- **Color Palette & Mood**:
  - Background Canvas: `#0D0E12` (Deep Cinema Obsidian)
  - Elevated Surface / Cards: `#161820` and `#1E212B` (Charcoal Slate tiers)
  - Primary Accent: `#F5A623` (Warm Projector Amber — focus borders, active play CTAs, progress bars)
  - Secondary Accent: `#E07A38` (Burnt Terracotta — secondary highlights & rating badges)
  - Text Primary / Secondary: `#F5F3EE` (Warm Alabaster) / `#9CA0AD` (Muted Pewter)
  - Semantic States: `#34D399` (Healthy peers/stream ready), `#EF4444` (Error / unreachable addon)
- **Typography & Hierarchy**:
  - Bundled locally as static `.ttf` resources for guaranteed offline TV rendering:
    - **Display / Titles**: *Outfit* (bold, geometric, effortlessly legible from 10 feet away)
    - **Body / Synopses & Metadata**: *Plus Jakarta Sans* (clean, generous counters for small TV subtitles)
    - **Telemetry / Bitrate / Magnet Specs**: *JetBrains Mono* (tabular numerals for download speed, peer counts, and timestamps)
- **TV Focus System, Mouse & Touch Ergonomics**:
  - Every focusable poster card, episode row, nav item, and button displays a coordinated 3-part focus state: **1.06x spring scale**, **2.5dp Warm Amber focus outline**, and a soft ambient glow shadow.
  - All interactive targets enforce a minimum `48.dp` hit box and Material ripples so mouse pointers, air mice, and touchscreens feel equally responsive.
  - Safe overscan margins (`24.dp`–`32.dp` outer framing on TV) prevent clipping on older 1080p/720p TV displays while `WindowInsets.safeDrawing` handles phone cutouts cleanly.

### Interactive Feedback & Motion

- Smooth spring scale animations (`< 220ms`) as D-pad focus glides across poster rails.
- Crossfading hero backdrop (`300ms`) synchronized with the focused poster card.
- Shimmering charcoal skeleton loaders during catalog/meta/stream fetches, friendly empty states (e.g., empty watchlist or zero stream results with a direct "Open Addons" / "Paste Magnet" CTA), and non-intrusive error banners with Retry buttons.

---

## 3. Key Product Decisions & Trade-Offs

- **Cinemeta + Open Addon Protocol + Built-In Public Domain Streams**:
  - *Chosen Approach*: Use Cinemeta (`https://v3-cinemeta.strem.io`) as the default zero-key catalog/meta provider, implement the standard Stremio Addon HTTP protocol (`manifest.json`, `catalog`, `meta`, `stream`) for user-added addons, and bundle a lightweight built-in Open Cinema source for legal public-domain films (e.g., Blender Open Movies) for instant playback testing.
  - *Why*: Delivers rich movies/TV data (cast, posters, backdrops, episodes) with zero API-key setup while respecting legal boundaries and remaining extensible via standard open addon manifests.
  - *Alternatives Considered*: TMDB API (requires every user to register and enter a personal API key) or hardcoding third-party piracy scrapers (not supported).
- **In-App `libtorrent4j` Sequential Engine + Loopback HTTP Range Proxy**:
  - *Chosen Approach*: Run a `libtorrent4j` `SessionManager` storing temporary torrent pieces in app-private `cacheDir`, prioritize sequential piece downloads (first + last pieces for MP4 `moov` atom + moving read-ahead window), and serve the active video file through an embedded lightweight `ServerSocket` HTTP/1.1 Range server (`http://127.0.0.1:<port>/stream`) directly into Media3 ExoPlayer.
  - *Why*: Keeps playback 100% inside the app with full seeking support, requires **zero external storage permissions** on Android 6.0 through Android 16 (Play Policy compliant), and cleanly cleans up temporary files when playback stops.
  - *Alternatives Considered*: Handing magnet links off to external apps (breaks the integrated living-room TV experience) or writing directly to external storage (requires legacy runtime permissions on Android 6.0).
- **Room Local Persistence (No Sign-In)**:
  - *Chosen Approach*: Persist Library/Watchlist items, Continue Watching playback positions, installed Custom Addons, and Recent Direct Streams in a local Room SQLite database exposed via reactive `Flow` repositories.
  - *Why*: Matches your explicit local-only preference, starts instantaneously on Android TV boxes without awkward TV remote sign-in flows, and works offline for saved library state.
  - *Alternatives Considered*: Cloud Firestore with Google Sign-In (unnecessary friction for a single-device TV box).
- **Android 6.0 (API 23) First + Adaptive Compose UI + Post-Build APK Copy**:
  - *Chosen Approach*: Configure `minSdk = 23`, include Android TV Leanback manifest flags (`leanback` + `touchscreen` both `required="false"`), declare a custom TV launcher banner + adaptive icon, and hook a Gradle `Copy` task onto `assembleDebug` and `assembleRelease` to copy the built `.apk` into the project root directory.
  - *Why*: Guarantees broad compatibility across older Android 6.0 TV boxes and modern phones/tablets alike, while leaving Gradle's standard build output directory intact and still placing a convenient APK copy at the project root.
  - *Alternatives Considered*: Restricting to Android TV-only Leanback XML widgets (poor mouse/touch experience and higher maintenance than responsive Compose with custom TV focus handling).

---

## 4. Technical Architecture & Data Strategy *(Technical Reference)*

### Architecture & Component Diagram

```text
┌──────────────────────────────────────────────────────────────────────────────┐
│                     UI Layer (Jetpack Compose · TV & Touch)                  │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐  ┌──────────────────┐  │
│  │  Home &      │  │   Detail &   │  │  Built-In    │  │ Addons, Library  │  │
│  │  Discover    │  │   Episodes   │  │ Media3 Player│  │ & Magnet Launch  │  │
│  └──────┬───────┘  └──────┬───────┘  └──────┬───────┘  └────────┬─────────┘  │
│         │   D-Pad Focus System · Cinema Dark Theme · Adaptive Rail/Bar       │
└─────────┼─────────────────┼─────────────────┼───────────────────┼────────────┘
          ▼                 ▼                 ▼                   ▼
┌──────────────────────────────────────────────────────────────────────────────┐
│                  ViewModel & UI State Layer (StateFlow / MVVM)               │
│   HomeViewModel · DiscoverViewModel · DetailViewModel · PlayerViewModel      │
│                        LibraryViewModel · AddonsViewModel                    │
└─────────┬───────────────────────────────────┬───────────────────┬────────────┘
          ▼                                   ▼                   ▼
┌─────────────────────────┐   ┌───────────────────────────┐   ┌────────────────┐
│   Catalog & Addon Repo  │   │  Local Streaming Engine   │   │  Local Storage │
│                         │   │                           │   │   (Room DB)    │
│ • Cinemeta API (Retrofit│   │ • TorrentStreamManager    │   │ • WatchlistDao │
│   + OkHttp + Moshi)     │   │   (libtorrent4j DHT +     │   │ • HistoryDao   │
│ • Generic Stremio HTTP  │   │    sequential piece prio) │   │ • AddonDao     │
│   Addon Protocol Client │   │ • LocalHttpRangeServer    │   │ • DirectUrlDao │
│ • Open Cinema Public    │   │   (127.0.0.1 HTTP 206)    │   │                │
│   Domain Stream Source  │   │ • Media3 ExoPlayer Bridge │   │ App Cache Dir  │
└─────────────────────────┘   └───────────────────────────┘   └────────────────┘
```

### Data Model & State

- **MediaItem / MediaDetail** (Network + Domain): IMDb/catalog ID, media type (`movie` / `series`), title, poster URL, backdrop URL, release info, rating, runtime, genres, directors, cast list, overview, and ordered list of **Episode** entries (id, season, episode number, title, released date, thumbnail, overview).
- **StreamSource** (Domain): Resolved stream title, description/quality tag, addon source name, direct HTTP/HLS URL OR `infoHash` + `fileIdx` / `magnetUri`, and optional external subtitle tracks.
- **Room Entities**:
  - `LibraryItemEntity`: Saved watchlist movies/series (ID, type, title, poster, rating, release year, added timestamp).
  - `WatchHistoryEntity`: Continue Watching progress (media ID, episode ID if series, title, poster/thumbnail, last position ms, duration ms, updated timestamp).
  - `InstalledAddonEntity`: Addon ID, manifest URL, base URL, name, description, version, supported resources (`catalog`, `meta`, `stream`), supported types, enabled flag.
  - `RecentStreamEntity`: User-entered direct magnet/HTTP URLs with display label and last-played timestamp.

### Interactive Component & State Mapping

- **Home & Discover Navigation**: Moving D-pad focus across any poster updates `focusedMedia` in `HomeViewModel`, triggering a smooth crossfade of the Hero Backdrop without stealing focus; pressing Center/Click navigates to the Detail screen passing `(type, id)`.
- **Detail & Episode Selection**: Loading a detail screen fetches full metadata from Cinemeta (or the owning catalog addon) and observes Room's `isInLibrary(id)` flow. Switching a Season chip filters the visible episode list; pressing **Watch** or selecting an episode opens the Stream Picker sheet and asynchronously queries all enabled `stream`-capable addons (plus Open Cinema if matched) with per-addon loading and error states.
- **Magnet-to-Player Playback Pipeline**:
  1. Selecting an HTTP/HLS stream immediately initializes Media3 ExoPlayer with the URL and resumes from saved Room `WatchHistoryEntity` position.
  2. Selecting a Magnet URI or `infoHash` starts `TorrentStreamManager`, which adds the magnet to `libtorrent4j` with sequential piece prioritization, selects the largest video file (or specified `fileIdx`), opens `LocalHttpRangeServer` on an ephemeral `127.0.0.1` port, and emits live `TorrentStats` (`state`, `peers`, `downloadSpeedBps`, `bufferPercent`, `fileName`) to `PlayerViewModel`.
  3. Once initial header/footer pieces reach the buffer threshold, `PlayerViewModel` hands `http://127.0.0.1:<port>/stream` to ExoPlayer, which streams smoothly with full Range-request seeking while saving progress every 10 seconds and on pause/exit.
- **Addon Management & Cache Control**: Submitting a manifest URL in the Addons screen fetches and validates `manifest.json`, persists it to `AddonDao`, and immediately exposes its catalogs/streams across the app. Toggling or deleting an addon updates active queries reactively; clearing torrent cache stops idle sessions and purges `cacheDir/torrent_cache`.
- **Gradle Post-Build APK Copy**: After `assembleDebug` or `assembleRelease` completes, a dedicated Gradle copy task copies the resulting `.apk` into the project root folder (e.g. `CineraTV-debug.apk` / `CineraTV-release.apk`) without relocating Gradle's default build outputs.
