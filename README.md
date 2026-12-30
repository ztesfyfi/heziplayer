# HeziPlayer

An adaptive **Android media player** for phones, tablets, and Android TV. HeziPlayer combines TVBox VOD sources, IPTV live TV, and native/WebView playback in one Android application.

> Android-only project. There is no web version.

## Product direction

**CharmingReel is the reference for the interface and interaction experience. TVBox remains the VOD source and parsing layer.**

HeziPlayer owns the client experience:

- Adaptive home, browse, search, detail, library, IPTV, and settings screens.
- Touch-first phone navigation, tablet layouts, and Android TV / D-pad focus behavior.
- Shared favorites, watch history, and playback progress.

TVBox owns source compatibility and content resolution:

- TVBox JSON configuration import, site management, and enable/disable state.
- Categories, category content, search, VOD detail, play sources, and episodes.
- Provider-specific parsing stays inside `data/tvbox`; UI and playback consume normalized domain models.

IPTV is a separate capability:

- Local M3U/M3U8 and TXT playlist import.
- HTTP(S) playlist import (including user-configured LAN/NAS/Docker endpoints) and Xtream Codes playlist retrieval.
- XMLTV EPG import, programme parsing, and channel-to-programme display.
- Source management and a dedicated first-level Live TV destination.

## Current implementation status

The following reflects code merged into `main`. Open pull requests and physical-device validation are not counted as completed features.

### App framework and navigation

- Kotlin, Jetpack Compose, Material 3, and adaptive Compact / Medium / Expanded layout policy.
- Navigation Compose with top-level destinations and detail/player routes.
- Android TV launcher entry and optional Leanback support.
- TV/tablet two-pane detail layout and focus styling for navigation/showcase elements.
- Koin dependency injection and app-wide error reporting with Snackbar presentation.

### TVBox VOD

- TVBox JSON configuration parsing, validation/preflight, append-only import, persistence, enable/disable, removal, and export.
- Executable type=1 MacCMS-style JSON API provider: categories, category pages, search, detail, play sources, and episodes.
- Multi-provider search with per-site failure isolation and title/year deduplication.
- Shared OkHttp-based network client, response-size limits, and coroutine cancellation safety.
- JS/Spider/JAR site metadata is recognized and preserved.
- A bounded, transport-neutral JS runtime contract and fake tests are merged. **This is not a JavaScript engine and does not execute remote scripts.**
- JavaScript and Spider/JAR providers remain unsupported/disabled. Play resolution currently accepts direct HTTP(S) media URLs; third-party parser IDs are not executed.

### IPTV and EPG

- M3U/M3U8 and TXT playlist parsing.
- HTTP(S) playlist import and Xtream Codes playlist retrieval.
- Room-backed source persistence and source management.
- XMLTV parsing and EPG programme display in the live-channel list.
- Dedicated first-level IPTV navigation destination.
- Import-size limits, off-main-thread parsing, and source-deletion race protection.

MediaHub publish-token subscription, per-subscription site ownership, ETag/304 conditional refresh, immutable local snapshots, Settings subscription management, and startup local-snapshot-first refresh are implemented. Automatic periodic refresh, retry/backoff, bounded Home provider concurrency, robust real-world EPG matching, full Xtream EPG retrieval, and real-source playback validation remain outstanding. A conservative XMLTV channel-name auto-matching change is under review and is not yet part of `main`.

### Playback and artwork

- Media3-backed direct-stream playback coordinator.
- Dedicated WebView playback surface for explicitly configured web player pages.
- Shared normalized playback request types and DataStore playback preferences.
- Native playback resource release when leaving the player screen.
- Coil-based image loading; real poster artwork is shown in the detail hero with a gradient fallback.

Network interruption recovery, bounded retry/source fallback, process recreation, edge-case source/episode switching, and broad subtitle/audio-track device coverage still need work. WebView is best-effort and is not a DRM or paywall bypass.

### Persistence

Room database: `hezi-player.db`, schema version 4. Migrations 1→2, 2→3, and 3→4 are registered. The v1→v4 migration regression test verifies legacy data preservation and the new subscription/snapshot tables. CI exports the generated v4 schema artifact; committing the generated JSON file into the repository is still pending.

| Table | Purpose |
|---|---|
| `favorites` | Saved media and source identity |
| `watch_progress` | Resume position and watch history |
| `tvbox_sites` | Imported TVBox site definitions, enable/order state, and nullable subscription ownership |
| `iptv_sources` | IPTV playlist/source definitions and EPG content |
| `config_subscriptions` | MediaHub publish-token URL, enable state, ETag/Last-Modified and last refresh status |
| `config_snapshots` | Immutable per-subscription JSON payload, SHA-256, validators and source count |

DataStore stores playback engine, speed, preferred quality, subtitle settings, resume/autoplay behavior, and the WebView URL template. MediaHub subscription sites are isolated by `subscriptionId`; refresh applies a validated payload, snapshot, ETag and site replacement in one Room transaction. HTTP 304 leaves the current site set untouched, and a failed refresh preserves the last successful snapshot. The generated Room v4 schema artifact and migration verification are available from CI; committing the generated JSON schema into the repository remains outstanding.

## Architecture

- `ui`: Compose screens, adaptive presentation, and navigation.
- `domain`: normalized media models and repository contracts.
- `data/tvbox`: TVBox configuration, provider contracts, JSON provider, and runtime boundary.
- `data/iptv`: playlist parsers, Xtream integration, XMLTV parser, and EPG mapping.
- `data/local`: Room database, DAOs, entities, and local media store.
- `data/network`: shared OkHttp-based network client.
- `data/playback`: Media3 and WebView playback integration.
- `data/preferences`: DataStore-backed player preferences.

See [Product Architecture](docs/PRODUCT_ARCHITECTURE.md), [Data Layer Status](docs/DATA_LAYER.md), [Room Migration Policy](docs/ROOM_MIGRATIONS.md), and [TVBox Script Runtime Security](docs/TVBOX_SCRIPT_RUNTIME_SECURITY.md).

## Build

The GitHub Actions workflow uses JDK 17 and Gradle 8.13, runs JVM unit tests, and builds a debug APK.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Release signing

Release signing is configured but remains inactive until a keystore and its credentials are supplied. Do not commit a keystore or passwords to the repository.

For GitHub Actions, add these repository Actions secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
|---|---|
| `HEZI_RELEASE_KEYSTORE_BASE64` | Base64-encoded contents of the release `.jks` / `.keystore` file |
| `HEZI_RELEASE_STORE_PASSWORD` | Keystore password |
| `HEZI_RELEASE_KEY_ALIAS` | Key alias |
| `HEZI_RELEASE_KEY_PASSWORD` | Key password |

Once all four secrets exist, pushes to `main` and manual workflow runs also build and upload the signed `HeziPlayer-release-signed` APK artifact. Pull-request builds do not access signing secrets. The debug APK and unit tests continue to run without signing configuration.

For a local release build, provide the same four values as Gradle properties or environment variables named `HEZI_RELEASE_STORE_FILE`, `HEZI_RELEASE_STORE_PASSWORD`, `HEZI_RELEASE_KEY_ALIAS`, and `HEZI_RELEASE_KEY_PASSWORD`, then run:

```bash
./gradlew :app:assembleRelease
```

## Roadmap

### P0 — TVBox runtime compatibility

- [x] Type=1 MacCMS-style JSON provider.
- [x] Bounded runtime request/response contract and fake-runtime tests.
- [ ] Evaluate JS engines against representative, legally usable TVBox scripts.
- [ ] Implement an isolated worker process, hard termination, and a narrow host-controlled network bridge.
- [ ] Add a disabled-by-default JS provider and compatibility/security fixture suite.
- [ ] Keep Spider/JAR disabled pending a separate threat model and security review.

### P0 — IPTV reliability

- [x] M3U/M3U8 and TXT import.
- [x] Xtream Codes playlist retrieval.
- [x] XMLTV parsing and programme display.
- [x] Conservative automatic EPG channel matching (unique normalized names only; explicit IDs take precedence).
- [ ] Manual EPG channel correction.
- [ ] Scheduled playlist/EPG refresh, retry/backoff, and refresh status.
- [ ] Full Xtream EPG support and real-provider compatibility tests.
- [ ] Real-source end-to-end playback and long-running stability tests.

### P0 — Playback resilience

- [x] Media3 direct-stream playback and WebView player surface.
- [x] Persist playback preferences and release native player resources on exit.
- [ ] Network interruption recovery and bounded retry/source fallback.
- [ ] Process recreation, source/episode switching edge cases, and device-specific subtitle/audio-track validation.

### P1 — Persistence, UI, and quality

- [ ] Generate and commit the Room schema baseline; add migration tests.
- [x] Expand Room DAO tests for TVBox sites, IPTV sources/EPG, and playback progress/history.
- [ ] Expand repository and DataStore failure-path tests.
- [ ] Complete Movies/Series real-data browsing workflows.
- [ ] Validate TV D-pad focus restoration, Back behavior, tablet two-pane layouts, and multi-window transitions.
- [ ] Add end-to-end import → browse → detail → playback regression coverage.
- [ ] Perform physical phone, tablet, and Android TV validation.

### P2 — Advanced capabilities

- Local files, SMB/WebDAV, picture-in-picture, and external player handoff.
- DLNA/UPnP, Google Cast, phone-as-remote, and cross-device handoff.
- Optional libmpv, profiles, parental controls, and multi-device sync.

A contract, placeholder, or open pull request does not mean a feature is complete. Real-source compatibility and physical-device validation are reported separately from code implementation.

## License and content policy

Licensed under the [Apache License 2.0](LICENSE).

Users are responsible for configuring media sources they are authorized to access. HeziPlayer does not bundle third-party channel lists or copyrighted media catalogs. The project does not attempt to bypass DRM, paywalls, or source access controls.
