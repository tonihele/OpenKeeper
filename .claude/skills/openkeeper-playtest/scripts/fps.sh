#!/usr/bin/env bash
# How many different pictures per second a display really shows (Linux or WSL; read only, the game is not touched).
#   scripts/fps.sh [display] [seconds]      defaults :97 and 10
# Grabs the display with ffmpeg (x11grab, 60 frames a second asked), compares the frames one by one and prints how
# many frames came and how many of them differ from the one before. Exit 1 with a message if ffmpeg is missing or the
# display cannot be grabbed, 2 for a bad number of seconds.
set -u

display="${1:-:97}"
seconds="${2:-10}"
case "$seconds" in
  ''|*[!0-9]*|0)
    echo "seconds must be a whole number of at least 1, not: $seconds" >&2
    exit 2 ;;
esac
if ! command -v ffmpeg >/dev/null 2>&1; then
  echo "ffmpeg is missing. Install it (sudo apt install ffmpeg), then run this again." >&2
  exit 1
fi

tmp="$(mktemp)" || exit 1
trap 'rm -f "$tmp"' EXIT
limit=$((seconds + 20))  # the grab itself takes the seconds; the rest is start-up

timeout "$limit" ffmpeg -y -hide_banner -loglevel error -f x11grab -framerate 60 -draw_mouse 0 \
  -t "$seconds" -i "$display" -f framemd5 "$tmp"
status=$?
if [ "$status" -ne 0 ]; then
  if [ "$status" -eq 124 ]; then
    reason="no end after $limit s"
  else
    reason="ffmpeg exit $status"
  fi
  echo "cannot grab the display $display ($reason). Is the game running on that display (live-start.sh)?" >&2
  exit 1
fi

# framemd5 lines: stream, frame, timestamp, size, hash. A picture counts as new when its hash differs from the last one.
awk -F', *' -v d="$display" -v s="$seconds" '
  /^#/ { next }
  { frames++; if ($NF != last) { changed++; last = $NF } }
  END {
    if (frames == 0) { print "no frame came from the display " d > "/dev/stderr"; exit 1 }
    printf "display %s: %d frames in %d s, %d different from the one before: about %.1f pictures per second\n",
      d, frames, s, changed, changed / s
  }' "$tmp"
