# Production readiness and deployment plan

## Audit result

Target repository: `SilentBotOnline/Silent-Browser` (public). Default branch: `main`. Snapshot audited: `ec5c876f138e3c8d26c4fcfbbf5db5e03e336373`.

The source tree is incomplete for a release or deployment:

- No `gradlew` or `gradle/wrapper/gradle-wrapper.jar` is committed.
- No `app/src/main/AndroidManifest.xml`, Android source set, or meaningful Android test source is present.
- `Desktop/package.json` exists, but `Desktop/src/main/main.ts`, preload, renderer and shared source files do not.
- The repository has no `public/` PHP website/API/database schema, no release download center, and no Hostinger deployment package.
- The tracked `app/build/outputs/bundle/release/app-release.aab` is 52 bytes; it is not a usable Android release bundle.
- The old `windows-installers.yml` wrote placeholder text payloads when application binaries were missing, then uploaded and published those files as installers.
- The old `production-release.yml` triggered on every push to `main`, expected a root npm web project that is absent, used lower-case `desktop/` instead of `Desktop/`, conditionally decoded an Android key, and could publish an unsigned/debug-signed artifact.
- The old Android workflow used signing secret names and a keystore path that did not match the Android Gradle configuration; the Gradle release variant explicitly fell back to the debug key when release signing was not configured.

The hardening changes on this branch remove placeholder installers, disable push-to-main public release behavior, remove the debug signing fallback, and create manual validation/candidate workflows. They do not restore missing application or website source.

## CI and release gates

1. Restore the complete authoritative Android and desktop source trees, a checked-in Gradle wrapper, icons/resources, licenses, tests, and release metadata. Verify every restored file for real credentials before it is added to this public repository.
2. Run Android unit tests and build the debug package. Run desktop typechecks and production builds for x86, x64, and ARM64. Cross-build success is not a native-device smoke test.
3. Run the Android signed candidate workflow only after the `android-signing` environment and protected signing secrets are configured. Verify APK with `apksigner`, AAB with `jarsigner`, and checksums from the final artifacts.
4. Add a Windows signing workflow using a protected code-signing PFX and password; verify every installer with Authenticode and trusted timestamping. Current candidate artifacts are not signed.
5. Review dependency and license audits; produce provenance for immutable release assets. Do not claim provenance or signatures unless independently verified.
6. Restore and review the PHP site/API from the authoritative source. Validate API contract and all download links in staging before building a website release.
7. Set up a separate Hostinger staging website and database. Back up files and database, restore-test the backup in isolation, check PHP version/extensions, document root, SSH access, symlink support, and health endpoints.
8. Deploy through a protected GitHub environment with SSH-key authentication, pinned `known_hosts`, a versioned release directory, backup, atomic cutover where supported, health checks, and tested rollback. Do not use the old password-based `rsync --delete` script.
9. Publish a production release only after all architecture, signing, provenance, staging, API, backup/restore, and rollback checks pass and a protected environment approval is recorded.

## GitHub environment and secret names

Configure names/scopes only through GitHub repository settings. Never commit or print values.

### Android signing

Create a protected `android-signing` environment with required reviewers and these secrets:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

The Gradle configuration must use these secrets only in the release job. Never use the debug signing key for a release build. Preserve the existing upload key if the app is already distributed; replacing it can prevent upgrades for existing users.

### Windows signing

For the future signed Windows release workflow, configure protected environment secrets:

- `WINDOWS_SIGN_CERTIFICATE_PFX_BASE64`
- `WINDOWS_SIGN_CERTIFICATE_PASSWORD`

The current Windows matrix workflow deliberately produces unsigned validation artifacts and receives no signing secret.

### Hostinger deployment

After the website source and Hostinger deployment method are verified, configure a protected `production` environment with:

- `DEPLOY_HOST`
- `DEPLOY_PORT`
- `DEPLOY_USER`
- `DEPLOY_SSH_KEY`
- `DEPLOY_KNOWN_HOSTS`
- `DEPLOY_BASE_DIR`
- `SITE_HEALTH_URL`

Use separate staging and production credentials. Pin the SSH host key; do not use `StrictHostKeyChecking=accept-new`. Do not run a destructive mirror against the active web root. Confirm the exact website/document root, backup support, and symlink/atomic-swap behavior first.

### PHP runtime configuration

The PHP portal source is missing from this repository snapshot. Once restored, inspect the API's actual environment-variable names and document them in an example file. Keep actual `.env` files outside the document root and Git. Database credentials, SMTP credentials, API tokens, private keys, and user data must never appear in source, logs, artifacts, or chat.

## Database preservation

No MySQL schema/API source is present in this repository snapshot, and no production database has been inspected from this repository. Do not create tables from guesswork or execute an uploaded `db.sql` against production.

After the authoritative PHP/API source is restored:

1. Read the live schema with read-only queries and compare each API query with the live columns, keys, and constraints.
2. Back up the database and verify restore into an isolated staging database.
3. Write versioned, forward-only migrations; review all statements for destructive or mutating seed/upsert behavior.
4. Test upgrades and rollback on a disposable database.
5. Obtain separate production authorization before any production migration. Keep website rollback separate from database rollback.

## Requested workspace profiles

The four requested desktop workspaces are product requirements, not features implemented in this repository snapshot:

- Work: dedicated persistent session and explicit enterprise credential protection.
- Personal: isolated persistent session and encrypted favorites.
- Stealth (Amnesic): non-persistent session, no sync/export, verified clearing of cookies/cache/storage/download state at close.
- Research: dedicated multi-tab session with parallel search comparison and its own privacy settings.

Implement each profile's UI, session partition, persistent-store boundary, sync authorization, and tests together. A profile label alone is not isolation. Stealth must not share persistent history, credentials, downloads, crash/session restore data, or cloud sync. Verify normal close, crash/restart, download handling, and storage cleanup on every supported platform before claiming RAM-only behavior.

## Current production blockers

- Application source files required by the build workflows are missing from the target repository.
- There is no PHP website/API/schema or server deployment bundle in this repository.
- Android and Windows signing credentials are not configured by this workflow branch; no actual values are stored here.
- No signed artifacts or verified provenance have been produced.
- Native ARM64 app smoke testing remains required.
- Hostinger web-hosting access and a tested staging deployment are not available to this repository workflow.
- No production database read, backup restore test, migration, or deployment was performed.

The production-release workflow is intentionally a manual preflight gate and cannot publish or deploy. Do not enable a production publisher until the missing source, signing, staging, backup/restore, and rollback gates have been completed.
