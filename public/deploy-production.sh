#!/usr/bin/env bash
set -euo pipefail

# ============================================================================
# Silent Browser - Production Web Deployment & Verification Script
# ============================================================================
# Required environment variables (pass at runtime; never hardcode secrets):
#   SFTP_HOST      - Hostinger SSH/SFTP hostname or IP
#   SFTP_USER      - Hostinger SSH/SFTP username
#   SFTP_PASSWORD  - Hostinger SSH/SFTP password
#   REMOTE_DIR     - Target web root (e.g., /home/USER/domains/browser.silentbot.online/public_html/)
# Optional environment variables:
#   SFTP_PORT      - Port number (default: 65002)
#   SITE_URL       - Live HTTPS URL to verify (default: https://browser.silentbot.online)
#   CACHE_BUSTER   - Version/timestamp tag for curl checks (default: 0.0.8-20261128)
# ============================================================================

SFTP_PORT="${SFTP_PORT:-65002}"
SITE_URL="${SITE_URL:-https://browser.silentbot.online}"
CACHE_BUSTER="${CACHE_BUSTER:-0.0.8-20261205}"

require_var() {
  local var_name="$1"
  if [[ -z "${!var_name:-}" ]]; then
    echo "ERROR: Missing required environment variable: ${var_name}" >&2
    exit 1
  fi
}

require_var "SFTP_HOST"
require_var "SFTP_USER"
require_var "SFTP_PASSWORD"
require_var "REMOTE_DIR"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOCAL_PUBLIC_DIR="${SCRIPT_DIR}"
NORMALIZED_REMOTE_DIR="${REMOTE_DIR%/}/"

if [[ ! -f "${LOCAL_PUBLIC_DIR}/index.html" ]]; then
  echo "ERROR: index.html not found in ${LOCAL_PUBLIC_DIR}" >&2
  exit 1
fi

echo "==> Running local pre-deploy cleanliness checks"
if grep -rnE "UNALLOWED|Allow / Unallow|([^0-9.]|^)1\.0\.0([^0-9.]|$)|terms_allowed|sb_is_terms_allowed" \
  --exclude-dir=assets --exclude="deploy-production.sh" --exclude="DEPLOYMENT.md" "${LOCAL_PUBLIC_DIR}" >/dev/null 2>&1; then
  echo "ERROR: Stale Allow/Unallow or 1.0.0 strings detected in ${LOCAL_PUBLIC_DIR}" >&2
  exit 1
fi

if command -v node >/dev/null 2>&1; then
  node --check "${LOCAL_PUBLIC_DIR}/app.js"
  node --check "${LOCAL_PUBLIC_DIR}/js/theme.js"
  node --check "${LOCAL_PUBLIC_DIR}/sw.js"
fi

echo "==> Deploying Silent Browser production files"
echo "    Source: ${LOCAL_PUBLIC_DIR}/"
echo "    Target: ${SFTP_USER}@${SFTP_HOST}:${SFTP_PORT}:${NORMALIZED_REMOTE_DIR}"

if command -v lftp >/dev/null 2>&1; then
  echo "==> Uploading via lftp (SFTP)..."
  lftp -u "${SFTP_USER},${SFTP_PASSWORD}" "sftp://${SFTP_HOST}:${SFTP_PORT}" <<EOF
set sftp:auto-confirm yes
set net:max-retries 3
set net:reconnect-interval-base 2
mirror -R --delete --verbose \
  --exclude "^deploy-production\.sh$" \
  --exclude "^\.env$" \
  --exclude "^\.env\." \
  --exclude "^releases/" \
  --exclude "^assets/aistudio/" \
  "${LOCAL_PUBLIC_DIR}/" "${NORMALIZED_REMOTE_DIR}"
chmod -R 755 "${NORMALIZED_REMOTE_DIR}" || true
bye
EOF
elif command -v rsync >/dev/null 2>&1 && command -v sshpass >/dev/null 2>&1; then
  echo "==> Uploading via rsync + sshpass..."
  SSHPASS="${SFTP_PASSWORD}" sshpass -e rsync -avz --delete \
    --exclude "deploy-production.sh" \
    --exclude ".env" \
    --exclude ".env.*" \
    --exclude "releases/" \
    --exclude "assets/aistudio/" \
    --chmod=Du=rwx,Dg=rx,Do=rx,Fu=rw,Fg=r,Fo=r \
    -e "ssh -p ${SFTP_PORT} -o StrictHostKeyChecking=accept-new" \
    "${LOCAL_PUBLIC_DIR}/" "${SFTP_USER}@${SFTP_HOST}:${NORMALIZED_REMOTE_DIR}"
elif command -v rsync >/dev/null 2>&1; then
  echo "==> Uploading via rsync (SSH key / interactive auth)..."
  rsync -avz --delete \
    --exclude "deploy-production.sh" \
    --exclude ".env" \
    --exclude ".env.*" \
    --exclude "releases/" \
    --exclude "assets/aistudio/" \
    --chmod=Du=rwx,Dg=rx,Do=rx,Fu=rw,Fg=r,Fo=r \
    -e "ssh -p ${SFTP_PORT} -o StrictHostKeyChecking=accept-new" \
    "${LOCAL_PUBLIC_DIR}/" "${SFTP_USER}@${SFTP_HOST}:${NORMALIZED_REMOTE_DIR}"
else
  echo "ERROR: Neither lftp nor rsync is installed on this machine." >&2
  exit 1
fi

echo "==> Running post-deploy curl checks against ${SITE_URL}"

check_url_200() {
  local url="$1"
  local status_code
  status_code="$(curl -s -o /dev/null -w "%{http_code}" -L "${url}")"
  echo "    ${url} -> HTTP ${status_code}"
  if [[ "${status_code}" != "200" ]]; then
    echo "ERROR: Expected HTTP 200 from ${url}, got ${status_code}" >&2
    exit 1
  fi
}

check_url_200 "${SITE_URL}/?v=${CACHE_BUSTER}"
check_url_200 "${SITE_URL}/api.php?action=status"
check_url_200 "${SITE_URL}/api.php?action=releases"
check_url_200 "${SITE_URL}/webhooks?action=status"
check_url_200 "${SITE_URL}/js/theme.js?v=${CACHE_BUSTER}"
check_url_200 "${SITE_URL}/app.js?v=${CACHE_BUSTER}"
check_url_200 "${SITE_URL}/sw.js"
check_url_200 "${SITE_URL}/contact.html?v=${CACHE_BUSTER}"
check_url_200 "${SITE_URL}/llms.txt"
check_url_200 "${SITE_URL}/favicon.svg?v=${CACHE_BUSTER}"
check_url_200 "${SITE_URL}/assets/brand/manifest.webmanifest?v=${CACHE_BUSTER}"

echo "==> Inspecting live response headers for homepage"
curl -sIL "${SITE_URL}/?v=${CACHE_BUSTER}" | grep -iE "^(HTTP/|content-type:|cache-control:|last-modified:|etag:)" || true

echo "==> Checking live HTML for stale Allow/Unallow box & version 0.0.8"
LIVE_HTML="$(curl -sL "${SITE_URL}/?v=${CACHE_BUSTER}")"

if echo "${LIVE_HTML}" | grep -qE "UNALLOWED|Allow / Unallow|✓ Allow Terms|✕ Unallow"; then
  echo "WARNING: Stale Allow/Unallow terms box text still detected on live page." >&2
else
  echo "    OK: No stale Allow/Unallow terms box detected."
fi

if echo "${LIVE_HTML}" | grep -q "0\.0\.8"; then
  echo "    OK: Version 0.0.8 present in live page."
else
  echo "WARNING: Version 0.0.8 not found in live page output." >&2
fi

echo "==> Deployment finished successfully."
