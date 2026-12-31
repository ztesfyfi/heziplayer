# Room schema and migration policy

The current database schema is version 5.

## Migration history

- Version 1: favorites, watch progress, and TVBox sites.
- Version 2: adds the `iptv_sources` table and its `sortOrder` index.
- Version 3: adds nullable `epgContent` and `epgUpdatedAtEpochMs` columns to `iptv_sources`.
- Version 4: adds TVBox site subscription ownership plus `config_subscriptions` and `config_snapshots`.
- Version 5: adds the non-null `contentEncrypted` marker to `iptv_sources`. Existing v4 playlist and EPG payloads remain plaintext during schema migration and are encrypted lazily on first repository access using Android Keystore AES-GCM. New imports and EPG updates are encrypted before persistence. Ciphertext is authenticated with source ID and payload-field AAD.

Destructive migration fallback must remain disabled because these tables contain user data.

## IPTV encryption behavior

- Room stores playlist and XMLTV payloads as AES-GCM ciphertext when `contentEncrypted = 1`.
- The Android Keystore key is created only for encryption. Decryption never silently creates a replacement key.
- If the key is missing, invalidated, or ciphertext authentication fails, repository reads fail closed. The database payload is not cleared or overwritten.
- V4 plaintext rows are converted atomically (playlist, EPG, and marker in one SQL update) on first read.
- The source ID and payload field are authenticated as additional data, preventing ciphertext from being moved between sources or between playlist and EPG columns.

## Required validation

- Keep exported Room schema JSON for every released database version under `app/schemas`.
- Run migration tests from each supported historical version to the current version.
- Verify version-1 favorites, watch progress, and TVBox sites survive the 1-to-5 upgrade. IPTV sources were introduced in version 2; separately verify a real v4 IPTV row survives the 4-to-5 migration unchanged and is marked for lazy encryption.
- Verify repository tests cover encryption of new imports, EPG writes, lazy migration of old rows, and authenticated decryption failure.
- Do not change entities or queries without incrementing the database version, adding an explicit migration, and testing it against the previous exported schema.
- Do not hand-author exported schema JSON. Generate it with the project's pinned Gradle/KSP toolchain and commit the generated files.

Version 4 schema JSON is committed. The version 5 schema must be taken from the successful CI-generated artifact and committed without manual editing.
