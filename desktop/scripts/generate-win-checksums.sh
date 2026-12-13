#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
RELEASE_DIR="${DESKTOP_DIR}/release"

if [[ ! -d "${RELEASE_DIR}" ]]; then
  echo "ERROR: Release directory ${RELEASE_DIR} does not exist." >&2
  exit 1
fi

cd "${RELEASE_DIR}"
shopt -s nullglob
FILES=(SilentBrowser-*.exe)
shopt -u nullglob

if [[ ${#FILES[@]} -eq 0 ]]; then
  echo "No Windows installer/portable executables found in ${RELEASE_DIR}." >&2
  exit 0
fi

if command -v sha256sum >/dev/null 2>&1; then
  sha256sum "${FILES[@]}" > SHA256SUMS.txt
elif command -v shasum >/dev/null 2>&1; then
  shasum -a 256 "${FILES[@]}" > SHA256SUMS.txt
else
  echo "ERROR: Neither sha256sum nor shasum is installed." >&2
  exit 1
fi

echo "Generated ${RELEASE_DIR}/SHA256SUMS.txt:"
cat SHA256SUMS.txt
