---
name: dk2-m2-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 2 (M2) as OpenKeeper runs it: tile coordinates of Heart, Portal and rooms, the early Dwarf attack, the winning order, what a defeat looks like, and the pitfalls. Use it to steer an M2 playtest. For general gameplay and combat see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M2 walkthrough (Level2)

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

From playtests **[O]** unless tagged: several losses and one win. Coordinates are `[x, y]`, times game seconds.

## Start and goal

- Our Heart x 17–21, y 36–40, 16 000 gold, 4 idle imps.
- The neutral Portal x 11–13, y 37–39 lies 4 tiles west; between: (16,38) claimed path, (15,38) wall, (14,38) rock.
- Enemy (Lord Darius): Dwarves and the Lord of the Land (6000 HP) around (13,8–15), Hero Gate x 12–14, y 7, more Dwarves at (25–28,17–19).
- Goal: kill Lord Darius in his keep, with Goblins, then Warlocks. **[G]** But **Dwarves come for the Heart early**: Portal, Lair, Hatchery first.
- Speeches: 2 (build Lair, Hatchery, claim the Portal) at 11 s, 3 (Library) ~320 s, 27 and 29 (Lair flash) ~675 s. Do not wait for the flashes; tag the rooms at the start.

## Winning order (won at about 1278 s)

1. **0 s, tag three areas at once:** Portal path (14,38)–(15,38), Hatchery (22,37)–(25,39), Lair (17,42)–(21,44). The Portal is ours at about 45–85 s.
2. **~70 s: build** `lair` x 17–21, y 42–44 (15 tiles, 4500; entrance (19,41)) and `hatchery` x 22–25, y 37–39 (12 tiles, 3600; entrance (22,38)) as soon as the imps have dug. Four Dwarves may already be at the Heart.
3. **No single Goblins.** Goblins enter from the Portal from about 115 s, one every 30–40 s, and walk to the Heart on their own. Hold early ones in the hand; about four beat three Dwarves (done by 226 s). Pull one below ~30 % health into the Lair early.
4. **~235 s Library** x 22–25, y 41–44 (16 tiles, 9600). Warlocks come with it; Thunderbolt was researched by ~1040 s (`level_research`).
5. **Training Room** x 26–29, y 37–40, east of the Hatchery. Do not try x 22–25, y 45–48 for it: the rock south of y 44 is Impenetrable. Goblins reach level 2–3 by ~960 s.
6. **Bigger Lair:** 15 tiles filled up; add x 14–16, y 42–44 and row (17,45)–(21,45) (23 tiles). The Portal supports 15 creatures.
7. **Army:** 13 fighters (7 Goblins, 6 Warlocks). Gold stayed above 5000.
8. **The Lord:** Thunderbolt works only on our land. Tag a tunnel (12,15)–(14,22) toward the keep (flash tiles (12,15), (13,15)), wake idle imps by dropping them at (12,18), then `level_drop_all {x:14, y:24, fighters:true}` on our path. The enemy army comes down to (13,21): bolt the Lord and keep casting (6000 mana each). The game ends when he falls.

Hints from a human watching the run (more fighters, bigger Lair, training, "attack now") helped a lot.

The Lair (5x3) and Hatchery (4x3) above are what was built in that game, not advice: the general rule is at least 4x4.
Another run fitted a 4x4 Hatchery at x 24–27, y 36–39 (entrance (23,38)), the Lair at x 16–21, y 43–45 and a 4x4
Library at x 23–26, y 41–44. That leaves no 4x4 space east of the Hatchery, so a Training Room was ordered at
x 13–16, y 29–32 (whether it got finished was not seen).

## The Dwarf attack (what loses the level)

- Four Dwarves can stand at the Heart around (19,36) from 70–150 s. Watch `level_status.heartHealth`, `level_attacks {"targetOwner":3}` and the area around the Heart; the live Heart HP once read full just before a loss **[?]**, so don't rely on it alone.
- **Loses:** Goblins fighting one by one (down in seconds); unconscious ones can't be picked up; Goblins parked in the Lair get up and walk back; imps get pulled in or flee (to (22–24,37–38)) and stop building.
- **Works:** gather Goblins at home and strike together, dropped about 2 tiles away, south of the Heart ((19,40), (21,37), (21,38), (23,37)). Move imps out of the fight, e.g. to (19,41); the Hatchery is too close to the Dwarves.
- Call to Arms needs research (refused "not researched").
- Four Dwarves fell by about 285 s to Goblins that had been held in the hand and dropped together at the Hatchery. Until
  then the Dwarves chased imps north along the dirt path, which bought time but cost several imps south of the Heart.
- Keep `wakeOnAttack` on in `level_wait` during this attack; a wait without it lost imps unnoticed.
- **Defeat through the MCP:** event `end: lost by player 3`, our rooms turn neutral, the Heart's gold is gone, our creatures vanish without death events. Normal, not a bug.

## Gold, map, pitfalls

- Gold by our floor: (14,28), (15,28), (19,28), (20,28), (19,29), (17,30), (18–20,32), (19–20,33); north-west (12–13,18–19), (8–9,22–23) only along the enemy dirt path x 13–15, y 22–31, where imps walk off, claim instead of work, and the Dwarves follow (also at (15,34), (14,27)).
- Dug gold arrives only when imps haul it: income jumps late.
- A long wait once hid the Dwarves at the Heart; thinking unpaused costs game time.
- `level_build_room` with `tilesLeftOut` or a refusal: digging not finished (`level_tasks`, `untilBuildable`).
- Idle imps: pick up and drop next to the work.
- Not reached in other runs: don't send the whole army to Darius; keep guards at home.
