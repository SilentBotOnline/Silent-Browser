# Release checklist and API contract

> Historical checklist. The current verified status and release matrix are maintained in [PRODUCTION-AUDIT-2026-12-15.md](PRODUCTION-AUDIT-2026-12-15.md).

The status endpoint in public/api.php is GET /api.php?action=status. The current release endpoint is GET /api.php?action=releases. Check both in staging and confirm JSON content types and expected fields before cutover.

## Current release metadata requiring reconciliation

The checked-in API release response currently advertises Windows version 0.0.8 with fixed x64 installer and portable filenames, an old checksum URL and hard-coded SHA-256 values. Its Android entry points to the portal download section. The supplied SQL also seeds version 0.0.8. These values are not the 1.0.0 installers produced by the architecture validation workflow and must not be served as verified assets.

Before a future public release, update the API response and website download center from one reviewed release manifest generated from the exact final files. Include platform/architecture, version, file name, HTTPS download URL, checksum URL, SHA-256, release notes, minimum OS and lifecycle status. Ensure an API manifest does not mark an asset AVAILABLE until the asset exists and independently verified checksum matches. Publish matching assets and manifest as one staged website release.

## Final asset verification

- Expected CI output per architecture: SilentBrowser-Setup-1.0.0-{ia32|x64|arm64}.exe and SilentBrowser-Portable-1.0.0-{ia32|x64|arm64}.exe.
- The validation workflow writes SHA256SUMS-{architecture}.txt and uploads each architecture as a separate Actions artifact.
- Recompute hashes after downloading artifacts. Compare to the per-job manifest and GitHub artifact archive digest; do not substitute the archive digest for each EXE hash.
- Inspect Authenticode signatures and verify certificate chain/timestamp for signed release builds. Current validation builds are unsigned.
- Verify provenance attestations against repository, workflow identity, commit, and artifact digest when the protected release workflow supports attestations.
- Smoke-test links and actual downloaded files from staging; verify response code, content length, and SHA-256.

## Deployment health checks

1. HTTPS homepage and favicon: HTTP 200 and expected MIME type.
2. GET /api.php?action=status: HTTP 200, parseable JSON and healthy status.
3. GET /api.php?action=releases: HTTP 200 and every listed URL resolves to the expected release asset.
4. Download each listed asset from staging and compare SHA-256 with the manifest.
5. Inspect X-Content-Type-Options, X-Frame-Options, Referrer-Policy, TLS certificate, PHP error logs and server access logs.
6. Confirm existing account, 2FA, support and synchronization behavior on staging with test accounts.
7. Switch release pointer only after checks pass; if a check fails, restore the previous website release. Database is not modified by website deployment.
