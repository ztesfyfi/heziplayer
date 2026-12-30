# Room schema and migration policy

The current database schema is version 3.

## Migration history

- Version 1: favorites, watch progress, and TVBox sites.
- Version 2: adds the `iptv_sources` table and its `sortOrder` index.
- Version 3: adds nullable `epgContent` and `epgUpdatedAtEpochMs` columns to `iptv_sources`.
- The application registers both `MIGRATION_1_2` and `MIGRATION_2_3`; destructive migration fallback must remain disabled because these tables contain user data.

## Required validation

- Keep exported Room schema JSON for every released database version under `app/schemas`.
- Run migration tests from each supported historical version to the current version.
- Verify version-1 favorites, watch progress, and TVBox sites survive the 1-to-3 upgrade. IPTV sources were introduced in version 2, so the v1 fixture cannot contain legacy IPTV rows; verify the migrated table accepts a playlist and that the v3 EPG columns are readable and writable.
- Do not change entities or queries without incrementing the database version, adding an explicit migration, and testing it against the previous exported schema.
- Do not hand-author exported schema JSON. Generate it with the project's pinned Gradle/KSP toolchain and commit the generated files.

The initial version-1 schema was not committed when Room was first introduced. The migration test creates the exact version-1 tables and sample data using SQLite, then opens the database through Room to validate the 1-to-2-to-3 migration chain. Exported schema history remains a separate release-engineering task until generated schema JSON is committed.
