#!/usr/bin/env bash
#
# Starts the daily publisher if it is not already running.
#
# Meant for cron (*/30 * * * *): the machine has restarted once mid-import, and a nohup'd
# loop does not survive a reboot. This is idempotent, so running it every half hour costs
# one pgrep and does nothing once the publisher is up.
set -uo pipefail
cd "$(dirname "$0")/.."

mkdir -p logs

# Anchored, because an unanchored pattern also matches the shell running this script.
if pgrep -f '^bash scripts/publish_daily\.sh$' >/dev/null; then
  exit 0
fi

setsid nohup bash scripts/publish_daily.sh >> logs/publish_daily.log 2>&1 < /dev/null &
echo "$(date -u +%FT%TZ) started publish_daily (pid $!)" >> logs/publish_daily.log