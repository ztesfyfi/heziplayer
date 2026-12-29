# HeziPlayer

HeziPlayer is an Android media player designed for Android TV, phones, and tablets.

## Product direction

One app with adaptive interfaces and a shared playback/data layer:

- **Video on demand:** TVBox-style JSON configuration and compatible site adapters.
- **Live TV:** M3U, M3U8, TXT channel lists, and Xtream Codes (XC) account support.
- **Playback:** Media3 as the primary playback engine, with libmpv planned as an advanced engine.
- **Personal library:** favorites, playback history, continue watching, and local media.
- **EPG:** electronic program guide and channel matching.
- **Adaptive UX:** remote-control navigation on TV, touch-first navigation on phones, and expanded layouts on tablets.

## Current status

The repository contains the initial Android/Compose application scaffold:

- Kotlin + Jetpack Compose
- Android TV launcher entry and optional Leanback support
- Responsive navigation for compact and wide screens
- Initial Home, Movies, Live, Favorites, and Settings sections
- GitHub Actions debug APK build workflow

The current screens are a foundation only. Source parsing, playback, persistence, EPG, and production signing are not implemented yet.

## Build

The GitHub Actions workflow builds a debug APK with JDK 17 and Gradle 8.13.

For a local build with Gradle 8.13 installed:

```bash
gradle :app:assembleDebug
```

APK output:

```
app/build/outputs/apk/debug/app-debug.apk
```

## Compatibility roadmap

1. Validate the adaptive app shell on Android TV, phone, and tablet.
2. Implement IPTV playlist parsing and live playback.
3. Implement TVBox configuration parsing and VOD adapters.
4. Integrate and validate Media3 playback.
5. Add EPG, favorites, history, and resume playback.
6. Add the optional libmpv engine and local/network media support.

## Legal and privacy

Users are responsible for the legality and authorization of media sources they configure. HeziPlayer does not bundle third-party channel lists or copyrighted media catalogs.
