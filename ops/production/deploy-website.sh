#!/usr/bin/env bash
set -euo pipefail
: "${DEPLOY_HOST:?Set DEPLOY_HOST}"
: "${DEPLOY_USER:?Set DEPLOY_USER}"
: "${DEPLOY_BASE_DIR:?Set DEPLOY_BASE_DIR outside the webroot}"
: "${DEPLOY_SSH_KEY:?Set DEPLOY_SSH_KEY to local private-key path}"
: "${DEPLOY_KNOWN_HOSTS:?Set DEPLOY_KNOWN_HOSTS to pinned host-key file}"
: "${SITE_HEALTH_URL:?Set SITE_HEALTH_URL}"
[[ "${AUTHORIZE_PRODUCTION_DEPLOY:-}" == YES ]] || { echo 'Set AUTHORIZE_PRODUCTION_DEPLOY=YES only after explicit authorization' >&2; exit 2; }
[[ "$DEPLOY_HOST" =~ ^[A-Za-z0-9.-]+$ && "$DEPLOY_USER" =~ ^[A-Za-z0-9._-]+$ && "$DEPLOY_BASE_DIR" =~ ^/[A-Za-z0-9_./-]+$ ]] || { echo 'Unsafe SSH host, user, or base path' >&2; exit 2; }
[[ "$SITE_HEALTH_URL" == https://* && -r "$DEPLOY_SSH_KEY" && -r "$DEPLOY_KNOWN_HOSTS" ]] || { echo 'Require HTTPS health URL and readable key/known_hosts' >&2; exit 2; }
[[ $# -eq 2 && "$2" =~ ^[A-Za-z0-9][A-Za-z0-9._+-]{0,63}$ ]] || { echo 'Usage: deploy-website.sh PACKAGE.zip VERSION' >&2; exit 2; }
PACKAGE="$(cd "$(dirname "$1")" && pwd)/$(basename "$1")"; [[ -f "$PACKAGE" ]] || exit 2
sha256sum -c "$PACKAGE.sha256" >/dev/null
for f in index.php api.php search.php; do unzip -Z1 "$PACKAGE" | grep -qx "$f" || { echo "Missing root file $f" >&2; exit 1; }; done
if unzip -Z1 "$PACKAGE" | grep -Eiq '(^|/)(\.env[^/]*|.*\.sql|.*\.log|.*\.bak)$'; then echo 'Forbidden package entry' >&2; exit 1; fi
PORT="${DEPLOY_PORT:-22}"; [[ "$PORT" =~ ^[0-9]{1,5}$ ]] || exit 2
SSH=(ssh -i "$DEPLOY_SSH_KEY" -p "$PORT" -o BatchMode=yes -o IdentitiesOnly=yes -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$DEPLOY_KNOWN_HOSTS")
SCP=(scp -i "$DEPLOY_SSH_KEY" -P "$PORT" -o BatchMode=yes -o IdentitiesOnly=yes -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$DEPLOY_KNOWN_HOSTS")
REMOTE="$DEPLOY_USER@$DEPLOY_HOST"; ID="release-$2-$(date -u +%Y%m%dT%H%M%SZ)"
"${SSH[@]}" "$REMOTE" "mkdir -p $DEPLOY_BASE_DIR/incoming $DEPLOY_BASE_DIR/releases $DEPLOY_BASE_DIR/backups"
"${SCP[@]}" "$PACKAGE" "$REMOTE:$DEPLOY_BASE_DIR/incoming/$ID.zip"
"${SSH[@]}" "$REMOTE" "set -eu; cd $DEPLOY_BASE_DIR; test -L current; tar -czf backups/$ID.tar.gz -C current .; readlink current > backups/$ID.previous; unzip -t incoming/$ID.zip >/dev/null; mkdir releases/$ID; unzip -q incoming/$ID.zip -d releases/$ID; test -f releases/$ID/index.php; ln -s releases/$ID current.next; mv -Tf current.next current"
if ! curl --fail --silent --show-error --max-time 20 "$SITE_HEALTH_URL" >/dev/null; then
  echo 'Health check failed; attempting automatic rollback' >&2
  "${SSH[@]}" "$REMOTE" "set -eu; cd $DEPLOY_BASE_DIR; ln -s \$(cat backups/$ID.previous) current.rollback; mv -Tf current.rollback current"
  exit 1
fi
echo "Health check passed: $ID"