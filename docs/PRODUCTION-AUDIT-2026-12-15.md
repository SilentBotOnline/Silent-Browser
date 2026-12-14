# Silent Browser production-readiness audit — 2026-12-15

This is the current source-of-truth audit for PR `#16` (`codex/source-sync-0.8.0-20261213` → `main`). It records verified facts, release gates, and the work required before a Hostinger cutover. It does not authorize a deployment, database migration, release publication, or PR merge.

## Verified repository state

- Repository: `SilentBotOnline/Silent-Browser`
- Repaired PR head: `6e1b331aea6e93868ca5de6e44a2344cbc4452af`
- Branch: `codex/source-sync-0.8.0-20261213`
- PR: [#16](https://github.com/SilentBotOnline/Silent-Browser/pull/16), open, non-draft, mergeable, not merged
- Target website: `https://browser.silentbot.online/`
- Application version in the root and desktop package metadata: `0.8.0`
- The checked-out worktree was clean before the review repairs. No production database or Hostinger file was modified by this audit.

## Gate summary

| Gate | Evidence | Status | Required before release |
| --- | --- | --- | --- |
| Windows x64 / ia32 / ARM64 CI validation | Windows workflow run `49126580756`, all three architecture jobs successful | PASS for unsigned validation only | Authenticode certificate, signature verification, installer smoke tests on representative machines |
| Android tests, lint, packaging | Android/web workflow run `49126580685` successful | PASS for CI packaging only | Protected upload keystore and signed APK/AAB verification |
| Android release identity | Source currently declares `versionCode 30` / `versionName 30.0`; live manifest advertises Android `0.8.0` / code `16` | BLOCKED by version drift | Select one release identity, update source/portal/API/checksums together, then rebuild |
| Native ARM64 smoke | No native ARM64 device/runner result is recorded | BLOCKED | Run the app and installer on native ARM64 Windows hardware; capture startup, navigation, update, proxy, panic-wipe and uninstall results |
| Windows Authenticode | CI candidates are unsigned | BLOCKED | Configure protected certificate/password secrets, sign all EXEs, verify the signer and timestamp, and reject unsigned output |
| Web source/live parity | Live portal is HTTP 200 and has 15 sections, but its HTML/JS and release matrix differ materially from checked-out `public/` | BLOCKED | Reconcile the live template into Git, review the diff, then package from the reviewed commit |
| Hostinger cutover | Hostinger Connector is not connected in this session; no deploy was attempted | BLOCKED | Connect the provider, inspect the exact root and permissions, create/download a backup, rehearse the package, then obtain explicit cutover authorization |
| Database safety | `public/db.sql` was inspected only; no SQL was executed | NO-GO | Inventory the live schema read-only, create a versioned migration, test it on a clone, back up, and obtain separate database authorization |
| Visual UX audit | Static DOM/HTTP inventory completed; browser screenshots were unavailable because no browser surface was connected | INCOMPLETE | Run the product-design screenshot audit at desktop, tablet and mobile breakpoints and verify keyboard/focus/contrast behavior |

## Review repairs included in this branch

The actionable inline findings on the reviewed PR head were addressed with small, isolated changes:

1. Proxy updates now include already-created isolated-profile Electron sessions.
2. Panic Wipe enumerates every stored profile partition, including profiles with no open tabs.
3. Navigation from a blank/incognito tab preserves that tab's incognito state.
4. `.htaccess` no longer rewrites the physical `api/sync.php` endpoint and requires a path boundary for extensionless relay routes.
5. Cloud-sync fallback identifiers include the normalized item type as well as the URL.
6. Android downloads reserve collision-free final names and use a per-download staging directory, preventing shared `.part` files.
7. The desktop password vault now authorizes unlock/reveal/save/delete in the main process with a stored passphrase verifier; the renderer's length-only gate is no longer authoritative. Panic Wipe and auto-lock also lock the main-process vault.

## Current UI/UX and workflow inventory

The live portal exposes the following verified sections and flows: `top`, `live-feed`, `ui-showcase`, `features`, `sync-portal`, `windows-workflow`, `compatibility`, `security-workflow`, `downloads`, `release-notes`, `requirements`, `install`, `faq`, `support-portal`, and `legal`. The static inventory found account registration/sign-in/2FA, QR pairing, settings sync, session/audit views, encrypted backup export/import, network diagnostics, download/checksum links, support/contact, FAQ controls, theme presets, OS selectors, and onboarding overlays.

The source tree contains desktop, Android, PHP portal/API, public assets, deployment scripts, database seed/schema material, CI workflows, and documentation. The live portal is richer/different than the checked-out source, so the UI must not be called “fully deployed from this commit” until parity is reviewed. A screenshot-based design/accessibility sign-off is still required.

## Database and API safety plan

The inspected public schema contains users/sessions/2FA, browser settings, sync items, audit logs, email webhooks, support tickets, portal sections, QR handoff/relay nodes, and release metadata. It contains idempotent-looking `CREATE TABLE IF NOT EXISTS` statements, `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`, seed inserts, and `ON DUPLICATE KEY UPDATE`. These are not a reviewed production migration. Seeds can race or overwrite operator/release values, and API code currently performs runtime table creation/`ALTER TABLE` for some routes.

The safe production sequence is:

1. Read-only inventory of the live database (table names, columns, indexes, counts and migration version); never paste credentials into Git or logs.
2. Compare that inventory to a reviewed schema contract. Keep `db.sql` as a reference/bootstrap artifact, not an import shortcut.
3. Add numbered, forward-only migrations with explicit preconditions, transaction/lock behavior, rollback notes and a dry-run check. Do not use `DROP`, `TRUNCATE`, broad `DELETE`, or destructive seed updates in a cutover.
4. Take and verify a provider-native database backup before any migration. Store the backup outside the web root and record its checksum.
5. Apply migrations only after a separate database authorization and a tested restore rehearsal. Verify API health, authentication, 2FA, sync, support tickets, release manifest and webhook routes afterward.

## Deployment and rollback contract

The package must contain public web files only. `.env`, SQL dumps, SSH keys, logs, build output and archives stay outside the document root or are denied by the provider. The deployment operator must:

- use an SSH key and pinned `known_hosts`, never a password in a script;
- create a timestamped backup of the exact current root before overwrite;
- upload to a versioned release directory, run health checks against that directory, and perform an atomic pointer/swap only if the Hostinger layout supports it;
- keep the previous release and backup until the health window closes;
- verify `https://browser.silentbot.online/`, `/api.php?action=health`, `/api.php?action=releases`, the checksum manifest, `api/sync.php`, security headers, and denial of `.env`/SQL/config files;
- roll back by restoring the previous pointer/archive if any check fails.

The checked-in symlink-based deployment script must be rehearsed against the actual Hostinger account first. The known account layout has historically used a direct `public_html` root, which may not permit the assumed symlink/release layout. Do not run the script blindly.

## Secrets and environments (names/scopes only)

Document/configure names, not values: `DEPLOY_HOST`, `DEPLOY_PORT`, `DEPLOY_USER`, `DEPLOY_SSH_KEY`, `DEPLOY_KNOWN_HOSTS`, `DEPLOY_BASE_DIR`, `SITE_HEALTH_URL`, Android upload-keystore material/passwords/alias, Windows Authenticode certificate/password, PHP `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASS`, mail webhook/SMTP credentials, and any Firebase/API keys. Use GitHub environment protection for `staging` and `production`, least-privilege deploy keys, required reviewers, and secret scanning. No secret value belongs in this repository, PR, issue comment or deployment log.

## Roadmap to a real release

### Phase 0 — repair and reproducibility (current branch)

- Keep the review repairs small and covered by TypeScript/CI checks.
- Reconcile the Android version/package/manifest identity and remove placeholder claims or dependencies that are not actually configured.
- Replace runtime DDL with reviewed migrations and document the live schema inventory.

### Phase 1 — source/live parity and UX sign-off

- Import the approved live portal template/assets into `public/` through a reviewed commit; preserve favicon and brand assets.
- Add automated DOM/link/form checks for every section, button, download, API route and error state.
- Run screenshot audits at 1440, 1024, 768 and 390 px widths, plus keyboard/focus/contrast checks. Record defects and approvals.

### Phase 2 — signed builds and test gates

- Build x64, ia32 (legacy/lifecycle-limited; never advertise Windows 7 security support) and ARM64 Windows artifacts.
- Build signed Android APK/AAB with the protected upload key; verify package, version, signature and checksum.
- Sign Windows installers, verify certificate chain/timestamp, generate SHA-256 and provenance/attestation where the CI policy permits.
- Execute native ARM64, x64, ia32 and Android smoke suites and retain logs/artifacts.

### Phase 3 — staging and database rehearsal

- Create a staging hostname using the same document-root, PHP, MySQL, TLS, mail and rewrite configuration as production.
- Restore a sanitized database copy, run migrations, test all API/auth/2FA/sync/QR/support/release flows, and exercise backup/restore/rollback.

### Phase 4 — production cutover

- Obtain explicit production authorization after all protected checks are green.
- Back up the exact current web root and database, upload the reviewed package, perform the provider-compatible atomic swap, and run health/security/download checks.
- Keep the previous release available for rollback and publish a release only after the health window passes.

### Phase 5 — future domains, subdomains and updates

For each new hostname, copy the same checklist: DNS/TLS, isolated document root, environment mapping, CORS/CSP/redirect allowlist, mail/webhook origin, health URL, backup/rollback target, release manifest base URL, monitoring and owner. Never share `.env` or database credentials between unrelated tenants. Add the hostname to the portal/API allowlists only in a reviewed change, then test the complete desktop/mobile/download/auth/sync workflow before enabling it.

## Local verification recorded for this audit

- `npm ci --prefix desktop --ignore-scripts`: PASS on D:; the normal install could not build `better-sqlite3` on this machine because Node `26.14.0` has no matching prebuild and Visual Studio C++ tooling was not discoverable.
- `npm --prefix desktop run typecheck`: PASS (main and renderer).
- `npm --prefix desktop test`: PASS (11 tests).
- `node --check public/app.js`, `public/js/theme.js`, `public/sw.js`: PASS.
- `git diff --check`: PASS.
- PHP and Java/Gradle local execution: BLOCKED; runtimes are not installed on this machine. CI remains the authoritative Android/PHP build gate.
- No production deploy, SQL execution, public release publication, PR merge, or secret exposure occurred.

