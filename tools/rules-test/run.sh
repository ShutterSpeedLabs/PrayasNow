#!/usr/bin/env bash
# Starts the Firestore emulator, runs the rules suite against it, then shuts it down.
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"

if [ ! -d tools/rules-test/node_modules ]; then
  npm --prefix tools/rules-test install
fi

# firebase-tools 15 requires JDK 21+; this project's CI image (and Android builds) use
# JDK 17, so the suite pins the last CLI line that still runs the emulator on 17.
exec npx --yes firebase-tools@13.35.1 emulators:exec \
  --only firestore \
  --project demo-prayasnow \
  "npm --prefix tools/rules-test test"
