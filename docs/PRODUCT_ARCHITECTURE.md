# HeziPlayer product architecture

## Product principle

CharmingReel is the reference for the client experience and interaction model.
TVBox remains the VOD source/configuration and parsing compatibility layer.

These are separate responsibilities:

- Presentation and interaction: HeziPlayer owns the adaptive TV, phone, and tablet experience.
- Content/source compatibility: TVBox adapters own source configuration, site categories, search, detail, episode lists, play-source selection, and play URL resolution.
- Playback: a shared playback coordinator consumes normalized playback requests. Media3 handles direct media streams; WebView handles user-configured web player pages. Neither engine knows which TVBox/IPTV provider produced the request.

## UI experience to establish first

- Home: featured title, continue watching, recently updated, and curated content rows.
- Browse: movie/series categories, sorting and filtering entry points.
- Search: one search entry with results from enabled TVBox sites.
- Detail: poster/backdrop, metadata, overview, source/line selection, episode selection.
- Player: playback surface and common controls, with TV remote and touch interaction.
- Library: favorites, watch history, and resume positions.
- Settings: TVBox source management, playback preferences, appearance, and data management.

## Adaptive interaction

- Android TV: left navigation rail, large focus targets, visible focus state, D-pad navigation, Back handling.
- Phone: bottom navigation, touch-first cards, portrait and landscape layouts.
- Tablet: navigation rail plus wider content columns; detail can use a two-pane layout.

All three form factors use the same destinations, view models, domain models, and repositories. Only presentation arrangement and input behavior adapt.

## IPTV and WebView boundary

IPTV is a separate content capability from TVBox VOD. The IPTV data layer imports user-provided M3U/M3U8, TXT, and Xtream Codes sources, normalizes channel groups, logos, EPG identifiers, and request headers into domain models. A user-provided web player page can be configured as a WEBVIEW source.

Playback selection:

- AUTO: prefer Media3 for direct media URLs; use WebView only when the source is explicitly a web page/player.
- MEDIA3: native playback for supported HLS, MPEG-TS, DASH, and other supported streams.
- WEBVIEW: render a configured HTML5/JavaScript player page in a dedicated WebView playback surface.

WebView must be hardened: enable JavaScript only for the dedicated playback surface when needed; disable file/content access and mixed content by default; validate schemes and user-configured origins; block unsafe external intents; keep navigation within allowed origins; handle cookies and permissions explicitly; never expose a JavaScript bridge to untrusted pages. WebView is not a DRM bypass and cannot guarantee every website/player will work. Direct M3U8 streams should use Media3 whenever possible.

## Unified media-source architecture

TVBox VOD, IPTV live TV, local files, and network storage are separate source adapters. They normalize into shared domain models and can appear in a unified home/search experience where the source supports those operations. Source-specific payloads must not leak into UI or shared domain code.

Planned source families:

- TVBox VOD: configuration, sites, categories, search, detail, episodes, and resolved playback.
- IPTV: user-provided M3U/M3U8, TXT, Xtream Codes, channel groups, logos, EPG mapping, and live playback.
- Local media: Android document picker / MediaStore access, local subtitles, and removable storage where permitted.
- Network media: SMB and WebDAV first-class adapters; generic HTTP(S) media URLs where appropriate.
- Web player pages: explicit user-configured web sources, kept distinct from direct media URLs.

Each source should have a stable source ID, enabled state, display name, refresh/error status, and source-specific settings. Import/export and backup must preserve user configuration without bundling third-party media lists.

## Playback experience requirements

The shared playback experience should define consistent controls while allowing engine-specific capabilities:

- Seek, seek preview where supported, configurable skip intervals, playback speed, and resume position.
- Previous/next episode, autoplay, episode list, and source/line switching.
- Subtitle selection, external subtitle loading, subtitle delay, and audio-track selection where supported.
- Aspect ratio / fit modes, orientation, brightness and volume gestures on touch devices.
- Buffering, loading, error, retry, and source-switch feedback.
- Playback failure recovery with bounded retries and optional fallback to another source/line.
- Picture-in-picture on supported phone/tablet devices; background audio only for applicable audio content.
- External player handoff as an optional user-controlled action.
- Diagnostics such as selected engine, stream type, resolution, decoder, and recent playback errors where the platform exposes them.

Media3 is the default for direct supported streams. WebView is selected for an explicitly configured web player page, not as a fallback for every failed media URL. Keep an extension point for libmpv, but do not add it until device compatibility and licensing/build implications are evaluated.

## IPTV and EPG requirements

The IPTV capability should include:

- Import and refresh of user-provided M3U/M3U8 and TXT playlists; Xtream Codes integration as a separate provider.
- Channel groups, channel search, favorites, custom ordering, hidden channels, and logo handling.
- XMLTV EPG import, scheduled refresh, timezone handling, channel-ID matching, current/next program, and program timeline.
- Per-source headers and supported authentication settings, with credentials protected in local storage.
- Channel health/status checks and clear distinction between unavailable source, network failure, and unsupported stream.
- Live channel playback through Media3 for direct streams; WebView only for actual web-player pages.

EPG data should not be assumed to exist for every playlist. Matching must allow manual correction when automatic channel-ID matching fails.

## WebView playback requirements and security

The dedicated WebView surface should handle HTML5 video, JavaScript-based players, page fullscreen, orientation, cookies, user agent, and explicitly configured request headers when technically supported. Navigation, Back handling, timeouts, renderer crashes, and page-load errors need defined behavior.

Security defaults:

- Allow only HTTP(S) navigation unless a narrowly scoped, explicit user action handles another scheme.
- Keep file/content access and mixed content disabled by default.
- Restrict navigation to configured origins; route external links to a safe external handler only after user confirmation.
- Grant camera, microphone, geolocation, downloads, and other web permissions only when essential and explicitly approved.
- Do not expose a JavaScript bridge to arbitrary or untrusted pages.
- Keep cookies and web storage scoped and provide a clear-data control.
- Never bypass DRM, paywalls, or access controls. WebView compatibility is best-effort and depends on the site's browser requirements and device support.

## Device, network, and resilience requirements

- Use window size classes and adaptive navigation/layout rather than a single fixed width threshold.
- Android TV: D-pad-first focus graph, visible focus, large targets, remote key handling, and predictable Back stack.
- Phone/tablet: touch gestures, portrait/landscape layouts, system bars, and picture-in-picture where supported.
- Handle Wi-Fi/mobile transitions, IPv4/IPv6, DNS failures, connection/read timeouts, weak networks, and interrupted streams.
- Recover gracefully from app process recreation and player-engine lifecycle changes.
- Respect battery, memory, thermal, and low-end TV box constraints; avoid unnecessary background polling.
- Detect device decoder/format capabilities instead of assuming codec support. Report unsupported formats clearly.
- Consider H.264/H.265/AV1, AAC/AC3/E-AC3, HLS, MPEG-TS, and DASH according to actual device/engine support; HDR and passthrough audio remain capability-dependent.

## Personal library, storage, and privacy

- Local-first Room storage for favorites, watch history, resume positions, IPTV groups/preferences, and EPG cache.
- DataStore for app and playback preferences.
- Backup/restore and import/export for source configuration and user data, with schema migrations.
- Optional profiles, PIN-protected restrictions, and parental controls can be added after the single-user baseline.
- Provide controls to clear history, cache, cookies, and source credentials.
- No account or hosted backend should be required for basic playback. Cross-device sync is optional and must be designed separately with explicit user consent.

## Casting and multi-device continuity

Treat casting as a separate capability, not as an automatic consequence of three-screen UI support:

- Evaluate DLNA/UPnP and Google Cast independently.
- Consider phone-as-remote and LAN device discovery.
- Define handoff/resume semantics for moving playback between devices.
- Do not assume WebView sessions, DRM streams, or authenticated pages can be cast; support depends on the receiver and source.

## Diagnostics and maintenance

- Playback and source diagnostics with privacy-conscious, user-shareable logs.
- Source refresh status, invalid-source detection, cache management, and configuration backup.
- App settings for default engine, AUTO/MEDIA3/WEBVIEW selection, playback controls, and privacy.
- Avoid collecting or uploading source URLs, cookies, credentials, or viewing history without explicit consent.

## TVBox boundary

TVBox-specific formats must stay in the data/tvbox package:

1. Parse/import TVBox configuration.
2. Create enabled site providers.
3. Load site categories and filters.
4. Search sites and normalize results.
5. Load VOD detail and play-source/episode lists.
6. Resolve episode play IDs into URL and request headers.

Do not place site-specific JSON fields in UI composables or domain models. The UI talks to MediaRepository; the TVBox implementation supplies that repository.

## Scope of the framework milestone

This milestone establishes navigation, responsive layout, screen states, reusable media components, domain contracts, and TVBox/IPTV adapter boundaries. It does not claim that source parsing or real playback is implemented.

## Delivery roadmap

### Phase 0 — Foundation (current)
- Establish app module boundaries, normalized domain contracts, adaptive navigation, and CI build.
- Replace fixed-width layout checks with window size classes.
- Validate Android TV D-pad/focus behavior and phone/tablet navigation.
- Add fake repositories and screen state handling before connecting live sources.

### Phase 1 — Core VOD and IPTV sources
- TVBox configuration import, source/site management, categories, search, detail, episodes, and play URL resolution.
- IPTV M3U/M3U8 and TXT import, groups, favorites, channel search, and source settings.
- Xtream Codes provider and XMLTV EPG after basic playlist flow is stable.
- Source validation, refresh status, and import/export.

### Phase 2 — Playback
- Media3 direct stream playback and unified controls.
- Playback history, resume, next episode, subtitle/audio selection, and retry/source switching.
- Dedicated hardened WebView player surface for configured web pages.
- Playback diagnostics and lifecycle recovery.

### Phase 3 — Personal library and network media
- Room/DataStore persistence, backup/restore, local files, SMB, and WebDAV.
- Tablet two-pane detail and refined TV player/focus behavior.
- Picture-in-picture and external player handoff where supported.

### Phase 4 — Advanced ecosystem
- DLNA/UPnP and Google Cast evaluation, phone-as-remote, and cross-device handoff.
- Optional libmpv engine after compatibility and maintenance evaluation.
- Optional profiles, parental controls, and multi-device sync.

Features are not considered complete merely because a contract or placeholder screen exists; each phase requires implementation and device-level validation.
