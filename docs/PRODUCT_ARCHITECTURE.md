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
