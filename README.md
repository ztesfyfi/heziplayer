# HeziPlayer

An adaptive Android media client for Android TV, phones, and tablets.

## Product direction

**CharmingReel is the reference for the interface and interaction experience. TVBox remains the VOD source and parsing layer.**

HeziPlayer owns the client experience:

- Adaptive home, browse, search, detail, library, and settings screens.
- TV remote / D-pad navigation and focus states.
- Touch-first phone navigation.
- Expanded tablet layouts.
- Shared favorites, history, and playback progress experience.

TVBox owns source compatibility and content resolution:

- TVBox configuration import and site management.
- Site categories, filters, and search.
- VOD detail and metadata.
- Play sources, episode lists, and play URL resolution.
- Site-specific parsing stays inside the TVBox data adapter, not in UI code.

IPTV is a separate capability and will support user-provided M3U/M3U8, TXT, and Xtream Codes sources, plus explicitly configured web player pages. Media3 is the preferred engine for direct streams; a dedicated hardened WebView surface handles HTML5/JavaScript player pages.

## Current framework milestone

- Kotlin + Jetpack Compose.
- Android TV launcher entry and optional Leanback support.
- Material3 Window Size Class-based Compact / Medium / Expanded navigation decisions.
- Compact phone bottom navigation; Medium/Expanded navigation rail; Android TV rail override.
- TV/tablet two-pane Detail scaffold for Expanded windows.
- Visible focus border and focus scaling for navigation and showcase cards.
- Current destinations: Home, Movies, Series, Search, Library, and Settings. IPTV Live TV is reserved as a separate first-level destination in the product architecture and will be added after VOD playback stabilizes.
- Shared media domain models and repository contract.
- Shared Loading / Empty / Error / Content state contract.
- Room persistence for favorites, watch progress and TVBox site configurations; DataStore playback preferences.
- Koin dependency injection and user-managed TVBox JSON configuration import/export.
- TVBox provider contract for future parser integration.
- Normalized IPTV channel/group/EPG models and source contract.
- Unified playback request contract for native streams and WebView pages.
- GitHub Actions debug APK build workflow.

The Home, Search, Detail, Library and Settings screens are connected to the real TVBox repository, Room store and DataStore preferences. Navigation components and theme color tokens have begun moving out of MainActivity. The first provider supports type=1 MacCMS-style JSON APIs and direct HTTP(S) play URLs only. TVBox JS/Spider/custom parser compatibility, Media3/WebView playback, IPTV parsing and its first-level navigation destination, poster loading, full Navigation Compose back stack and physical-device validation remain incomplete. Global error events are now shown through an app-wide Snackbar; Library and playback-preference storage failures are reported instead of silently escaping. Physical phone/tablet/Android TV validation remains outstanding. See [Data Layer Status](docs/DATA_LAYER.md). Placeholder cards are UI scaffolding, not bundled content.

## Architecture

- `ui`: adaptive presentation and navigation.
- `domain`: normalized media models and repository contracts.
- `data/tvbox`: TVBox configuration/site/parser adapters.
- `data/iptv`: IPTV playlist/provider adapters and EPG integration.
- `data/local` and `data/network` (planned): local media, SMB, and WebDAV adapters.
- `playback` (planned): unified coordinator with Media3, dedicated WebView, and optional future engines.
- `storage` (planned): Room/DataStore for favorites, history, progress, source settings, and EPG cache.

See [Product Architecture](docs/PRODUCT_ARCHITECTURE.md).

## Build

The GitHub Actions workflow validates the Gradle Wrapper, runs JVM unit tests and builds a debug APK with JDK 17 and Gradle 8.13.

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Product roadmap and priorities

### P0 — Adaptive framework (highest priority)
- Replace fixed-width checks with window size classes and adaptive navigation.
- Validate phone touch navigation, tablet wide/two-pane layouts, and Android TV D-pad/focus/Back behavior on real devices.
- Standardize Loading / Empty / Error / Content states for all main destinations.
- Add FakeMediaRepository and shared screen state handling.
- Keep ViewModels and domain contracts shared across phone, tablet, and TV.
- Make Detail extensible and Settings ready for real configuration.
- Add poster loading, caching, and placeholders as image data is connected.

### P0 — TVBox configuration and first working site
- [x] Implement JSON config parser and repository APIs for JSON text and remote HTTP(S) URL import.
- [x] Persist supported site definitions and enable/disable state in Room; export supported site definitions as JSON.
- [x] Add a type=1 MacCMS-style JSON API provider for categories, category content, search, detail, sources, and episodes.
- [x] Connect file picker, URL import, site management, backup/export UI.
- [ ] Validate one real user-provided site end-to-end and expand parser compatibility only where required.
- Keep provider-specific parsing and fields inside `data/tvbox`.

### P0 — Search, detail, sources, and episodes
- Aggregate enabled-site search with partial-failure handling and initial title/year deduplication.
- Complete detail metadata, source switching, episode selection, and clear URL-resolution errors.
- Adapt detail/episode layouts for phone, tablet, and TV.

### P0 — Media3 playback and persistence
- Keep playback independent of TVBox; consume normalized URL, headers, and subtitles only.
- Implement Media3 direct-stream playback, retry, and alternate-line fallback.
- Persist resume position, favorites, and history using stable source/provider + content identity.

### P1 — IPTV live TV (first-level product destination)
- Keep IPTV architecturally independent from TVBox VOD and reserve a dedicated first-level navigation destination.
- Implement the IPTV destination after the VOD Media3 playback flow is stable: M3U/M3U8 and TXT first, then Xtream Codes and XMLTV EPG.

### P2 — Advanced capabilities
- Local files, SMB/WebDAV, picture-in-picture, external player handoff.
- DLNA/UPnP, Google Cast, phone-as-remote, and cross-device handoff.
- Optional libmpv, profiles, parental controls, and multi-device sync.

A contract or placeholder screen does not mean a feature is implemented. Each priority requires working integration and device-level validation. Do not claim physical-device validation until it has actually been performed.

## Legal and privacy

HeziPlayer is licensed under the [Apache License 2.0](LICENSE). See the license text for permissions, conditions, and limitations.

Users are responsible for configuring media sources they are authorized to access. HeziPlayer does not bundle third-party channel lists or copyrighted media catalogs.
