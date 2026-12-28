---
name: dk2-m1-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 1 (M1) as OpenKeeper runs it: tile coordinates, order of the flashing targets, speech triggers, Lair and Hatchery, and the pitfalls. Use it to steer an M1 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M1 walkthrough (Level1)

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

All from playtests **[O]** unless tagged. Coordinates are `[x, y]` (column, row). Map 30 x 38. Times are game seconds, from a run at 4x.

## Start

- Our Heart x 12–16, y 26–30; 4 imps at (12,28), (13,30), (14,25), (14,30).
- Enemy Dwarves near (15,16), Lord of the Land at (17,8), Hero Gate x 15–16, y 6–7.
- Start with `-level level1`. The game quits after a win.

## Order of play

The script flashes the next target: after each speech take the tiles from `level_status.flashedTiles` and tag them in one call. Each step needs the previous one dug.

| # | Time | Speech | Tag |
|---|---|---|---|
| 1 | ~65 s | 6, 7 (gold goes to the Heart) | gold (14,24), access (14,25) |
| 2 | ~167 s | 8 | wall (14,23), rock (14,22), gold (14,21): x 14, y 21–23 in one call |
| 3 | ~340 s | 8, then 9 (Portal) | wall (15,23), gold (16,23), (17,23): x 15–17, y 23. Heart 12 000 at about 575 s at the latest |
| 4 | ~450 s | 9, then 52 | no flash: from (17,28) tag wall (18,28), rock (19,28), (20,28) toward the Portal x 21–23, y 27–29 |
| 5 | ~486 s | 14, 15, 17 (31: Lair must be 15 tiles or more) | **Lair** block x 8–10, y 26–30 (15 tiles, reached from our path (11,28)); build when dug (by ~590 s), 4500 gold |
| 6 | ~641 s | 19, 21 | **Hatchery** block x 13–15, y 32–34 (9 tiles, access (14,31)), 3x3, 2700 gold |
| 7 | ~664 s | 48, 24 (tunnel to Lord Antonius's Keep), 45 (build the Hatchery) | north flash: rock (15,12), (15,13) |
| 8 | ~815 s | 22 (Dwarves are no real threat) | Dwarves break in near (12,26); the Goblins beat them |

- The Lair (3x5) and Hatchery (3x3) above are what was built then, not advice: the general rule is at least 4x4.
- Speech 49: mine until the Heart holds 12 000 gold.
- **Alternative Lair** used in another run: x 18–20, y 24–28 next to the Portal; its walls (18,24), (20,26), (18,27)–(20,27) must be dug first.
- **North route:** (14,21), then column x 15 (y 14–21, enemy dirt path), rocks (15,13) and (15,12), then the hero side x 15, y 8–11, Keep x 14–17, y 8–11, Hero Gate (15,7). Only the two rocks are solid; nothing flashes in the Keep itself.

## The end

The Goblins are strong enough for the Keep. The game quit about 950 s after the start, once the route was open; a human watching saw a win, the logs have no win line **[?]**.

## Pitfalls

- **Idle imps** while (15,12), (15,13) were tagged and reachable, once for 250 s: after the Dwarves are down, pick imps up and drop them on (14,21)–(14,24); the rocks were dug within 40 s.
- The Lord of the Land can come down to (13,26) while imps dig north; the imps flee.
- `level_build_room` builds the tiles that fit (your claimed floor without a room) and reports `tilesOrdered` and `tilesLeftOut`; it is refused only if none fits. Wait with `untilBuildable` to get them all. **[C]**
- Don't scan: `flashedTiles` and `level_map` answer in one call.
