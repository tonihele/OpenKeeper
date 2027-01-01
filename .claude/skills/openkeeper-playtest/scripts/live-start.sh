#!/bin/bash
# live-start.sh - start OpenKeeper hidden under Xvfb with live views for the user.
# Usage (Linux or WSL): bash live-start.sh [checkout] [level] [display]
#   e.g. bash live-start.sh . level1 :97
# The checkout defaults to the one this script is in. Logs, PIDs and recordings are under OK_WORKDIR (default ~/.OpenKeeper/playtest).
# Starts: Xvfb, the game (log $OK_WORKDIR/play.log), the live page on :8765 (ffmpeg MJPEG stream, 3-fps screenshot fallback), and, if
# x11vnc + novnc are installed, a view-only noVNC stream on :6080. All PIDs go to $OK_WORKDIR/live/pids.
# OK_GAME_ONLY=1 starts only the game, for viewers that are already up: they and steps.txt stay as they are, and only the
# gradle line of the pids is replaced.
# OK_RECORD=1 also records the display to $LIVE/rec/ (H.264, see SKILL.md "Recording"). Game sound plays through WSLg PulseAudio on the user's speakers (mute in the Windows
# volume mixer); set OK_MUTE=1 for a silent run. Stop everything with live-stop.sh.
set -e
ROOT=$(cd "$(dirname "$(readlink -f "$0")")/../../../.." && pwd -P)
WT=$(cd "${1:-$ROOT}" && pwd -P); LEVEL=${2:-level1}; D=${3:-:97}
OK_WORKDIR=${OK_WORKDIR:-$HOME/.OpenKeeper/playtest}
LIVE=${OK_LIVE:-$OK_WORKDIR/live}   # OK_LIVE, OK_PORT, OK_VNC=0: only for tests beside a running live setup
mkdir -p "$OK_WORKDIR"
mkdir -p "$LIVE"; [ -n "$OK_GAME_ONLY" ] || { rm -f "$LIVE/steps.txt"; : > "$LIVE/steps.txt"; : > "$LIVE/pids"; }
pid() { echo "$1 $2" >> "$LIVE/pids"; }

# assets/Converted: a symlink (shared converted assets) must match this checkout's ModelsVersion, else the game would reconvert into it
A="$WT/assets/Converted"
if [ -L "$A" ]; then
  M=$(sed -n 's/^ *MODELS(\([0-9]*\),.*/\1/p' "$WT/src/main/java/toniarts/openkeeper/tools/convert/AssetsConverter.java" | head -1)
  V=$(sed -n 's/^ModelsVersion(int)=//p' "$WT/openkeeper.properties" 2>/dev/null | head -1)
  [ -n "$M" ] && [ "$M" = "$V" ] || { echo "ModelsVersion mismatch (code ${M:-?}, openkeeper.properties ${V:-missing}): replace the link $A by a copy of the assets"; exit 1; }
elif [ ! -e "$A" ]; then echo "assets/Converted is missing - convert the assets first (start the game once)"; exit 1; fi

if [ -n "$OK_GAME_ONLY" ]; then
  touch "$LIVE/pids"; sed -i '/^gradle /d' "$LIVE/pids"
else

setsid -f Xvfb "$D" -screen 0 1440x900x24 >/dev/null 2>&1; sleep 2
pid xvfb "$(pgrep -f "Xvfb $D" | head -1)"

cat > "$LIVE/index.html" <<'EOL'
<!DOCTYPE html><html><head><meta charset="utf-8"><title>OpenKeeper Playtest live</title>
<style>body{background:#111;color:#ddd;margin:0;display:flex;font-family:monospace}img{width:64vw;flex:none}#i{position:fixed;right:12px;top:8px;font:12px monospace;padding:4px 8px}pre{font-size:12px;white-space:pre-wrap;margin:8px;overflow:auto;height:95vh}</style></head>
<body><img id="f"><button id="i" onclick="fetch('/interrupt',{method:'POST'})">Interrupt agent</button><pre id="s"></pre>
<script>
// Smooth MJPEG from /stream; if the stream is down, poll /frame.jpg (3 fps) and retry the stream.
const f=document.getElementById('f');let mode='',poll=null;
function setMode(m){if(m===mode)return;mode=m;clearInterval(poll);
 if(m==='stream')f.src='/stream?t='+Date.now();
 else{const t=()=>{f.src='/frame.jpg?t='+Date.now()};t();poll=setInterval(t,300)}}
async function chk(){let ok=false;try{ok=(await (await fetch('/status?t='+Date.now())).json()).stream}catch(e){}setMode(ok?'stream':'poll')}
setMode('poll');chk();setInterval(chk,2000);
async function st(){try{const t=await (await fetch('steps.txt?t='+Date.now())).text();document.getElementById('s').textContent=t.trim().split('\n').slice(-40).join('\n')}catch(e){}}
st();setInterval(st,2000);
</script></body></html>
EOL
# One python server: page, /stream (ffmpeg MJPEG), /frame.jpg (3-fps fallback via import). No import loop.
# Env: OK_STREAM_FPS (15), OK_STREAM_WIDTH (1280), OK_STREAM=0 = no stream, fallback only.
cp "$(dirname "$(readlink -f "$0")")/live-server.py" "$LIVE/live-server.py"
rm -f "$LIVE/ffmpeg.pid"
OK_DISPLAY=$D OK_LIVE=$LIVE setsid -f python3 "$LIVE/live-server.py" >"$LIVE/server.log" 2>&1
sleep 2; pid http "$(pgrep -f "$LIVE/live-server.py" | head -1)"
[ -s "$LIVE/ffmpeg.pid" ] && pid ffmpeg "$(cat "$LIVE/ffmpeg.pid")"

if [ "${OK_VNC:-1}" != "0" ] && command -v x11vnc >/dev/null && [ -d /usr/share/novnc ]; then
  env -u WAYLAND_DISPLAY setsid -f x11vnc -display "$D" -viewonly -nobell -shared -forever -nopw -localhost -rfbport 5901 -quiet >"$OK_WORKDIR/x11vnc.log" 2>&1
  sleep 2; pid x11vnc "$(pgrep -f 'x11vnc -display' | head -1)"
  if [ -x /usr/share/novnc/utils/novnc_proxy ]; then
    setsid -f /usr/share/novnc/utils/novnc_proxy --vnc localhost:5901 --listen 6080 >"$OK_WORKDIR/novnc.log" 2>&1
  else
    setsid -f websockify --web /usr/share/novnc 6080 localhost:5901 >"$OK_WORKDIR/novnc.log" 2>&1
  fi
  sleep 3; pid novnc "$(pgrep -f 'novnc_proxy|websockify' | head -1)"
  echo "noVNC: http://localhost:6080/vnc.html?autoconnect=1&view_only=1&resize=scale"
fi
echo "Page:  http://localhost:${OK_PORT:-8765}"
[ "$OK_RECORD" = 1 ] && echo "Recording (local only, never upload): $LIVE/rec/"
fi

cd "$WT"
if [ -n "$OK_MUTE" ]; then export ALSOFT_DRIVERS=null PULSE_SERVER=none; fi
# Playtests always run with the MCP bridge (port OK_MCP_PORT, default 7345); plain `run` has no -mcp and nothing listens.
DISPLAY=$D setsid -f ./gradlew --no-daemon runWithMcp -PmcpPort="${OK_MCP_PORT:-7345}" "-PgameArgs=${OK_GAME_ARGS:--level $LEVEL}" > "$OK_WORKDIR/play.log" 2>&1
sleep 3; pid gradle "$(pgrep -f "$(pwd -P)/gradle/wrapper/gradle-wrapper\.jar.* run" | head -1)"
cat "$LIVE/pids"
