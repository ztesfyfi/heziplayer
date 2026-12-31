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
- Movies / Series: TVBox VOD categories, sorting and filtering entry points.
- IPTV Live TV: a separate first-level destination for user-provided live channel sources, groups, favorites, and EPG.
- Search: one search entry with results from enabled TVBox sites.
- Detail: poster/backdrop, metadata, overview, source/line selection, episode selection.
- Player: playback surface and common controls, with TV remote and touch interaction.
- Library: favorites, watch history, and resume positions.
- Settings: TVBox source management, playback preferences, appearance, and data management.

## Adaptive interaction

- Android TV: left navigation rail, large focus targets, visible focus state, D-pad navigation, Back handling.
- Phone: bottom navigation, touch-first cards, portrait and landscape layouts.
- Tablet: navigation rail plus wider content columns; detail can use a two-pane layout.

All three form factors use the same destinations, view models, domain models, and repositories. Only presentation arrangement and input behavior adapt. IPTV is a first-level product destination alongside VOD browsing, Search, Library, and Settings; it must not be buried inside TVBox or Settings.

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
- Per-source headers and supported authentication settings, with credentials protected using Android Keystore AES-GCM encryption at rest. Legacy plaintext playlist and EPG payloads are encrypted lazily on first read; if the Keystore key is unavailable, reads fail closed without deleting or overwriting the stored ciphertext.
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

## Delivery roadmap and priority

The order below is intentional: IPTV is a first-level destination in the product information architecture, but its parser and live playback implementation follow the stable VOD playback foundation. Do not connect real providers before the adaptive UI and screen-state contracts are stable.

### Priority 1 — Adaptive framework (P0, highest)
- Replace fixed-width and ad-hoc TV/tablet checks with Android window size classes and adaptive navigation.
- Validate phone Bottom Navigation and touch-first cards, tablet Navigation Rail / wider layouts / two-pane detail potential, and Android TV left rail / large focus targets / D-pad operation.
- Define visible focus states, focus restoration in scrolling rows, and predictable Back behavior.
- Make Detail extensible: backdrop/poster, metadata, overview, source selection, and episode-list regions.
- Establish shared Loading / Empty / Error / Content screen states for Home, Movies, Series, Search, Library, and Settings.
- Add a FakeMediaRepository so UI and real-device interaction can be validated before live source integration.
- Keep ViewModels and domain/repository contracts shared across form factors; adapt only presentation and input behavior.
- Make Settings structure ready for real source, appearance, and playback preferences rather than leaving all entries inert.
- Add image loading/cache/placeholder behavior when poster data is introduced.
- Device validation is required. Emulator coverage is useful but is not a substitute for actual Android TV remote and target phone/tablet checks.

### Priority 2 — TVBox configuration and first site (P0)
- Keep all TVBox JSON, JS, Spider, request and site-specific parsing inside data/tvbox.
- Keep domain models provider-neutral: MediaItem, MediaCategory, MediaDetail, PlaySource, Episode, and normalized PlaybackUrl.
- Import configuration from local files and URLs; validate before saving.
- Implement source/site enable/disable management in Settings.
- Load and normalize categories from one simple supported site.
- Prove the end-to-end path from configuration import to site categories and content list before expanding provider compatibility.
- Never expose TVBox-specific fields in UI or domain models.

### Priority 3 — Search, detail, sources, and episodes (P0)
- Aggregate search across enabled sites with bounded concurrency, per-site failure isolation, and useful partial results.
- Start deduplication with normalized title + year, keeping provider identity and source provenance.
- Complete detail presentation: poster/backdrop, metadata, overview, play-source switching, and episode selection.
- Adapt episode selection to phone lists, tablet two-pane layout, and TV large focusable horizontal/list controls.
- Show clear playback URL resolution errors and provide a direct source/line switching path.

### Priority 4 — Native playback and persistence (P0)
- Keep the player independent of TVBox and IPTV: it receives only normalized URL, headers, and optional subtitle tracks.
- Implement Media3 first for supported direct streams, with bounded retry and alternate-line fallback.
- Persist progress, favorites, and history using a stable MediaId composed from provider/source identity plus content identity; do not use a title alone as a primary key.
- Add resume, next episode, and playback lifecycle recovery.

### Priority 5 — IPTV live TV (P1 after VOD playback)
- Add IPTV as a dedicated first-level destination, independent of TVBox VOD.
- Implement M3U/M3U8 and TXT import first, then Xtream Codes and XMLTV EPG.
- Support channel groups, search, favorites, logos, and live playback through Media3 for direct streams.
- Keep IPTV/EPG as an independent feature area, not coupled to VOD browsing and playback.

### Later capabilities (P2)
- Local files, SMB/WebDAV, picture-in-picture, external player handoff.
- DLNA/UPnP, Google Cast, phone-as-remote, and cross-device handoff.
- Optional libmpv, profiles, parental controls, and multi-device sync.

A contract or placeholder screen does not mean a feature is implemented. Each priority requires working integration and device-level validation. Do not claim physical-device validation until it has actually been performed.

