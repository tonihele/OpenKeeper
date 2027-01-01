#!/bin/bash
# okdrive.sh - mouse/keyboard driver for OpenKeeper playtests (WSL, X11/Xvfb).
# Usage (inside WSL):  export OK_DISPLAY=:97 OK_SHOTDIR=/path/for/shots OK_STEPLOG=/path/play-log.md
#                      source okdrive.sh ; click 300 300 ; shot play-01 ; step "t?" "dig gold" "need money"
#   move X Y        absolute move (synced) plus a 1-px jiggle so the game sees a real motion event
#   click [X Y]     left button: down, 250 ms, up
#   rclick [X Y]    right button
#   key NAME        xdotool key (Escape, space, F1, ...)
#   wheel up|down N scroll wheel N steps
#   shot NAME       full-screen PNG to $OK_SHOTDIR/NAME.png
#   step T WHAT WHY one step-log line "HH:MM:SS | T | WHAT | WHY" to $OK_STEPLOG and the live page
#   glog [N]        last N log lines of the game without stack frames
#   wait_game       block until the OpenKeeper window exists
# Why the jiggle: the world hover (PlayerInteractionState, onMouseMotionEvent) only takes the
# position from real motion events. Plain xdotool works on Xvfb. On WSLg (:0) it does NOT:
# XWayland ignores synthetic pointer motion, so world clicks never land there.
export DISPLAY=${OK_DISPLAY:-:97}
OK_WORKDIR=${OK_WORKDIR:-$HOME/.OpenKeeper/playtest}
OK_SHOTDIR=${OK_SHOTDIR:-$OK_WORKDIR/shots}
OK_STEPLOG=${OK_STEPLOG:-$OK_SHOTDIR/play-log.md}
OK_LIVE=${OK_LIVE:-$OK_WORKDIR/live}
OK_GAMELOG=${OK_GAMELOG:-$OK_WORKDIR/play.log}
mkdir -p "$OK_SHOTDIR"
move()   { xdotool mousemove --sync $(($1-1)) $(($2-1)); xdotool mousemove --sync "$1" "$2"; sleep 0.3; }
click()  { [ -n "$1" ] && move "$1" "$2"; xdotool mousedown 1; sleep 0.25; xdotool mouseup 1; sleep 0.5; }
rclick() { [ -n "$1" ] && move "$1" "$2"; xdotool mousedown 3; sleep 0.25; xdotool mouseup 3; sleep 0.5; }
key()    { xdotool key "$1"; sleep 0.3; }
wheel()  { b=5; [ "$1" = up ] && b=4; xdotool click --repeat "${2:-1}" --delay 80 $b; }
shot()   { import -window root "$OK_SHOTDIR/$1.png" && echo "$OK_SHOTDIR/$1.png"; }
step()   { l="$(date +%H:%M:%S) | $1 | $2 | $3"; echo "$l" >> "$OK_STEPLOG"; [ -d "$OK_LIVE" ] && ! [ "$OK_STEPLOG" -ef "$OK_LIVE/steps.txt" ] && echo "$l" >> "$OK_LIVE/steps.txt"; }
glog()   { grep -v "^\s*at " "$OK_GAMELOG" | tail -"${1:-8}" | cut -c1-200; }
wait_game() { until xwininfo -root -tree | grep -q '"OpenKeeper"'; do sleep 2; done; }
