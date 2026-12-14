# Silent Browser Production & Workflow Deployment Guide

**Publisher:** Silent Bot LLC  
**Production Target:** `https://browser.silentbot.online/`  
**Android Package:** `com.aistudio.silentbrowser.xkpztv` (the source currently declares `versionName 30.0` / `versionCode 30`; reconcile this with the live `0.8.0` / code `16` manifest before release)<br>
**Windows Desktop (`x64`, `ia32`, `arm64`):** CI validates `SilentBrowser-Setup-0.8.0-{x64,ia32,arm64}.exe` and `SilentBrowser-Portable-0.8.0-{x64,ia32,arm64}.exe`; only the architectures present in the reviewed, signed release manifest may be published. ARM64 is not currently a live download.<br>
**Web Portal Release:** `v0.8.0`  
**Support Contact:** `support@silentbrowser.silentbot.online` | `silentbrowser@silentbot.online` | `+1 (530) 481-6886`

---

## 1. Pre-Deploy Database & `.env` Setup

1. **Read and compare `public/db.sql`** against the existing production schema. Do not run the uploaded SQL automatically. Prepare a reviewed, forward-only migration and restore-test a backup in staging before any production change.
2. **Create Production `.env`** one directory above `public_html` (`chmod 600 .env`) using `public/.env.example` as the template:
   - `APP_URL`, `SILENT_PORTAL_URL`
   - `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASS`
   - `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS`
   - `HOSTINGER_WEBHOOK_URL`, `HOSTINGER_WEBHOOK_SECRET`, `WEBHOOK_ADMIN_TOKEN`
   *(Never commit real passwords or tokens to source control.)*

---

## 2. Production Web Deployment (`browser.silentbot.online`)

Use `ops/production/package-website.sh`, `ops/production/deploy-website.sh`, and `ops/production/rollback-website.sh`. They require SSH-key authentication, pinned `known_hosts`, a versioned release directory, a server-side backup, health checks, and explicit production authorization. The older password-based `public/deploy-production.sh` must not be used.

---

## 3. Hostinger Inbound Mail Webhook & SMTP Workflow

1. Configure Hostinger Mail webhook destination: `https://browser.silentbot.online/webhooks` with your `HOSTINGER_WEBHOOK_SECRET`.
2. Clean routes rewritten in `public/.htaccess`:
   - `https://browser.silentbot.online/api` -> `api.php`
   - `https://browser.silentbot.online/webhooks` -> `webhooks.php`
   - `https://browser.silentbot.online/search` -> `search.php`
3. Authenticated Admin Diagnostics (pass `Authorization: Bearer <WEBHOOK_ADMIN_TOKEN>` or `X-Admin-Token`):
   - `GET /webhooks?action=logs`
   - `GET /webhooks?action=tickets`
   - `GET /api.php?action=tickets`
   - `GET /webhooks?action=smtp_test&to=you@domain.com`

---

## 4. Post-Deployment Verification

```bash
curl -fsSI "https://browser.silentbot.online/?v=0.8.0"
curl -fsS "https://browser.silentbot.online/api.php?action=status"
curl -fsS "https://browser.silentbot.online/api.php?action=releases"
curl -fsS "https://browser.silentbot.online/webhooks?action=status"
curl -fsS "https://browser.silentbot.online/contact.html" >/dev/null && echo "Contact OK"
```
