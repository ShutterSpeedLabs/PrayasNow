#!/usr/bin/env bash
#
# Runs publish_all.sh once a day, at the moment Firestore's write quota resets.
#
# The quota is per Pacific calendar day, so it resets at 00:00 America/Los_Angeles, which
# is 08:00 UTC for most of the year. The run starts a few minutes after that, so a full
# 20,000-write budget is available.
#
# Stops on its own when every pack is published, or on a real error. Safe to re-run: each
# pass resumes, so a missed day costs nothing but time.
set -uo pipefail
cd "$(dirname "$0")/.."

echo "$(date -u +%FT%TZ) publish_daily started (pid $$)"

while true; do
  bash scripts/publish_all.sh
  status=$?

  case "$status" in
    0)
      echo "$(date -u +%FT%TZ) every pack is published; exiting"
      exit 0
      ;;
    2)
      now=$(date -u +%s)
      next=$(TZ=UTC date -d "tomorrow 08:03" +%s)
      if [ "$next" -le "$now" ]; then
        next=$((next + 86400))
      fi
      echo "$(date -u +%FT%TZ) quota reached; sleeping $(((next - now) / 60)) min until the next reset"
      sleep $((next - now))
      ;;
    *)
      echo "$(date -u +%FT%TZ) publish_all failed with status $status; exiting"
      exit "$status"
      ;;
  esac
done