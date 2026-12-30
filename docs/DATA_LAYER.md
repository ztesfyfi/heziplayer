# Data layer implementation status

Last reviewed against the `main` source tree: 2026-12-30.

This document separates code that exists from complete user-facing workflows and device validation. A parser, repository, or screen is not considered production-ready solely because its source file exists.

## Local persistence

Room database: `hezi-player.db`, schema version 4. Migrations 1→2, 2→3 and 3→4 are registered; the v1→v4 Robolectric migration regression test verifies legacy favorites, watch progress, TVBox sites, IPTV sources, v3 EPG fields, and creation of subscription/snapshot storage. CI exports the generated v4 Room schema artifact; committing the generated JSON into `app/schemas` remains a tracked follow-up.

| Table | Purpose |
|---|---|
| `favorites` | Saved media and source identity |
| `watch_progress` | Resume position and watch history |
| `tvbox_sites` | Imported TVBox site definitions, enable/order state, and nullable subscription ownership |
| `iptv_sources` | IPTV source definitions and source metadata |
| `config_subscriptions` | MediaHub publish-token URL, enabled state, ETag/Last-Modified and refresh metadata |
| `config_snapshots` | Immutable JSON payload, SHA-256, validators and source count per subscription |

Domain-facing access is through `LocalMediaStore`; UI/domain code does not depend on Room entities or DAOs. Room schema export is configured at `app/schemas`. The generated version-4 JSON is produced by KSP and uploaded as a CI artifact. The repository schema file still needs to be committed; do not hand-author historical schema JSON. Destructive migration fallback is not enabled; see [Room migration policy](ROOM_MIGRATIONS.md).

DataStore preferences are implemented through `PlayerPreferencesRepository` and include default playback engine, playback speed, preferred quality, subtitle enabled/scale, resume behavior, autoplay-next behavior, and WebView player URL template.

## Dependency injection and error reporting

Koin starts from `HeziPlayerApplication`. Production DI provides Room/`LocalMediaStore`, DataStore preferences, `AppErrorReporter`, TVBox config/provider components, IPTV source components, the shared `NetworkClient`, and the production TVBox-backed media repository. `FakeMediaRepository` remains in the source tree for previews/development; it is not the production `MediaRepository` binding.

`AppErrorReporter` exposes NETWORK, SOURCE_CONFIG, PARSING, STORAGE, PLAYBACK, and UNKNOWN categories. The app shell collects its event stream and displays messages through a Material 3 Snackbar host. Several TVBox, IPTV, storage, and preference paths report classified errors. Coverage is not yet proven complete across every screen and operation. Coroutine cancellation must be rethrown rather than reported as an ordinary application failure.

## TVBox source support

Implemented in `data/tvbox`:

- Parse TVBox JSON configuration containing a `sites` array.
- Validate site name, HTTP(S) API URL, and provider type.
- Import JSON configuration from text or a remote HTTP(S) URL; preflight requires at least one runnable type=1 site, manual imports append without deleting or overwriting existing sites, and users can enable/disable, remove, and export saved sites.
- Recognize and preserve metadata for MacCMS JSON, JavaScript, Spider/JAR, and unsupported site types.
- Create executable providers only for enabled type=1 MacCMS-style JSON API sites.
- Load categories, category pages, search results, VOD details, play sources, and episodes for supported JSON providers.
- Aggregate search across enabled providers, isolate individual site failures, normalize results to provider-neutral models, and deduplicate by normalized title/year.
- Harden TVBox HTTP response handling and use the shared OkHttp-based `NetworkClient`.

### TVBox compatibility boundary

This is not full TVBox compatibility. JavaScript and Spider/JAR metadata recognition does not mean those runtimes execute. No remote JS or JAR execution is enabled. A play ID is accepted only when it is already a direct HTTP(S) media URL; non-direct parser identifiers return an explicit unsupported-parser error. The Settings screen connects source import, URL input, enable/disable/delete, and JSON export/share. MediaHub token subscriptions, per-subscription ownership, ETag/304 conditional refresh, atomic snapshot persistence, failure-safe replacement, Settings subscription management, and startup local-snapshot-first refresh are implemented. Automatic scheduled source refresh and retry/backoff remain future work.

## IPTV and EPG

Implemented components include:

- M3U/M3U8 and TXT playlist parsing.
- Xtream Codes source integration in the IPTV repository.
- Room-backed IPTV source persistence and source management.
- XMLTV EPG parsing and programme persistence/mapping.
- A first-level IPTV destination and live-channel UI.
- IPTV selection/playback failure handling and source-deletion race protection.
- Import size limits and off-main-thread/network handling improvements.

The following remain incomplete or require broader validation:

- Scheduled/automatic playlist and EPG refresh with retry/backoff and clear last-refresh status.
- Robust automatic EPG channel matching across inconsistent IDs, with manual correction.
- Full Xtream EPG retrieval and mapping across real provider variations.
- Large playlist performance and malformed-feed regression coverage.
- Real-source end-to-end playback and long-running channel stability tests.

## Playback

Implemented components in the current source tree:

- Media3-backed playback coordinator for direct media playback.
- Dedicated WebView playback screen for explicitly configured web player pages.
- Playback preference persistence through DataStore.
- Shared playback/domain request types so source-specific payloads need not leak into the player.
- Native player resource-release handling when leaving the player screen.

Do not interpret these components as complete playback parity. Further work remains for bounded retry/fallback behavior, network interruption recovery, process recreation, source/episode switching edge cases, subtitle/audio-track device coverage, and real stream compatibility testing. WebView is best-effort and is not a DRM or paywall bypass.

## UI and navigation

Navigation Compose is integrated with top-level destinations and detail/player routes. Adaptive layout policy exists for compact/medium/expanded windows and TV mode. IPTV has a dedicated first-level destination.

Movies/Series browsing remains partly scaffolded; not every destination is backed by a complete real-data workflow. TV D-pad focus behavior, focus restoration, Back-stack behavior on physical remotes, tablet two-pane detail, resizable/multi-window transitions, and phone/tablet/TV layout behavior still need device-level validation.

## Images

Coil integration and real poster loading are not yet confirmed in the current source tree. Poster/backdrop cards still require a complete image-loading, caching, placeholder, and failure-state implementation.

## Tests and validation

The current test tree includes unit tests for TVBox JSON response/config parsing, search deduplication, category classification, IPTV playlist parsing, Xtream/EPG repository behavior, XMLTV parsing, Room favorites, media IDs, WebView URL templates, and adaptive layout policy.

Remaining gaps include:

- Room migration/schema export verification and broader DAO/repository tests.
- DataStore persistence and error-path tests.
- End-to-end source import → browse → detail → play workflows.
- More TVBox site response fixtures and malformed/oversized input cases.
- IPTV refresh, EPG matching, and real-stream regression suites.
- Automated UI/navigation tests and physical phone, tablet, and Android TV/remote validation.

Home currently loads enabled providers serially; bounded concurrency and per-site timeout remain outstanding. Home first renders from the locally persisted provider/site configuration, then refreshes enabled MediaHub subscriptions and reloads sections only after a successful update. No real-source end-to-end or physical-device validation is claimed by this document.
