# Third-party notices

Bitstream is built on the work of several open-source projects. Licenses and
upstream links are listed here; where a project is vendored into this tree, the
upstream copyright and license headers are kept in the source files.

## Design inspiration

### BitChord

- Project: https://github.com/kushagrasinghx/BitChord
- License: GNU General Public License v3.0

The liquid-glass visual language of this app (frosted bars, backdrop blur and
refraction) is inspired by BitChord's Liquid Glass UI. Bitstream is an
independent implementation and shares no code with BitChord; it builds its glass
effect on Kyant0/backdrop (below). Bitstream's license (GPL-3.0) is compatible
with BitChord's.

### CloudStream

- Project: https://github.com/recloudstream/cloudstream
- License: GNU General Public License v3.0

The overall shape of Bitstream as an extension-based streaming app follows
CloudStream. The extension API is vendored in `library/` (see below).

## Vendored code

### CloudStream extension API (`library/`)

The `library/` module is derived from the CloudStream project:

- Project: https://github.com/recloudstream/cloudstream
- License: GNU General Public License v3.0 (see the repo root `LICENSE`)

Bitstream is an independent UI that reuses the CloudStream extension API so that
existing `.cs3` extensions keep working. All upstream copyright notices are
retained in the corresponding source files.

### Liquid glass engine (`app/src/main/java/com/bitstream/app/ui/glass/`)

The liquid-glass backdrop engine is vendored from Kyant0/backdrop:

- Project: https://github.com/Kyant0/backdrop
- Copyright 2025 Kyant0
- License: Apache License 2.0

It is included as source under `com.bitstream.app.ui.glass` so the effect builds
against this app's Compose version. Upstream copyright and license headers are
kept in the vendored files.

## Runtime dependencies

These libraries are compiled into the APK and carry their own licenses:

| Dependency | License |
|---|---|
| AndroidX (core, activity, lifecycle, compose, media3, work, room, sqlite) | Apache License 2.0 |
| JetBrains Compose Multiplatform (foundation, material3, runtime, ui) | Apache License 2.0 |
| Kotlin standard library + kotlinx (coroutines, serialization, datetime, io, atomicfu) | Apache License 2.0 |
| Media3 / ExoPlayer (`androidx.media3`) | Apache License 2.0 |
| OkHttp + Okio | Apache License 2.0 |
| Ktor (http, io, utils) | Apache License 2.0 |
| Jackson (core, databind, kotlin module) | Apache License 2.0 |
| Coil 3 (image loading) | Apache License 2.0 |
| Concurrency toolkit (co.touchlab/stately) | Apache License 2.0 |
| cryptography (dev.whyoleg) | Apache License 2.0 |
| jsoup (HTML parser) | MIT License |
| ksoup (HTML parser, KMP) | MIT License |
| Rhino (JavaScript engine) | Mozilla Public License 2.0 |
| NiceHttp (HTTP client used by the extension API) | GNU General Public License v3.0 |
| org.json | Public Domain |
| JSR-305 (findbugs), JSpecify | Apache License 2.0 |
| okhttp-dnsoverhttps | Apache License 2.0 |

Guava and Protobuf Lite ship their license text inside each artifact but do not
publish it in their POM metadata; see their Maven entries for details. The full
resolved dependency list (group:artifact) is what Gradle writes into the APK;
each artifact carries its own license text. Bitstream is distributed under
GPL-3.0, so the GPL-licensed components above (CloudStream API, NiceHttp) are
compatible with this project's license.

## Extensions

Bitstream itself ships **no** media sources. Video providers are third-party
extensions installed at runtime (for example from community repositories). Their
code and content are the responsibility of their respective authors.

Bitstream is not affiliated with CloudStream, BitChord, nor with any extension
author.
