# Silent Browser 0.8.0 release workflow

The repository contains the source and CI definition for Silent Browser 0.8.0. The Windows release command is:

```cmd
scripts\windows-build-0.8.0.cmd
```

It validates the root and desktop package versions, checks required source paths, installs the locked desktop dependencies, runs the TypeScript checks and tests, builds the renderer and main process, produces x64, ia32, and ARM64 NSIS and portable validation artifacts, verifies their sizes, computes SHA-256 hashes with `certutil`, and stages the result in `release\Silent-Browser-0.8.0-FirstUserPass`.

The command does not sign, publish, or deploy anything. Signing requires the protected Windows certificate workflow. The application source currently does not implement `--version`, `--silent`, or `--query`, so the release command does not invent or execute those flags. The package version and build outputs are the verified checks instead.

The ia32 build is a legacy architecture. It must not be advertised as secure Windows 7 support; the supported operating-system range comes from the Electron version and the tested CI matrix.

## Android configuration

`app/google-services.json` is intentionally excluded from Git. Copy the safe template at `app/google-services.json.example` into a private build workspace and fill it with the Firebase configuration through protected CI or local secret management. Do not commit the real file.

## Website and database

The PHP website is under `public/`. The database schema is `public/db.sql`; it is reference material for a reviewed migration and is not run automatically by the Windows release command. Production credentials belong in a server-side `.env` outside the public repository and web root.
