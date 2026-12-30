# Data layer implementation status

This document distinguishes implemented data infrastructure from planned product flows. A repository contract or parser is not considered a complete user-facing feature until it is connected to UI and validated with a real source.

## Local persistence

Room database: `hezi-player.db`, schema version 1.

| Table | Purpose | Key |
|---|---|---|
| `favorites` | Saved media and source identity | `stableId` |
| `watch_progress` | Resume position and watch history | `stableId` |
| `tvbox_sites` | Imported TVBox site definitions and enable/order state | `id` |

Domain-facing access is through `LocalMediaStore`; UI/domain code does not depend on Room entities or DAOs. Room schema export is configured at `app/schemas`. The export directory is tracked, but the generated version-1 JSON baseline still needs to be produced by KSP and committed. Destructive migration fallback is intentionally not enabled; see [Room migration policy](ROOM_MIGRATIONS.md).

DataStore preferences are separate from the database and include default playback engine, playback speed, preferred quality, subtitle enabled/scale, resume behavior, and autoplay-next behavior.

## Dependency injection

Koin starts from `HeziPlayerApplication`. The application module provides:

- Room database and `LocalMediaStore`
- DataStore-backed `PlayerPreferencesRepository`
- `AppErrorReporter`
- TVBox config parser and config repository
- TVBox provider factory and production `MediaRepository`

The fake repository remains available for previews and UI development; production DI binds the TVBox-backed repository.

## TVBox JSON API support

Implemented in `data/tvbox`:

- Parse a TVBox JSON object containing a `sites` array.
- Validate site name, HTTP(S) API URL, and provider type before saving.
- Import from JSON text or a remote HTTP(S) configuration URL.
- Export stored supported sites as a JSON configuration backup.
- Enable/disable and remove saved sites.
- Create providers for enabled `type=1` MacCMS-style JSON API sites.
- Load categories, category content pages, search results, VOD detail, play sources, and episodes.
- Aggregate search across enabled providers and isolate per-site failures.
- Normalize results to provider-neutral domain models; deduplicate search results by normalized title and year.

### Current compatibility boundary

This is a first JSON API adapter, not full TVBox compatibility. It does not yet execute TVBox JS, Spider JAR, custom scripts, or arbitrary site-specific parsers. A play ID is accepted only when it is already an HTTP(S) media URL. Non-direct parse identifiers return an explicit unsupported-parser error; the app must not treat those identifiers as playable URLs.

The Settings screen now connects the file picker, URL input, site enable/disable/delete, and JSON export/share flow. Automatic refresh scheduling and a dedicated restore workflow remain future work.

## Error reporting

`AppErrorReporter` exposes a buffered event stream with NETWORK, SOURCE_CONFIG, PARSING, STORAGE, PLAYBACK, and UNKNOWN categories. TVBox network and JSON parsing failures are classified and reported. The app shell collects the event stream and displays messages through a global Material 3 Snackbar host. Library observation/removal and playback-preference persistence failures are classified as STORAGE errors; coroutine cancellation is rethrown rather than converted into an application error.

## Not implemented yet

- Movies/Series browse destinations are still scaffolding; Home, Search and Detail use the TVBox-backed repository.
- Library uses Room favorites and continue-watching data.
- Settings connects playback preference controls to DataStore; DataStore read I/O failures fall back to defaults, while write failures are reported.
- Media3 engine, dedicated WebView playback surface, and playback coordinator implementation are pending.
- IPTV playlist parsing, Xtream Codes, XMLTV EPG, and live channel UI are pending.
- Poster image loading/caching is not implemented; cards still use text/placeholder artwork.
- No real-source end-to-end or physical-device validation is claimed by this data-layer milestone.
