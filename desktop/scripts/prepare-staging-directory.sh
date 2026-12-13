#!/usr/bin/env bash
set -euo pipefail

# Stage compiled desktop application artifacts, licenses, docs, native addons,
# and preprocess installer/installer.xml.in -> staging/installer.xml.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DESKTOP_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
REPO_ROOT="$(cd "${DESKTOP_DIR}/.." && pwd)"

ARCH="${TARGET_ARCH:-x64}"
STAGING_ROOT="${DESKTOP_DIR}/staging"
STAGE_DIR="${STAGING_ROOT}/${ARCH}"
OUTPUT_DIR="${DESKTOP_DIR}/release"
TEMPLATE_PATH="${DESKTOP_DIR}/installer/installer.xml.in"
RENDERED_XML="${STAGING_ROOT}/installer.xml"

if [[ ! -d "${DESKTOP_DIR}/dist" ]]; then
  echo "ERROR: ${DESKTOP_DIR}/dist does not exist. Run 'npm run build' in desktop/ first." >&2
  exit 1
fi

APP_VERSION="$(node -e "const pkg = require('${DESKTOP_DIR}/package.json'); process.stdout.write(pkg.version || '0.0.8');")"
PRODUCT_NAME="Silent Browser"
SHORT_NAME="silent-browser"
APP_ID="online.silentbot.browser"
PUBLISHER="Silent Bot LLC"

rm -rf "${STAGE_DIR}"
mkdir -p "${STAGE_DIR}/app" "${STAGE_DIR}/resources" "${STAGE_DIR}/licenses" "${STAGE_DIR}/docs" "${STAGE_DIR}/native" "${OUTPUT_DIR}"

# 1. Stage compiled Electron application bundles & manifest
cp -R "${DESKTOP_DIR}/dist/." "${STAGE_DIR}/app/"
cp "${DESKTOP_DIR}/package.json" "${STAGE_DIR}/app/package.json"

# Copy prebuilt native addons (e.g., better-sqlite3.node) when present
if [[ -d "${DESKTOP_DIR}/node_modules/better-sqlite3/build/Release" ]]; then
  find "${DESKTOP_DIR}/node_modules/better-sqlite3/build/Release" -maxdepth 2 -type f \( -name "*.node" -o -name "*.dll" \) -exec cp {} "${STAGE_DIR}/native/" \;
fi

# Optionally stage vcpkg windows runtime DLLs if VCPKG_ROOT is populated on Windows
VCPKG_TRIPLET="x64-windows"
if [[ "${ARCH}" == "ia32" || "${ARCH}" == "x86" ]]; then
  VCPKG_TRIPLET="x86-windows"
fi
if [[ -n "${VCPKG_ROOT:-}" && -d "${VCPKG_ROOT}/installed/${VCPKG_TRIPLET}/bin" ]]; then
  find "${VCPKG_ROOT}/installed/${VCPKG_TRIPLET}/bin" -maxdepth 1 -type f -name "*.dll" -exec cp {} "${STAGE_DIR}/native/" \;
fi

# 2. Stage icons & resources
if [[ -d "${DESKTOP_DIR}/resources" ]]; then
  cp -R "${DESKTOP_DIR}/resources/." "${STAGE_DIR}/resources/"
fi

# 3. Stage licenses and documentation
for candidate in "${REPO_ROOT}/LICENSE" "${REPO_ROOT}/LICENSE.txt" "${DESKTOP_DIR}/LICENSE"; do
  if [[ -f "${candidate}" ]]; then
    cp "${candidate}" "${STAGE_DIR}/licenses/"
  fi
done
if [[ ! -f "${STAGE_DIR}/licenses/LICENSE.txt" ]]; then
  cat > "${STAGE_DIR}/licenses/LICENSE.txt" <<LICENSE_EOF
Silent Browser Desktop v${APP_VERSION}
Copyright (C) 2023-2026 Silent Bot LLC
Licensed under GNU General Public License v3.0 (GPL-3.0).
https://silentbrowser.silentbot.online/
LICENSE_EOF
fi

cp "${DESKTOP_DIR}/README.md" "${STAGE_DIR}/docs/README.md"

ICON_PATH="${STAGE_DIR}/resources/icon.ico"
LICENSE_PATH="${STAGE_DIR}/licenses/LICENSE.txt"

# 4. Fill in placeholders from installer.xml.in -> staging/installer.xml
if [[ ! -f "${TEMPLATE_PATH}" ]]; then
  echo "ERROR: Missing template at ${TEMPLATE_PATH}" >&2
  exit 1
fi

escape_sed() {
  printf '%s' "$1" | sed -e 's/[\/&]/\\&/g'
}

sed \
  -e "s/@SHORT_NAME@/$(escape_sed "${SHORT_NAME}")/g" \
  -e "s/@PRODUCT_NAME@/$(escape_sed "${PRODUCT_NAME}")/g" \
  -e "s/@APP_VERSION@/$(escape_sed "${APP_VERSION}")/g" \
  -e "s/@PUBLISHER@/$(escape_sed "${PUBLISHER}")/g" \
  -e "s/@APP_ID@/$(escape_sed "${APP_ID}")/g" \
  -e "s/@ARCH@/$(escape_sed "${ARCH}")/g" \
  -e "s/@STAGING_DIR@/$(escape_sed "${STAGE_DIR}")/g" \
  -e "s/@OUTPUT_DIR@/$(escape_sed "${OUTPUT_DIR}")/g" \
  -e "s/@ICON_PATH@/$(escape_sed "${ICON_PATH}")/g" \
  -e "s/@LICENSE_PATH@/$(escape_sed "${LICENSE_PATH}")/g" \
  "${TEMPLATE_PATH}" > "${RENDERED_XML}"

echo "Staged ${PRODUCT_NAME} v${APP_VERSION} (${ARCH}) into ${STAGE_DIR}"
echo "Generated installer descriptor at ${RENDERED_XML}"
