#!/usr/bin/env bash
#
# Publishes every PYQ pack, resuming where the previous run stopped.
#
# Firestore's free (Spark) plan allows 20,000 writes per day, shared with the app's own
# writes. A run that hits the limit is not a failure to retry blindly: the writes already
# committed are durable, so the next run picks up from there.
#
# Exit codes: 0 = every pack published, 2 = stopped at the daily quota, 1 = real error.
set -uo pipefail
cd "$(dirname "$0")/.."

LOG_DIR="logs"
mkdir -p "$LOG_DIR"
LOG="$LOG_DIR/publish-$(date -u +%Y-%m-%dT%H%M%SZ).log"

# Smallest first, and Selection Post first of all: it is the pack already half-published,
# so it is the one the app is currently showing short. The rest are in ascending size so
# each day lands as many complete exams as possible before the quota runs out.
PACKS=(
  content_packs/ssc-selection-post.json
  content_packs/ssc-cpo.json
  content_packs/ssc-stenographer.json
  content_packs/ssc-cgl.json
  content_packs/ssc-mts.json
  content_packs/ssc-chsl.json
  content_packs/ssc-gd.json
)

for pack in "${PACKS[@]}"; do
  if [ ! -f "$pack" ]; then
    echo "skip $pack (not built)" | tee -a "$LOG"
    continue
  fi

  echo "=== $(date -u +%FT%TZ) $pack" | tee -a "$LOG"
  output=$(mktemp)
  node scripts/seed_content.js --pack "$pack" --resume >"$output" 2>&1
  status=$?
  tr '\r' '\n' <"$output" | grep -v '^ *$' | tail -4 | tee -a "$LOG"

  if [ "$status" -ne 0 ]; then
    if grep -q "quota reached" "$output"; then
      echo "daily quota reached; stopping. Log: $LOG" | tee -a "$LOG"
      rm -f "$output"
      exit 2
    fi
    echo "FAILED on $pack. Log: $LOG" | tee -a "$LOG"
    rm -f "$output"
    exit 1
  fi
  rm -f "$output"
done

echo "all packs published" | tee -a "$LOG"