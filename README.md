# Cinera TV

An Android TV-first movie and TV catalog app. Browsing is powered by Cinemeta metadata and open
Stremio-compatible addons; playback runs through Media3 ExoPlayer, with local magnet streaming
supported by an embedded libtorrent4j engine and a local HTTP range server.

## Features

- **Home / Discover / Library** — TV-optimized focus-driven UI built with Compose
- **Cinemeta catalog** — open metadata for movies and series
- **Stremio addons** — install any Stremio-compatible addon via its `manifest.json`
- **Stream selection** — metadata, quality and size filters with sorting
- **Magnet & direct URL** — paste a `magnet:` link or an HTTP(S) stream
- **Playback** — Media3 ExoPlayer with HLS/DASH support and audio track selection
- **Local library** — bookmarks persisted with Room

## Requirements

- JDK 17
- Android SDK with **platform 36.1** and **build-tools 36.0.0**
- Android Studio (recommended) or the Gradle wrapper

## Getting started

1. Point the build at your SDK by creating `local.properties`:

   ```properties
   sdk.dir=C\:\\path\\to\\Android\\Sdk
   ```

   (Or set the `ANDROID_HOME` environment variable instead.)

2. Build the debug APK:

   ```sh
   ./gradlew assembleDebug        # macOS / Linux
   gradlew.bat assembleDebug      # Windows
   ```

   The APK is written to `app/build/outputs/apk/debug/` and copied to
   `CineraTV-debug.apk` in the project root.

3. Install on a device or emulator:

   ```sh
   adb install -r CineraTV-debug.apk
   ```

## Release builds

Release signing is opt-in and configured entirely through environment variables. With none of
them set, `assembleRelease` produces an unsigned APK.

| Variable | Required | Purpose |
| --- | --- | --- |
| `KEYSTORE_PATH` | yes | Path to your `.jks` keystore; setting it enables signing |
| `STORE_PASSWORD` | yes | Keystore password |
| `KEY_PASSWORD` | yes | Key password |
| `KEY_ALIAS` | no | Key alias, defaults to `upload` |

```sh
KEYSTORE_PATH=/path/to/release.jks STORE_PASSWORD=... KEY_PASSWORD=... ./gradlew assembleRelease
```

## Project layout

```
app/src/main/java/io/github/askairt/cineratv/
├── data/        # Room database, network clients, repositories
├── di/          # Manual dependency container
├── model/       # Domain models
├── player/      # Torrent engine and local HTTP range server
└── ui/          # Compose screens, components, theme, view models
```

## Notes

- `minSdk` is 23 and `targetSdk` is 36.
- Cleartext HTTP is permitted so local addons and the embedded range server can be reached.
- The app declares optional leanback support, so it installs on phones and tablets as well as TV.
