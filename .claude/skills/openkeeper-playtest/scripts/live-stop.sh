#!/bin/bash
# live-stop.sh - stop what live-start.sh started (by PID, plus the game JVM of that worktree).
# Usage: bash live-stop.sh [checkout] (default: the one this script is in)
ROOT=$(cd "$(dirname "$(readlink -f "$0")")/../../../.." && pwd -P)
WT=$(cd "${1:-$ROOT}" && pwd -P)
LIVE=${OK_LIVE:-${OK_WORKDIR:-$HOME/.OpenKeeper/playtest}/live}
# ffmpeg first, with SIGINT, so a recording gets finalized
if [ -s "$LIVE/ffmpeg.pid" ]; then
  fp=$(cat "$LIVE/ffmpeg.pid")
  if kill -INT "$fp" 2>/dev/null; then for _ in 1 2 3 4 5 6 7 8 9 10; do kill -0 "$fp" 2>/dev/null || break; sleep 0.5; done; echo "stopped ffmpeg $fp"; fi
fi
pkill -f "$WT/.*OpenKeeper|java.*$WT" 2>/dev/null
[ -f "$LIVE/pids" ] && while read -r name p; do [ -n "$p" ] && kill "$p" 2>/dev/null && echo "stopped $name $p"; done < "$LIVE/pids"
rm -f "$LIVE/pids"
rm -f "$LIVE/ffmpeg.pid"
