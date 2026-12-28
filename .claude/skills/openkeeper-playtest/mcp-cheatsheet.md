# OpenKeeper MCP cheat sheet (running game, bridge)

Playtest procedure and modes: see [SKILL.md](SKILL.md) in this folder.

## Tools and their arguments (running game)

`[x]` is optional. `mcp.py --list <tool>` shows the full description.

| Tool | Arguments |
|---|---|
| `level_summary`, `level_status`, `level_research`, `level_available`, `level_portal_creatures` | none |
| `level_creatures` | `[owner] [type] [state] [idle] [short] [x1 y1 x2 y2]` |
| `level_map` | `[terrain] [has] [room] [owner] [tagged] [flashed] [damaged] [diggable] [buildable] [claimable] [near] [radius] [limit] [countOnly] [details] [x1 y1 x2 y2]` |
| `level_loose_gold` | `[owner] [near] [radius] [limit] [countOnly] [x1 y1 x2 y2]` |
| `level_boxes` | none |
| `level_open_box` | `id [target]` |
| `level_tile` | `x y` |
| `level_attacks` | `[targetOwner]` |
| `level_tasks` | `[kind] [limit] [player]` |
| `level_events` | `[after] [kind] [fromTick] [toTick] [limit] [ids]` |
| `level_compare_strength` | `x y [ids] [radius]` |
| `level_can_dig` | `x1 y1 [x2 y2]` |
| `level_dig_path` | `toX toY [x y] [bridges]` |
| `level_line_of_sight` | `x y [id \| toX toY]` |
| `level_tag_tiles` | `x1 y1 x2 y2 [tag]` (`tag:false` untags) |
| `level_room_forecast` | `type x1 y1 x2 y2` (places a room would have, changes nothing) |
| `level_build_room` | `type x1 y1 x2 y2` |
| `level_sell` | `x1 y1 [x2 y2]` |
| `level_pick_up`, `level_slap` | `id` |
| `level_drop` | `id x y` |
| `level_move_creature` | `id` or `ids`, `x y`: pick up and drop in one call |
| `level_drop_all` | `x y [fighters]` |
| `level_drop_gold` | `id`, `all`, or `x y amount` |
| `level_drop_chicken` | `id`, `all`, or `x y [count]` |
| `level_gather_fighters` | `x y [guard] [minHealth]` |
| `level_dismiss` | `id [where]`: loses a creature for good, `portal` (default) or `temple` |
| `level_cast_spell` | `spell` + `id` or `x y`: **every spell but Call to Arms**, also Create Imp and Heal |
| `level_heal_fighters` | `[below] [maxMana] [reserve] [lair] [waitSeconds] [guardSeconds]`: heals hurt fighters, most hurt first |
| `level_thunderbolt` | `id` or `ids` `[mode] [maxMana] [maxBolts] [maxSeconds] [waitSeconds]`: bolts again and again (`spam` or `stun`) |
| `level_lightning_guard` | `area` `guardSeconds` `[mode] [maxMana] [reserve] [onlyInside] [workers] [waitSeconds]`: bolts on whoever trips the wire |
| `level_orders` | `[cancel]`: progress of the standing orders |
| `level_possess` | `id [minHealth] [idleSeconds]`: takes over your creature with Possession (researched, costs mana); it frees itself when hurt, attacked while idle or left alone |
| `level_possessed_walk` | `x y` or `path` `[speed]`: path finding, or exactly the listed tiles |
| `level_possessed_attack` | `target`: follow and hit until defeated |
| `level_possessed_cast` | `spell` `[target]` or `[x y]`: one of its own spells |
| `level_possessed` | `[id] [waitSeconds]`: state, spells, result of the last command |
| `level_release` | `[id]`: back to its own AI |
| `level_call_to_arms` | `x y` |
| `level_cancel_call_to_arms` | none |
| `level_place_door` | `door x y` |
| `level_place_trap` | `trap x y` |
| `level_lock_door` | `x y locked` |
| `level_wait` | `ticks` or `seconds`, `[untilEvent] [untilGold] [untilUntagged] [untilBuildable] [waitForGold] [untilEnemyNearHeart] [heartDistance] [x1 y1 x2 y2] [wakeOnAttack] [timeoutSeconds]` |
| `level_prison_intake` | `x y open` (`open:false`: the Prison takes nobody in) |
| `level_pause`, `level_resume` | none |
| `level_camera` | `[x y] [dx dy] [zoom] [height] [view] [follow] [auto]` |

The reference for the tools is `docs/mcp-world.md` (from the repo root). Look there instead of here for:
- "The running game (the bridge)": "Start the game with the bridge", "Connect a client" (handshake, `BridgeProxy`, `claude mcp add`, the "no game listens" hint), "Tools of the bridge" (one line per tool) and "Good to know" (one connection, the map through `level_map` and never a `level_tile` loop, ticks are game time, the game exits after the end of a level, pause, "no game is running", waking idle imps).
- "Real levels": the arguments and answers of `level_status`, `level_creatures`, `level_map`, `level_loose_gold`, `level_boxes`, `level_open_box`, `level_tile`, `level_attacks`, `level_research`, `level_tasks`, `level_compare_strength`, `level_can_dig`, `level_dig_path`, `level_line_of_sight`, `level_portal_creatures`, `level_available`, `level_events`, `level_tag_tiles`, `level_room_forecast`, `level_build_room`, `level_pick_up`, `level_drop`, `level_move_creature`, `level_drop_gold`, `level_drop_chicken`, `level_drop_all`, `level_gather_fighters`, `level_dismiss`, `level_slap`, `level_call_to_arms`, `level_cancel_call_to_arms`, `level_cast_spell`, `level_heal_fighters`, `level_thunderbolt`, `level_lightning_guard`, `level_orders`, `level_possess`, `level_possessed`, `level_release`, `level_possessed_walk`, `level_possessed_attack`, `level_possessed_cast`, `level_place_door`, `level_place_trap`, `level_sell`, `level_lock_door`, `level_prison_intake`, `level_camera`, `level_pause`, `level_resume` and `level_wait` (including the `level_wait` schema).

- Portal limit: `level_status.portal` has `attracted`, `capacity` and `full`; when `full` is true no new creatures come (claim another Portal, they cannot be built, or lose some creatures). All your Portals share the limit.
- Portal gives nothing, or what a creature needs: `level_portal_creatures` (no arguments).
- What can I build or cast: `level_available` (no arguments). New rooms and spells come during a level (script, research): ask again after a speech, a new objective or finished research. Spells that hurt or heal also give `damage` (Thunderbolt), `damagePerTick` (Inferno) or `healing`; `level_summary.manaPerSecond` `{income, expense}` tells how fast mana comes.
- Heart HP: `level_status` has `heartHealth`/`heartMaxHealth` (the Dungeon Heart object, not the 10000 of a heart tile in `level_tile`, which is the tile's wall strength). `level_attacks` with `{"targetOwner":3}` lists who attacks what of ours (with the target's HP); `level_events` `kind=attack` (or `level_wait` `untilEvent=attack`) gives one event per target per 5 game seconds, `heart: true` when it is the heart. The game itself gives the keeper no heart warning, only a "room under attack" message.
- What happened to a creature: `level_events` `{"ids":[57],"kind":"attack,sound,sound_missing"}` (also one that is dead): attacks on it or by it on us, hurt, fled, died. A knocked out fighter of ours is a `knockout` event (in the plain log too): `level_wait` `untilEvent=knockout` to fetch it in time.
- Idle imps: `level_tasks` lists the keeper's open tasks, the idle workers and per task `reachableBy` (the game's own `Task.isReachable`) with the flag `reachableByIdle` (an idle imp could take it but has not: look at the imp) or `reachableByNone` (nobody can get there: map or tagging, not an imp bug). It does path finding, so call it on demand with `kind`/`limit`.

- Before an attack: `level_compare_strength` `{"x":..,"y":..}` proposes the smallest `group` of fit fighters that is enough against the enemies seen there (angry and very hungry ones are left out): drop only those. With `ids` it judges the fighters you name (`verdict`). Abilities, traps and unseen enemies are not counted.
- Before tagging something far away: `level_can_dig` `{"x1":..,"y1":..,"x2":..,"y2":..}` says what an imp can dig now, what only after the others, and why not the rest.
- Way to a place: `level_dig_path` `{"toX":..,"toY":..}` (from our land; `x`,`y` for another start) names what to dig and claim; each rectangle of `tag` is a `level_tag_tiles` call. It tags nothing; water, lava and rock in the way are named. With `bridges:true` it plans over water and lava too: do the `path` entries in order (`dig`, `claim`, `bridge` with room type and gold).
- Fighters to one place: `level_gather_fighters` `{"x":..,"y":..}` (optional `minHealth` percent, `guard` = how many stay by the Heart) picks up and drops all fit ones; `leftOut` and `refused` say who did not go.
- Ranged fighters: `level_line_of_sight` `{"x":..,"y":..,"id":..}` (or `toX`,`toY`) says whether the line from a drop tile is free.

- Room: `level_wait` `{"ticks":60,"untilBuildable":"lair","x1":..,"y1":..,"x2":..,"y2":..}` waits until every tile can take the room and the gold is there (`waitForGold:false` for the tiles only), then `level_build_room`. `buildable.missing` says what is still missing; `reason: "impossible"` or a tool error: pick other tiles. `level_build_room` answers `tilesOrdered` (queued, not yet built).
- Headless: act, then `level_wait` with a condition and `ticks` as the upper limit, no own `level_step` loop.
- Waiting: `level_wait` has `untilEvent`, `untilGold`, `untilUntagged`, `untilBuildable`, `untilEnemyNearHeart` (with `heartDistance`, default 12: enemies seen near our Heart, before the attack) and wakes on attacks by itself (again when the heart loses a further quarter). `level_creatures` has type, level, health, maxHealth, state (a dead creature has `health: 0` and `maxHealth`/`state` `null`, so guard those two in scripts), but no damage or range values.

Where the doc and the tool schema in the code (`src/mcp/java/toniarts/openkeeper/mcp/`) differ, the schema wins.

The tools are declared once in `ToolRegistry` (`level_status`, `level_summary`, `level_creatures`, `level_map`, `level_loose_gold`, `level_boxes`, `level_tile`, `level_attacks`, `level_research`, `level_tasks`, `level_compare_strength`, `level_can_dig`, `level_dig_path`, `level_line_of_sight`, `level_portal_creatures`, `level_available`, `level_room_forecast`, `level_tag_tiles`, `level_build_room`, `level_pick_up`, `level_drop`, `level_move_creature`, `level_open_box`, `level_drop_gold`, `level_drop_chicken`, `level_drop_all`, `level_gather_fighters`, `level_dismiss`, `level_slap`, `level_camera`, `level_pause`, `level_resume`, `level_call_to_arms`, `level_cancel_call_to_arms`, `level_cast_spell`, `level_place_door`, `level_place_trap`, `level_sell`, `level_lock_door`, `level_prison_intake`, `level_wait`, `level_events`, `level_heal_fighters`, `level_thunderbolt`, `level_lightning_guard`, `level_orders`, `level_possess`, `level_possessed`, `level_release`, `level_possessed_walk`, `level_possessed_attack`, `level_possessed_cast` in the running game, in that order), and the tool table in `docs/mcp-world.md` is derived from it. A refused action answers with the reason of the game's own validator. How to add a tool: "Adding a tool" in `docs/mcp-world.md`.

## Start
- Start the game with the bridge: `./gradlew runWithMcp -PmcpPort=7345 -PgameArgs="-level level1"` (port 7345 is the default).
- Camera: zoom out once at the start (`level_camera {"zoom":-100}`, see "Start" in SKILL.md), then don't move it. It glides by itself to your actions and to fights (on by default). Only when the user asks: `level_camera` with `x`/`y`, `dx`/`dy` (relative tiles, `dy:-3` is north) or `follow`.
- Zoom: to zoom out use only `zoom` (steps, negative out) or `height`; that keeps the normal view (`GAME`). `view` changes the angle (`OVERHEAD` straight down, `FAR` oblique), stays until switched back: only when the user asks.

## Orientation
- Call `level_summary` first instead of `level_status` + `level_creatures` + `level_attacks`; filter `level_creatures` (`type`, `state`, `idle`, area, `short`) when you need ids.
- Mood: `level_summary.satisfaction` `{angry, unhappy, close: {n, hunger, lair, work, pay, other, general}}` is left out while all fighters are content. Your fighters in `level_creatures` have `satisfaction` (`normal`, `unhappy`, `angry`) and `anger` (percent of the unhappy threshold, reasons from 50 % up); `state` also takes `angry` and `close`.
- Every `level_wait` ends by itself with `reason: "attack"` and an `attack` block when we are attacked at home.

## Map
- `level_map {}`: overview, one character per tile with a legend (rectangle with `x1`..`y2`). At level start for room planning.
- Filters (all must hold): `terrain`, `has` (`gold`, `gems`, `trap`, `door`, `room`), `room`, `owner` (`me`, `enemy`, `neutral`), `tagged`, `flashed`, `damaged`, `diggable`, `buildable`, `claimable`, `near` [x, y] with `radius`, `limit`, `countOnly`. Hits are groups with `rects` for `level_tag_tiles` / `level_build_room`. Gold: `{"has":"gold","near":[x,y]}`.
- Something fails: `{"x1":..,"y1":..,"x2":..,"y2":..,"details":true}` (at most 100 tiles).
- Loose gold on the floor: `level_loose_gold {}` (amount, tile, `reachable`, `workersFetch`), never scan tiles for it.
- Mystery boxes: `level_boxes {}` (only boxes you can see), then `level_open_box {id}` once its tile is yours. Kill Creatures: add `target`, an enemy creature id.
- `level_tile` is only for one single tile, never in a loop. A scan you still did goes into the final report (see `SKILL.md`).
## Client
Run on Linux or WSL, from the repo root: `python3 .claude/skills/openkeeper-playtest/mcp.py level_status '{}' level_creatures '{"owner":3}'` (several calls, one connection; `MCP_PORT` changes the port; exit code 1 on a tool error, which prints `[isError]`, 2 if no game listens).
`mcp.py --list` shows all tools with their arguments, `mcp.py --list level_drop` one tool in full. `mcp.py --short <calls>` (or `-` for stdin) gives a short form to read by eye: creatures one line each, the keeper's gold, mana, hand count and result in one line, anything else cut at 500 characters; tool errors stay in full. `scripts/fps.sh [display] [seconds]` (Linux or WSL, defaults `:97` and 10) prints how many different pictures per second a display shows; read only, it fails with a message if ffmpeg is missing or the display cannot be grabbed. Use `mcp.py` instead of writing a client; wait with `level_wait`, not with a polling loop and never with a shell `sleep`, in chunks of about 15 s of real time (`ticks: 60` at normal speed; `timeoutSeconds: 30` as the guard). The user can cut a running `level_wait` from outside with `scripts/interrupt.sh` (flag file `~/.OpenKeeper/mcp-interrupt`, env `OPENKEEPER_MCP_INTERRUPT`) or the live page button; the answer then has `interrupted: true`. Never end on your own: at the level's end or when stuck, `level_pause` and ask the user.

## Claude Code as a real MCP server
`BridgeProxy` only copies stdin/stdout to the bridge port. It needs no build output other than `build/classes/java/mcp`; the class files are Java 25, so use a JDK 25 `java`:
```
claude mcp add openkeeper-game -- <jdk25>/bin/java -cp <checkout>/build/classes/java/mcp toniarts.openkeeper.mcp.BridgeProxy 7345
```
Start the game first (`runWithMcp`); without it the proxy exits with "no game listens on localhost:7345". Tested only for that message. Remove with `claude mcp remove openkeeper-game`.

- Research: `level_research` only reads (current entry, progress, the level's order); the game has no way to choose the research, so no tool sets it. Possession has its own tools (`level_possess` and `level_possessed_*`), `level_cast_spell` refuses it.
