#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${RELEASE_TAG:?RELEASE_TAG is required}"
PICO_RELEASE_VERSION="$(tr -d '\r\n' < VERSION)"
if [ "$RELEASE_TAG" != "v$PICO_RELEASE_VERSION" ]; then
  echo 'The release tag must match VERSION.' >&2
  exit 1
fi
python3 scripts/release_checksums.py release-assets
PICO_RELEASE_NOTES="docs/releases/$PICO_RELEASE_VERSION.md"
if [ ! -f "$PICO_RELEASE_NOTES" ]; then
  echo 'Release notes are missing.' >&2
  exit 1
fi
PICO_RELEASE_FILES=(release-assets/PICO-Tuner.apk release-assets/PICO-Tuner-Windows-x64.zip release-assets/PICO-Tuner-Linux-x64.zip release-assets/SHA256SUMS.txt)
PICO_EXISTING_DRAFT="$(gh release view "$RELEASE_TAG" --json isDraft --jq .isDraft 2>/dev/null || true)"
if [ "$PICO_EXISTING_DRAFT" = false ]; then
  echo 'The release is already published; leaving existing assets unchanged.'
  exit 0
elif [ "$PICO_EXISTING_DRAFT" = true ]; then
  gh release upload "$RELEASE_TAG" "${PICO_RELEASE_FILES[@]}" --clobber
else
  gh release create "$RELEASE_TAG" "${PICO_RELEASE_FILES[@]}" --verify-tag --draft \
    --title "$PICO_RELEASE_VERSION" --notes-file "$PICO_RELEASE_NOTES"
fi
PICO_PRERELEASE=false
if [[ "$PICO_RELEASE_VERSION" == *-* ]]; then PICO_PRERELEASE=true; fi
gh release edit "$RELEASE_TAG" --draft=false --prerelease="$PICO_PRERELEASE" \
  --title "$PICO_RELEASE_VERSION" --notes-file "$PICO_RELEASE_NOTES"
