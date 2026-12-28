---
name: openkeeper-playtest
description: Let an agent play OpenKeeper on Linux or WSL through the MCP bridge while the user watches live in the browser, keeping a step log. Covers how to play and wait through MCP, the subagent brief, and (at the end) the setup of game, live view and recording. Use when the user wants to watch a playtest, or for an in-game check that needs real clicks.
---

# OpenKeeper playtest

An agent plays the real game hidden under Xvfb. The user watches in the browser and cannot control the game. Setup and clean up are in [setup.md](setup.md).

**Read [mcp-cheatsheet.md](mcp-cheatsheet.md) before the first move:** every tool with its arguments, spells included. What to do in the game and why: [dk2-gameplay](../dk2-gameplay/SKILL.md).

## Play mode

**MCP is always the standard.** The game is always started with `-mcp 7345` and the agent plays and reads through MCP. Playing blind is not allowed.

| Mode | What the agent uses |
|---|---|
| `mcp` (default) | MCP only, no screenshots |
| `hybrid` | MCP reads the state; the UI ("UI control" in [setup.md](setup.md)) only for what the user should see, or what only the UI can do |
| `ui` | "UI control" in [setup.md](setup.md) only. Only if a brief explicitly asks; the bridge still runs |

The headless MCP server (`docs/mcp-world.md`) runs its own world, not the game on screen: it is not a substitute. For headless play: act, then `level_wait` with a condition and `ticks` as the upper limit, no own `level_step` loop.

## Start (do this first)

1. Start the game (see [setup.md](setup.md)): `bash .claude/skills/openkeeper-playtest/scripts/live-start.sh <checkout> <level> :97`.
2. Check the bridge every 5 s: `ss -ltn | grep -q ':7345 ' && echo up`. **If it is not up within 60 s, stop and report**; do not play without it.
   If `level_camera` still answers "the level has not started to show" a minute later, the game may hang on the loading screen while its logic runs: stop it and start again.
3. `python3 .claude/skills/openkeeper-playtest/mcp.py --list` before the first move.
4. **Zoom out completely** (house rule): `level_camera {"zoom":-100}`. Only `zoom`, never `view`: that keeps the normal view.

## Calling the MCP

- Use the ready-made client, don't write your own: `python3 .claude/skills/openkeeper-playtest/mcp.py <tool> '<json args>'` (several `<tool> '<json>'` pairs run in order on one connection; `-` reads lines from stdin). `--list <tool>` shows one tool in full; look there before guessing an argument name. The bridge takes one connection at a time, so let each run end.
- **Short form for reading:** `mcp.py --short …` (with calls or `-`): creatures one line per type and owner (`Imp p3 (2): id tile L level state health/max; …`), the keeper's gold, mana, hand count and result in one line, anything else cut at 500 characters with a mark. Tool errors stay in full. Plain `mcp.py` prints the JSON as before.
- **Every script and shell call of your own gets a time limit** (`timeout 30 …`, `timeout=` in `subprocess.run`): the ticks you wait for / 4 seconds at normal game speed, plus about 15 s. Example: 60 ticks are 60 / 4 = 15 s, so `timeout 30`. While a call hangs the game runs on and you cannot read what the user writes. After a timeout look for the cause, do not just repeat the call.
- **Coordinates:** tiles are `[x, y]`, `x` the column, `y` the row.
- **Think in ticks (house rule).** Plan waits and note log times in ticks (`level_wait` `ticks`). 4 ticks are one game second; at normal speed 60 ticks take about 15 s of real time. Only `timeoutSeconds` and other limits against a hanging call are real time.
- **Pause:** `level_pause` stops the game, `level_resume` goes on. **Actions and `level_wait` are refused while paused**; reading works. So: pause, read and decide, resume, act. Pause while you plan or wait for the user.
- **The hand is last in, first out.** Only the top creature can be dropped; `level_status.hand` lists it top first. `level_drop_all {x, y, fighters?}` drops the whole hand, each on the nearest tile that works; with `fighters: true` a worker on top stops it (`stopped`).
- **Drops:** fighters only on your own claimed land, imps also on unclaimed floor; never on rock, water, lava or a door; no fighter on the middle 3x3 of the Heart. A refusal names the reason and the nearest tile that works: use it.
- **`level_tasks`** flags open tasks: `reachableByIdle`, `reachableByNone`, `noIdleWorker` (all imps busy or in the hand, the task is not broken), `full`.
- **The map is one call:** `level_map` (filters `has: "gold"`, `room`, `owner`, `near`, `buildable`, `claimable`; `details: true` for a small area). `level_tile` is for one single tile, **never in a loop**, and no own scan script. Loose gold on the floor is one call too: `level_loose_gold`, not a tile scan.
- **Flashing targets:** after every speech read `level_status.flashedTiles` (all tiles flashing now). `level_events` kind `flash` shows when a flash starts and stops, `flash_button` the flashing buttons (running game only).
- **`level_available`** lists what you can build and cast. It grows during a level: ask again after a speech, a new objective or finished research; a refused build can work later. Whether something can still come: `dk2-gameplay`, "Which room for what".
- **Camera:** it follows your actions and fights by itself. After the zoom at the start move it (`level_camera`: `x`/`y`, `dx`/`dy`, `follow`, `zoom`) only when the user asks; never verify with screenshots (each image doubles the token cost).

## Waiting

- Wait only with `level_wait`, never with a shell `sleep`, and never poll `level_status` or `level_creatures` in a loop. **Keep one call to about 15 s of real time: 60 ticks at normal speed**; repeat it. `timeoutSeconds: 30` is only the guard against a game that stops ticking.
- It returns early when its condition holds (`untilEvent`, `untilBuildable`, `untilGold`, `untilUntagged`, `untilEnemyNearHeart`), when the user interrupts, or **on its own when we are attacked at home** (`reason: "attack"`; no `untilEvent` is needed for that). Then `level_pause`, decide, `level_resume`, act (see `dk2-gameplay`, "Defence and combat").
- "At home" means: Heart, our creatures, doors, traps or rooms, or enemy fighters on our land. A fight on enemy land does not wake: there, check after each short wait.
- One fight wakes once. It wakes again when an enemy first goes for the Heart (often before the first hit: `heartHealth` can still be full) or the Heart loses a further quarter, the attack moves more than 8 tiles, a new kind or 3 more attackers appear, or after 30 game seconds of quiet. During a fight look yourself (`level_attacks {"targetOwner":3}`, `level_status.heartHealth`).
- `interrupted: true` means the user wants you: pause if needed and read what they wrote. The user's chat reaches you only between two tool calls; they cut a wait with `scripts/interrupt.sh` or the "Interrupt agent" button on the live page.

## I want to … → use …

| I want to | use |
|---|---|
| get the overview | `level_summary {}` |
| see all creatures, compact | `mcp.py --short level_creatures` (filters `owner`, `type`, `state`) |
| see who is getting unhappy and why | `satisfaction` in `level_summary`, then `level_creatures {"state":"close"}` (or `unhappy`, `angry`) |
| know what I can build or cast | `level_available {}` |
| know how many places a room will have | `level_room_forecast {"type":"training room","x1":…,"y1":…,"x2":…,"y2":…}` (before `level_build_room`); built rooms: `roomUse` in `level_summary` |
| build a room as soon as possible | `level_wait {"ticks":60,"timeoutSeconds":30,"untilBuildable":"lair","x1":…,"y1":…,"x2":…,"y2":…}` (repeat; `buildable.missing` says what lacks), then `level_build_room {"type":"lair", same rectangle}` |
| dig a way to a place | `level_dig_path {"toX":…,"toY":…}`, then `level_tag_tiles {"x1":…,"y1":…,"x2":…,"y2":…}` for each rectangle of `tag` |
| thunderbolt an enemy again and again | `level_thunderbolt {"id":…}` (`"mode":"stun"`: keep it down cheaply), then `level_wait`, `level_orders {}`; stop: `level_orders {"cancel":"thunderbolt"}` |
| guard an access with lightning | `level_lightning_guard {"area":[[x,y]],"guardSeconds":600,"reserve":40000}`; see `level_orders {}`, wake: `level_wait {"seconds":60,"untilEvent":"tripwire"}` |
| heal my fighters before the next fight | `level_heal_fighters {}` (most hurt first, at most `maxMana` 50000; without spell or mana to their Lair beds); progress or cancel: `level_orders {}` |
| gather my fighters | `level_gather_fighters {"x":…,"y":…,"guard":2}` (`guard`: how many stay by the Heart) |
| be warned before the Heart is attacked | `level_wait {"ticks":60,"timeoutSeconds":30,"untilEnemyNearHeart":true,"heartDistance":12}` |
| wait for a speech | `level_wait {"ticks":60,"timeoutSeconds":30,"untilEvent":"speech"}` |
| read only new events | `level_events {"after":<lastShown of the last answer>}` |
| cast a spell | `level_cast_spell {"spell":…, "id":…}` or `{"spell":…, "x":…, "y":…}`; Call to Arms: `level_call_to_arms {x, y}` |
| sell a room, door or trap | `level_sell {"x1":…,"y1":…}` (rectangle: also `x2`, `y2`) |
| know why the Portal brings nothing | `level_portal_creatures {}` |
| pick whom to send before an attack (drop only the `group`) | `level_compare_strength {"x":…,"y":…}` |
| check fighters you name | `level_compare_strength {"ids":[…],"x":…,"y":…}` |
| pay or feed creatures where they stand | `level_drop_gold {"all":true}`, `level_drop_chicken {"all":true}` (or `id`, or `x, y`; gold on a tile needs `amount`) |
| put a creature to work | `level_pick_up {"id":…}`, `level_drop {"id":…,"x":…,"y":…}` into the room; better both in one call: `level_move_creature {"id":…,"x":…,"y":…}` (or `ids`) |
| save or imprison a knocked-out creature | `level_creatures {"state":"unconscious"}`, pick up an imp and drop it on our land within 2 tiles of the body |

## Game end

- Check `level_status.result` (`{ended, won}`) after every wait, and the `end` event of `level_events`.
- With `-level` the game exits after a **win** and the bridge closes: connection errors (or "no game listens") are then expected. It waits at most 30 s until you have read the result once. A loss does not exit.
- **Never end the playtest on your own.** If you are stuck, or the level has ended, `level_pause` (if the game is still up) and ask the user what to do.

## Step log and bugs

- **Step log, mandatory:** one line per action: `HH:MM:SS | game time/tick | what | why (a few words)`. It goes to `$OK_STEPLOG` and onto the live page (`step` of `okdrive.sh`). Write `t?` if the time is not known.
- **The right side of http://localhost:8765 must always show what you are doing (house rule).** The page reads `<OK_WORKDIR>/live/steps.txt` (default `~/.OpenKeeper/playtest/live/steps.txt`), not your own log. So right after the start, before the first move, create your log and link it once: `ln -sfn <absolute path of your step log> ~/.OpenKeeper/playtest/live/steps.txt`; check with `curl -s http://localhost:8765/steps.txt | tail -3`. From then on every log line shows up by itself. Write the line when you act, not in batches afterwards, in short plain words; also log when you pause, wait long or change the plan.
- **Bugs:** fix nothing. Collect per bug: step, expected, happened, log line, screenshot if there is one, clear or unclear, and report them.

## Running it as a subagent

The brief gives the agent:
- the play mode (default `mcp`);
- the checkout to run (default: the current one) and the cleanup duty (see "End and clean up" in [setup.md](setup.md));
- the level, the goal and the situation;
- the **level script facts** (house rule): whoever writes the brief reads the level script first and names the time limit, when and where raids come, what triggers them or stops them, and every way to lose. Mark them as read from the script. Leave them out only for a fair test without inside knowledge;
- **no time limit**: the agent never ends on its own; if stuck it pauses and asks the user;
- the **live log duty**: link the step log to the live page before the first move and keep it up to date (see "Step log and bugs");
- the report: what was played, what worked, anomalies with log line, the step log path, what was not possible;
- the **scan report**, mandatory: whoever scanned tiles (several `level_tile` calls or an own script) names the area, number of calls, question, and why `level_map` or another tool did not answer it; else "no scans". It shows us gaps in the tools;
- the **script report**, mandatory (house rule): whether the agent wrote own scripts, and for each its name, what it did and why, that is which tool was missing or too clumsy; else "no scripts". It shows us gaps too;
- the rule to commit, push and comment nothing.

A small model at low effort is usually enough; use another one if the user names it. **The report is due, but it does not end the playtest:** when the level is won or lost, or when asked, the agent sends the full report to its caller as a message and stays reachable. A final message ends the agent, so it comes only after the user has said the playtest is over.

## Setup, stream, clean up, UI control

All in [setup.md](setup.md). Whoever starts or ends the game reads it; a player whose game already runs does not need it.
