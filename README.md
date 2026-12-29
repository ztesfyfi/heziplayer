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
- `playback` (planned): playback coordinator and player engines.
- `storage` (planned): local database for favorites, history, and progress.

See [Product Architecture](docs/PRODUCT_ARCHITECTURE.md).

## Build

The GitHub Actions workflow builds a debug APK with JDK 17 and Gradle 8.13.

```bash
gradle :app:assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Roadmap

1. Complete and validate the adaptive client framework on TV, phone, and tablet.
2. Connect TVBox configuration and site adapters to the domain repository.
3. Implement cross-site search, VOD details, play-source and episode selection.
4. Implement IPTV playlist imports, channel groups, and EPG as a separate source capability.
5. Integrate Media3 native playback and dedicated WebView page playback.
6. Persist watch progress, favorites, and history.

## Legal and privacy

Users are responsible for configuring media sources they are authorized to access. HeziPlayer does not bundle third-party channel lists or copyrighted media catalogs.
