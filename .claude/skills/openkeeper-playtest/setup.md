# Playtest setup, live view, clean up and UI control

Part of [openkeeper-playtest](SKILL.md).

## Setup: checkout and assets

Needs on Linux or WSL: `xvfb`, `xdotool`, `imagemagick`, `python3`; optional `ffmpeg` (smooth stream), `x11vnc` and `novnc` (noVNC). JDK 25 for Gradle (`JAVA_HOME`). The DK2 data must be there and the assets converted (start the game once). Under WSL the settings file `~/.OpenKeeper/openkeeper.properties` needs `X11PlatformPreferred(bool)=true`.

- One playtest at a time. Do not build or run in a checkout somebody is working in; use a separate worktree with its own `openkeeper.properties`.
- A second checkout can share converted assets through a symlink `assets/Converted`. `live-start.sh` then refuses to start if `ModelsVersion` in `openkeeper.properties` differs from `MODELS(n, …)` in `AssetsConverter.java`: the game would reconvert through the link into the shared copy.
- Back up `~/.OpenKeeper/openkeeper.properties` and `~/.OpenKeeper/saves` before the run.

## Setup: start and live view

`live-start.sh [checkout] [level] [display]` (checkout: default the one the script is in) starts:
- Xvfb and the game via `./gradlew runWithMcp -PmcpPort=7345 "-PgameArgs=-level <level>"` (`OK_MCP_PORT` changes the port, `OK_GAME_ARGS` the game's arguments);
- game sound ON, on the user's speakers (noVNC has no audio). `OK_MUTE=1` for hidden checks;
- the live page **http://localhost:8765** (stream, step log on the right);
- if installed, noVNC at **http://localhost:6080/vnc.html?autoconnect=1&view_only=1&resize=scale**.

Logs, step log, recordings and PIDs are under `OK_WORKDIR` (default `~/.OpenKeeper/playtest`).

If a leftover of an earlier playtest holds a port, stop it (PIDs in `<OK_WORKDIR>/live/pids`); if something else holds it, report that. **Tell the user the link** before playing (a subagent sends it to its caller once the level has loaded).

Smooth? `scripts/fps.sh [display] [seconds]` (defaults `:97` and 10) grabs the display read-only and prints how many different pictures per second it shows.

Stream (`scripts/live-server.py`): variables `OK_STREAM_FPS` (15), `OK_STREAM_WIDTH` (1280), `OK_STREAM_Q` (7, lower = better), `OK_STREAM_RETRY` (5 s), `OK_STREAM=0` (off). Without ffmpeg the page shows about 3 screenshots a second. A test setup beside a running one: `OK_LIVE=<dir> OK_PORT=<port> OK_VNC=0` (`OK_LIVE` for `live-stop.sh` too).

**Recording** (off): `OK_RECORD=1` writes MP4 to `<OK_WORKDIR>/live/rec/<date-time>[-<OK_RECORD_NAME>].mp4` (`OK_RECORD_CRF` 26). Recordings show original game graphics: they stay local, never commit, upload or attach them, and delete them when the playtest is done.

## End and clean up (mandatory)

1. Quit through the menu if possible, then `bash scripts/live-stop.sh [checkout]`. It stops only the processes of this playtest. **Never** `./gradlew --stop` (kills other builds' daemons).
2. Restore the two backups.
3. Remove only a worktree this run created.
4. Delete recordings the user does not want.

## UI control (`hybrid` and `ui` only)

- `source scripts/okdrive.sh` gives `move`, `click`, `rclick`, `key`, `wheel`, `shot`, `step`, `glog`, `wait_game`. Leave about 1.5 s between actions so a human can follow. Check each result with a screenshot or the log (e.g. `Added task Dig tile`).
- **Dropping from the hand is a RIGHT click**; a left click selects or digs. With a room, door or trap selected, the first right click only cancels that mode.
- An imp in the hand shows a white skull at the pointer: that is normal. A drop ban is the red circle with a slash on a red tile.
- Do not press Esc: it can open the Options menu ("Continue Game" closes it).
- Why Xvfb and not the WSLg window (`:0`): world clicks fail there, because XWayland ignores synthetic pointer motion. `okdrive.sh` jiggles 1 px before each click. The pointer in noVNC is the viewer's own and controls nothing (start x11vnc with `-nobell`).
- Black flickering walls and violet tiles mean wrong model versions, not a game bug.
