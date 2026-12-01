# Silent Browser Desktop (Windows)

Production desktop edition of **Silent Browser** built with Electron, TypeScript, React, and Vite.

website: https://browser.silentbot.online/
Portal: https://silentbrowser.silentbot.online/  
Repository: https://github.com/SilentBotOnline/Silent-Browser  
Application ID: `com.silentbot.silentbrowser`

## Windows runtime support

The Windows release workflow produces separate x64 and ia32 installer and portable artifacts for two runtime profiles:

- **Modern (`win10-11`)**: Electron 34, intended for supported Windows 10/11 systems.
- **Legacy (`win7`)**: Electron 22.3.27, the final Electron major with Windows 7 support, for compatibility testing on Windows 7 SP1 and Windows 8/8.1.

The legacy profile uses an end-of-life Chromium/Electron runtime and does **not** receive current security fixes. It is an opt-in compatibility build, not a secure substitute for a supported OS/runtime. Use it only when the risks are accepted; prefer Modern for daily browsing. Windows 7 also needs SHA-2 servicing support (including KB3033929 and applicable servicing stack updates) to validate modern signed artifacts. TLS behavior depends on the bundled Chromium/BoringSSL and remote server negotiation; this build cannot guarantee TLS 1.3 support on every Windows 7 configuration. Do not claim OS-level TLS 1.3 support without testing it on the target machine.

Both profiles compile the same application sources, but the code and native dependencies must be tested against each Electron ABI. The workflow rebuilds native modules for the selected Electron version and architecture. Build success alone does not establish runtime compatibility.

## Build locally (Windows, PowerShell 7 recommended)

From `Desktop/`:

```powershell
npm ci
npm run typecheck
npm run dist:win:matrix
