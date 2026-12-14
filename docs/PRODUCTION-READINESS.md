# Silent Browser production readiness

> Historical snapshot. Use [PRODUCTION-AUDIT-2026-12-15.md](PRODUCTION-AUDIT-2026-12-15.md) for the current PR #16, source/live parity, signing, database and Hostinger gate status.

This document is a readiness plan for https://silentbrowser.silentbot.online/. It does not authorize production deployment, database changes, public release, or PR merge.

## State verified

- Repository Silentbotbd/Silent-Browser; branch ci/windows-arch-validation; PR #1 is open and draft.
- Workflow run 46225967184 failed on all three targets (x86/ia32, x64, ARM64) during packaging because desktop/build/icon.ico was missing. TypeScript, application build, and native dependency rebuild passed. No artifacts were produced.
- The first fix added the supplied 48px ICO, which exposed electron-builder's 256px minimum. A 256px ICO generated from the supplied asset is now in desktop/build/icon.ico. The corrected architecture run 46227444926 passed x86, x64, and ARM64 jobs and uploaded all three installer/portable/checksum artifact bundles. The artifacts are temporary CI validation outputs, unsigned, and expire after 14 days; manual install testing and final release signing remain outstanding.
- The uploaded SQL files match public/db.sql in schema and seed content. See Database safety below.
- No production host was contacted, no database connection or SQL execution occurred, no release was published, and PR #1 was not merged.

## Required gates before release

1. Require all x86, x64, and ARM64 jobs green. Inspect each job log and its uploaded installer, portable executable, and SHA256 file.
2. Test each build on the matching Windows architecture. Cover clean install, launch, upgrade, uninstall, SQLite native module, browser core functions, and checksum verification.
3. Review the dependency audit from run 46225967184: npm reported 18 advisories (4 moderate, 13 high, 1 critical). Review the complete audit and resolve or document every release-blocking advisory.
4. Produce immutable release assets. Generate SHA-256 values from final files, sign Windows binaries with a protected code-signing identity, and attach build provenance attestations where GitHub Actions permissions support them. Validation artifacts are not production releases.
5. Stage the PHP site with secrets excluded. Check API behavior, release manifest, download URLs, favicons, headers, logs, and rollback.
6. Back up the production website and database and prove a database backup restores to an isolated environment. Inventory the live schema read-only.
7. Obtain explicit production authorization, then deploy using the protected-environment SSH-key process. Run health checks and monitor logs.
8. Merge PR and publish public assets only after all gates pass and authorization is recorded.

## Database safety review

The supplied db.sql and silent-browser-database-schema.sql contain the same schema and seed statements as public/db.sql. The PHP API uses PDO and expects users, user_sessions, user_2fa_codes, browser_settings, browsing_sync_items, silent_browser_audit_logs, silent_browser_portal_sections, silent_browser_qr_handoff, silent_browser_relay_nodes, and silent_browser_releases. The static schema provides those core tables and columns; it does not prove production's live schema matches.

No DROP, TRUNCATE, or explicit DELETE statement was found. CREATE TABLE IF NOT EXISTS does not alter an existing table, so these files are not migrations. The relay-node INSERT uses ON DUPLICATE KEY UPDATE to overwrite endpoint and operator settings. Portal and release INSERT...WHERE NOT EXISTS checks have no matching unique constraints and can race or duplicate. Seeded release rows contain old 0.0.8 URLs and unverified hashes; the Android URL is a portal page, not an APK. Never import these seed statements into production.

Never run the supplied SQL on production. Take a protected backup and restore-test it first. Inventory production schema with read-only queries, compare each API query to the live table definition, then write reviewed, versioned, forward-only migrations only if needed. Any production migration needs a second backup and separate explicit authorization.

## Platform lifecycle

The current desktop source uses Electron 34 (the CI lock resolved Electron 34.5.8). x86/ia32 identifies a 32-bit build architecture; it does not establish Windows 7 compatibility or security support. Electron 23 and later require Windows 10 or newer, so Windows 7 would require Electron 22 or older, which is unsupported and receives no current Electron security fixes ([Electron 23 release notes](https://www.electronjs.org/blog/electron-23-0)). Electron 43.x is the final series that publishes Windows x86 binaries; Electron 44 and later publish only 64-bit binaries, and Electron 43 reaches end of life in January 2027 ([Electron 43 release notes](https://www.electronjs.org/blog/electron-43-0), [Electron 44 release notes](https://www.electronjs.org/blog/electron-44-0)). The present Electron 34 x86 build targets Windows 10+, not Windows 7. x86 is a time-limited legacy exception: it must stay below Electron 44, pass dependency/security review, and be retired or separately migrated before Electron 43 end of life. x64 and ARM64 should track a maintained Electron line; ARM64 targets Windows on ARM.

## Secrets and configuration names

Never put actual values in the repository, workflow output, or artifacts. Keep PHP .env outside public_html; public/api.php checks the public directory and parent directories, and .htaccess denial is only defense in depth. Use separate staging and production credentials.

Hostinger environment names: SILENT_PORTAL_URL, DB_HOST, DB_PORT, DB_NAME, DB_USER, DB_PASS, SMTP_HOST, SMTP_PORT, SMTP_USER, SMTP_PASS, and SILENT_API_TOKEN only if a confirmed API consumer requires it.

Protected GitHub production environment names: DEPLOY_HOST, DEPLOY_PORT, DEPLOY_USER, DEPLOY_SSH_KEY, DEPLOY_KNOWN_HOSTS, DEPLOY_BASE_DIR, SITE_HEALTH_URL. Optional signing secrets: WINDOWS_CODE_SIGN_CERTIFICATE and WINDOWS_CODE_SIGN_PASSWORD. CI validation must not receive production secrets. Use minimal GITHUB_TOKEN permissions; provenance jobs alone need id-token: write and attestations: write.

## Website release and operations

The existing public/deploy-production.sh uses password authentication and rsync --delete. Do not use it for production because it can remove live files without a staged rollback. Deploy the contents of public only, excluding .env, SQL, logs, backups, and deployment credentials. Prefer a protected SSH account with a pinned known_hosts entry and staging rehearsal.

Before cutover: record package and checksum; back up current webroot and database; verify same-filesystem release storage and symlink/document-root support; stage package privately; validate archive paths and health endpoints. Switch the webroot pointer atomically only after validation. If Hostinger does not support the tested layout, adapt and rehearse a provider-compatible process on staging rather than using a destructive mirror.

Post-cutover checks: homepage HTTPS, API health, release manifest JSON, installer download, SHA-256, favicon, TLS, and security headers. Retain X-Content-Type-Options, X-Frame-Options, and Referrer-Policy. Enable HSTS after all relevant hosts are HTTPS. Test CSP in report-only mode first because the existing page may use inline scripts/styles.

Disable PHP display_errors in production. Keep rotated protected logs; never log tokens, passwords, 2FA codes, or account request bodies. Monitor 5xx rates, API health, TLS expiry, disk, backup completion, and checksum mismatch. Retain multiple known-good website releases and rehearse rollback. Website rollback does not reverse database migrations.

## Roadmap

- Phase 0 Inventory/safety: complete. Source files and production remain unchanged.
- Phase 1 Architecture CI: in progress; fix packaging and rerun all three targets.
- Phase 2 Release quality: pending architecture-specific manual tests and dependency advisory review.
- Phase 3 Integrity: pending final checksums, code signing, provenance, and clean-client verification.
- Phase 4 Staging: pending package validation and backup/swap/rollback rehearsal.
- Phase 5 Database: pending read-only live schema inventory and restore rehearsal; production database untouched.
- Phase 6 Production: blocked until all gates pass and explicit authorization is recorded.
- Phase 7 Operations: configure alerting, log rotation, TLS renewal monitoring, and backup review.
