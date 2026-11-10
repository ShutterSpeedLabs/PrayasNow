#!/usr/bin/env bash
#
# PrayasNow Qt Admin Tool — standalone launcher
#
# Runs the PyQt6 desktop GUI for authoring, editing, deleting and bulk-importing
# PrayasNow questions to Firestore (Firebase Auth + Firestore REST).
#
# Usage:
#   ./run.sh
#
# Requirements (install once):
#   pip install PyQt6 requests
#

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

# Prefer a venv if present, otherwise use system python
if [ -d ".venv" ]; then
    source .venv/bin/activate
fi

# Ensure PyQt6 is available
if ! python3 -c "import PyQt6" 2>/dev/null; then
    echo "PyQt6 not found. Installing requirements..."
    pip install -r requirements.txt
fi

echo "Starting PrayasNow Admin Tool..."
python3 main.py "$@"
