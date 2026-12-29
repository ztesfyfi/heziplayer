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
- Responsive navigation rail / phone bottom navigation.
- Home, Movies, Series, Search, Library, and Settings destinations.
- Detail-page interaction scaffold.
- Shared media domain models and repository contract.
- TVBox provider contract for future parser integration.
- Normalized IPTV channel/group/EPG models and source contract.
- Unified playback request contract for native streams and WebView pages.
- GitHub Actions debug APK build workflow.

The screens currently establish layout and navigation. TVBox parsing, real content loading, database persistence, and real playback are not yet implemented. Placeholder cards are UI scaffolding, not bundled content.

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

The GitHub Actions workflow builds a debug APK with JDK 17 and Gradle 8.13.

```bash
gradle :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Product roadmap

### Phase 0 — Foundation
- Adaptive TV/phone/tablet layouts, D-pad focus and navigation.
- Normalized domain contracts, fake repositories, screen states, and CI validation.

### Phase 1 — VOD and IPTV sources
- TVBox configuration/site management, categories, search, detail, episodes, and play URL resolution.
- IPTV M3U/M3U8 and TXT import, channel groups, favorites, search, and source management.
- Xtream Codes and XMLTV EPG integration after the basic playlist flow.

### Phase 2 — Playback
- Media3 native stream playback and unified controls.
- Resume, episode autoplay, subtitles/audio tracks, retries, and source switching.
- Dedicated hardened WebView playback for explicitly configured web player pages.
- Playback diagnostics and lifecycle recovery.

### Phase 3 — Library and network media
- Room/DataStore persistence, backup/restore, local files, SMB, and WebDAV.
- Picture-in-picture and external player handoff where supported.

### Phase 4 — Advanced capabilities
- DLNA/UPnP, Google Cast evaluation, phone-as-remote, and cross-device handoff.
- Optional libmpv engine, profiles, parental controls, and multi-device sync.

A contract or placeholder screen does not mean a feature is implemented. Each phase requires working integration and device-level validation.

## Legal and privacy

Users are responsible for configuring media sources they are authorized to access. HeziPlayer does not bundle third-party channel lists or copyrighted media catalogs.
