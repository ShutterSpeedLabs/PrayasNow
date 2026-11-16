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
      # The quota is per Pacific calendar day, so the next reset is the next midnight in
      # America/Los_Angeles -- computed there, not in UTC, because the offset changes with
      # daylight saving (midnight PDT is 07:00 UTC, midnight PST is 08:00 UTC).
      now=$(date -u +%s)
      today=$(TZ=America/Los_Angeles date -d "today 00:03" +%s)
      tomorrow=$(TZ=America/Los_Angeles date -d "tomorrow 00:03" +%s)
      if [ "$today" -gt "$now" ]; then next=$today; else next=$tomorrow; fi
      echo "$(date -u +%FT%TZ) quota reached; sleeping $(((next - now) / 60)) min until the next reset"
      sleep $((next - now))
      ;;
    *)
      echo "$(date -u +%FT%TZ) publish_all failed with status $status; exiting"
      exit "$status"
      ;;
  esac
done