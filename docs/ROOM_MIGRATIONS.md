# Room schema and migration policy

- The database currently starts at schema version 1.
- KSP exports Room schema JSON to `app/schemas`; generated schema files must be committed when the baseline is generated and whenever the schema changes.
- Do not enable destructive migration fallback: favorites, watch progress and imported source configuration are user data.
- Before changing entities or queries in a future release, increment the database version, add an explicit `Migration(oldVersion, newVersion)`, and test the migration against the exported old schema.
- Version 1 has no prior released database schema to migrate from. The first migration becomes mandatory when version 2 is introduced.

The `.gitkeep` file only preserves the export directory; it is not a substitute for the generated versioned schema JSON. The generated baseline still needs to be captured from a successful KSP build and committed.
