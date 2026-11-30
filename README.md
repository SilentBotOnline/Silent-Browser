# Silent Browser

Silent Browser contains Android and Windows desktop application sources, release validation workflows, and documentation for the browser portal.

## Important current state

The repository snapshot audited at commit ec5c876f138e3c8d26c4fcfbbf5db5e03e336373 is **not a complete production source tree**. The Android source set and Gradle wrapper are missing; Desktop has its package metadata but no `Desktop/src`; and this repository has no PHP website/API/schema directory. The tracked Android `app-release.aab` is only 52 bytes and is not a usable application bundle. Do not release or deploy this snapshot.

The previous Windows workflow generated placeholder text files in place of the application and then published them as installers. The previous production workflow attempted to publish on pushes to `main`, assumed a root web `package.json`, and used `desktop/` even though the folder is `Desktop/`. Those production behaviors are removed on the hardening branch; the new workflows are validation/candidate-only and fail closed when required source files are absent.

See [Production readiness and deployment plan](docs/PRODUCTION-READINESS.md) for the repository inventory, CI gates, secret names, database safety, deployment workflow, and blockers.

## Build environments

- Android: JDK 21, Android SDK platform 35, Gradle 9.3.1. A Gradle wrapper should be committed and verified before release builds are enabled.
- Windows desktop: Node.js 22 and the locked dependencies in `Desktop/package-lock.json`. The source tree under `Desktop/src/` must be restored before typecheck/build can pass.
- PHP portal: no `public/` website/API/schema source currently exists in this repository. Do not assemble a deploy package from placeholders or run database SQL.

The CI workflows build validation artifacts only. Android production-candidate generation requires the protected `android-signing` environment. No workflow publishes public releases or deploys Hostinger.

## Platform support

The Electron 34 build target must not claim Windows 7 support. If x86 is restored as a target, document it as a time-limited legacy architecture and do not equate it with Windows 7 compatibility.

## Workspace profile requirements

The requested Work, Personal, Stealth (Amnesic), and Research workspaces are not implemented as isolated browser identities in this repository snapshot. Do not advertise profile isolation, RAM-only Stealth behavior, or workspace-scoped cloud sync until the implementation and leakage tests pass.
