#!/usr/bin/env bash
set -euo pipefail
: "${DEPLOY_HOST:?Set DEPLOY_HOST}"; : "${DEPLOY_USER:?Set DEPLOY_USER}"; : "${DEPLOY_BASE_DIR:?Set DEPLOY_BASE_DIR}"
: "${DEPLOY_SSH_KEY:?Set DEPLOY_SSH_KEY}"; : "${DEPLOY_KNOWN_HOSTS:?Set DEPLOY_KNOWN_HOSTS}"; : "${SITE_HEALTH_URL:?Set SITE_HEALTH_URL}"
[[ "${CONFIRM_ROLLBACK:-}" == YES ]] || { echo 'Set CONFIRM_ROLLBACK=YES after selecting a known-good release' >&2; exit 2; }
[[ "$DEPLOY_HOST" =~ ^[A-Za-z0-9.-]+$ && "$DEPLOY_USER" =~ ^[A-Za-z0-9._-]+$ && "$DEPLOY_BASE_DIR" =~ ^/[A-Za-z0-9_./-]+$ ]] || exit 2
[[ $# -eq 1 && "$1" =~ ^release-[A-Za-z0-9._+-]+-[0-9]{8}T[0-9]{6}Z$ ]] || { echo 'Usage: rollback-website.sh RELEASE_DIRECTORY' >&2; exit 2; }
PORT="${DEPLOY_PORT:-22}"; [[ "$PORT" =~ ^[0-9]{1,5}$ ]] || exit 2
SSH=(ssh -i "$DEPLOY_SSH_KEY" -p "$PORT" -o BatchMode=yes -o IdentitiesOnly=yes -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$DEPLOY_KNOWN_HOSTS")
REMOTE="$DEPLOY_USER@$DEPLOY_HOST"
"${SSH[@]}" "$REMOTE" "set -eu; cd $DEPLOY_BASE_DIR; test -f releases/$1/index.php; ln -s releases/$1 current.rollback; mv -Tf current.rollback current"
curl --fail --silent --show-error --max-time 20 "$SITE_HEALTH_URL" >/dev/null
echo "Rollback health check passed: $1"