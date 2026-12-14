#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
VERSION="${1:-}"
OUT="${2:-${TMPDIR:-/tmp}/silent-browser-packages}"
[[ "$VERSION" =~ ^[A-Za-z0-9][A-Za-z0-9._+-]{0,63}$ ]] || { echo 'Usage: package-website.sh VERSION [OUT_DIR]' >&2; exit 2; }
for f in index.php index.html api.php search.php app.js js/theme.js sw.js; do [[ -f "$ROOT/public/$f" ]] || { echo "Missing public/$f" >&2; exit 1; }; done
command -v zip >/dev/null
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
TMP="$(mktemp -d)"; trap 'rm -rf "$TMP"' EXIT
if command -v rsync >/dev/null 2>&1; then
  rsync -a --exclude='.env' --exclude='.env.*' --exclude='*.sql' --exclude='*.log' --exclude='*.bak' --exclude='*.zip' --exclude='deploy-production.sh' --exclude='assets/aistudio/' "$ROOT/public/" "$TMP/site/"
else
  command -v python3 >/dev/null
  python3 - "$ROOT/public" "$TMP/site" <<'PY'
import fnmatch, os, shutil, sys
src, dst = sys.argv[1], sys.argv[2]
def ignore(cur_dir, names):
    rel = os.path.relpath(cur_dir, src)
    ignored = set()
    for n in names:
        r = n if rel == '.' else f"{rel}/{n}"
        if (
            n == '.env' or n.startswith('.env.')
            or fnmatch.fnmatch(n, '*.sql')
            or fnmatch.fnmatch(n, '*.log')
            or fnmatch.fnmatch(n, '*.bak')
            or fnmatch.fnmatch(n, '*.zip')
            or r == 'deploy-production.sh'
            or r == 'assets/aistudio'
        ):
            ignored.add(n)
    return ignored
shutil.copytree(src, dst, ignore=ignore, symlinks=True)
PY
fi
if find "$TMP/site" -type f \( -name '.env*' -o -name '*.sql' -o -name '*.log' -o -name '*.bak' \) | grep -q .; then echo 'Forbidden private file found' >&2; exit 1; fi
ARCHIVE="$OUT/silent-browser-website-$VERSION.zip"
(cd "$TMP/site" && zip -X -qr "$ARCHIVE" .)
sha256sum "$ARCHIVE" > "$ARCHIVE.sha256"
echo "Package: $ARCHIVE"; cat "$ARCHIVE.sha256"