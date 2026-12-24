#!/usr/bin/env bash
# Run from this project after gh auth login and after building a local signed APK.
set -euo pipefail
cd "$(dirname "$0")/.."
PICO_REPO_NAME="${1:-pico4-resolution-tuner}"
PICO_GH_USER="$(gh api user --jq .login)"
if [ ! -f tools/signing.p12 ]; then
  echo 'Build APK first: tools/signing.p12 is required for stable CI signing.' >&2
  exit 1
fi
if [ ! -d .git ]; then
  git init -b main
fi
if ! git rev-parse --verify HEAD >/dev/null 2>&1; then
  git add .
  git commit -m 'Add safe PICO 4 resolution tuner and automated builds'
fi
# Fails if the repository name is already taken; never overwrites an existing repo.
gh repo create "$PICO_GH_USER/$PICO_REPO_NAME" --private --source . --remote origin \
  --description 'PICO 4 resolution profiles: headset APK, Windows/Linux UI and automated builds'
python3 - <<'PY' | gh secret set ANDROID_KEYSTORE_BASE64 --repo "$PICO_GH_USER/$PICO_REPO_NAME"
import base64
from pathlib import Path
print(base64.b64encode(Path('tools/signing.p12').read_bytes()).decode('ascii'))
PY
# Push through the CLI credential helper without changing global Git settings.
PICO_REMOTE_URL="https://github.com/$PICO_GH_USER/$PICO_REPO_NAME.git"
git remote set-url origin "$PICO_REMOTE_URL"
git -c credential.helper= -c 'credential.helper=!gh auth git-credential' push -u origin main
# Verify requested visibility.
gh repo view "$PICO_GH_USER/$PICO_REPO_NAME" --json url,visibility
