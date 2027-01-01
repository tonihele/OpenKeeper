---
name: dk2-m11-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 11, north start (M11C, start argument level11C, Sparklydell, "Siege"): coordinates of the five Hearts, Portals, boxes and lava crossings, the opening against Keeper Morgana and Belial, the neutral level 10 Salamander and what the rivals do. Won once: Morgana, Belial, Kronos, Raksha, at tick 9857. Use it to steer an M11 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M11, north start (level11C), won once

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

**[P]** = seen in our playtest: one game, won at tick 9857, played in two parts (stopped at 3358, continued from a saved state at 3354). One game proves a way, not a rule. **[S]** = taken from another player's guide to this level, played with other tools (one win, one unfinished, one loss, plus scripted runs), **[C]** read in the code or the level data, **[G]** guess. Ticks, 4 = 1 game second. Coordinates [x, y], map 90x60.

Start with `level11C` (`-level level11C`) **[C]**. 11A (south) and 11B (middle) are the other starts; reportedly only your own Heart moves **[S]**.

## Goal
- All four rival Hearts destroyed, no matter by whom. Yours destroyed: lost. No time limit in the script. **[C]**
- When two rivals are dead, the other two ally and each gets two creatures, once **[C]**: Belial Bile Demons (3, 4), Kronos Warlocks (5, 6), Morgana Goblins (1, 2), Raksha Mistresses (4, 2).
- Two creatures of yours in (59..63,21..25), Raksha's Heart: two more Mistresses (3, 2) for her. **[C]**

## The Hearts
| Keeper | Heart | At the start **[C]** | Later **[S]** (tick) |
|---|---|---|---|
| **You** (3) | (57,43) | Salamanders 2, 3, 4, Mistresses 2, 3, 4 imps, 15000 gold, **no Portal** | |
| Morgana (6) | (65,35) | 4 imps, no fighter: first | 2 or 3 Warlocks by 520, later a Salamander **[P]** |
| Belial (4) | (38,34) | 4 imps, 13 traps round the Heart (Gas, Boulder; Sentry at (41,33/35/37)), no Treasury or Hatchery to build | 5 Salamanders 1 at 1200 |
| Raksha (7) | (61,23) | 2 Warlocks, 23 traps, 23 doors | about 10 fighters 1-2 at 1400, 15 at 2680 |
| Kronos (5) | (14,24) | 4 imps | about 6 fighters 1 at 1400, 12 of 2-3 at 3600 |

- You: every room but Combat Pit, Graveyard, Temple; Create Imp, Thunderbolt, Heal, Possession, Sight of Evil, Call to Arms, Tremor. **[C]**
- Prices **[C]**: Stone Bridge 500 gold a tile, Lair and Hatchery 300. Mana: Create Imp 1500 (+1500 for each imp above 4), Heal 5000, Thunderbolt 6000, Call to Arms 10000 + 90 a second, Tremor 30000.
- Mana keeps growing (111000 at tick 5146 **[P]**). The Heart holds 16000 gold: spend, or have a Treasury (59000 stored at 4332 **[P]**).

## Map
| What | Where **[C]** |
|---|---|
| Portals | Morgana's (72..74,34..36), Belial's (34..36,40..42), Kronos' (13..15,18..20), Raksha's (43..45,13..15); neutral (72..74,15..17), (29..31,8..10) |
| Neutral Salamander, level 10 | (82,18), on lava east of the neutral Portal |
| Gold | (58..62,31), (59..61,32), (51..53,31..33), (67..72,28..31), (75..77,20..26), (43..45,43) |
| Gems | (85,30): from (79,28) dig (79,25..27), (80..84,25), (84,26..29) |
| Boxes | Mana Boost (80,29), Receive Imps (77,30): bridge (77,29..30) or (79..80,29) from a tunnel along y 28. Increase Level (51,35): dig (54,35), bridge (51..53,35) |

Lava lies between you and everybody. A bridge starts beside your land; if tiles were left out (`tilesLeftOut`), order again.
- **To Morgana:** dig (60,43)..(64,43), (64,41..42), bridge (64,39..40), wall (64,38); her Heart is behind it.
- **To Belial:** dig (48,43), bridge (46..47,43), gold (43..45,43), floor (43,41..42), (42,40..41), (41,40), rock (40,40), his corridor (39,37..40).
- **To the neutral Portal and Salamander, from Morgana's land:** (67..68,32), (68..70,31), (70,28..30), (71..75,28), (75,18..27): rock and gold, no lava.
- **To Raksha:** dig (61,31..32), bridge (61,27..30), wall (61,26), her Heart right behind (here: bridge (62,27..30), wall (61..63,26) **[P]**). Open both ways: **bridge early if you like, the wall only when you attack** (her army came over it and won **[S]**). The other way (bridge (69..70,16), then a Steel Door (64,23), 8000 health) is long.
- **To Kronos, from Belial's land:** (23..28,33), (23,26..32), (17..22,26), rock only.

## Attacking here (read before the winning order)
Lead an attack in steps: `level_gather_fighters {"x","y","minHealth","guard"}` and/or `level_call_to_arms {"x","y"}`; nothing moves the group on, you pick each next tile. To build on rock: `level_tag_tiles`, then `level_wait` with `untilBuildable` and the rectangle, then `level_build_room`. Before and during a fight keep a guard: `level_heal_fighters {"below":50,"guardSeconds":300}` (default `maxMana` 50000; a plain call without a guard carries the unhealed to bed, add `"lair":false` mid-attack).

- **Gather** drops only on **your claimed land** (no mana). Fighters walk back to their jobs: repeat every 40 to 80 ticks while imps claim forward **[G]**.
- **Call to Arms** works on enemy ground, also his Heart. While it is up, a fighter starts a new fight only **within 5 tiles of the banner** **[C]**. So a banner on the Heart from afar walks them past or through defenders without fighting; the other guide's second game lost everybody that way **[S]**.
- **So [G]:** put the banner **on the enemy fighters** nearest your front, and move it to the Heart when they are down (each move is a new cast; keep 10000 mana per move). Straight on the Heart only when no fighter is left near the way. It calls the guard too and nobody eats or sleeps: cancel after (`level_cancel_call_to_arms`).

## The winning order **[P]**
| Tick | What |
|---|---|
| 0 to 570 | bridge and wall to Morgana open, all five fighters dropped at (64,38) |
| about 1580 | her Heart destroyed, by the five alone |
| 2900 | her Portal (73,35) ours |
| 3400 to 4330 | route to the neutral Portal tagged: the Salamander joined, no bridge |
| 4360 to 5150 | second Training Room: 13 fighters. The Portal brought Salamanders fast |
| 5850 to 6415 | Belial: 14 fighters gathered at (42,41), heal guard, banner (39,39) then (38,36): Heart destroyed |
| 6800 to 7100 | Kronos' troop (Warlocks 5 and 6) came to Belial's ruin and was beaten there |
| 7190 to 7870 | straight on to Kronos, banner (21,29), (17,25), Heart (14,24): destroyed |
| 8760 to 9857 | Raksha: bridge and wall, about 28 rested fighters, banner on her Heart (61,23): won |

A heal guard (`level_heal_fighters` with `guardSeconds`) and the banner were enough; no fighter was seen dead.

## Opening to Salamander
Nothing else for the first 400 ticks **[S]**: every other tag takes imps from the wall. Pause to read and decide.

| Tick | What |
|---|---|
| 0 | `level_tag_tiles` (60,43,64,43) and (64,41,64,42) **[P]** |
| about 330 | (64,41) yours: `level_build_room` Stone Bridge (64,39..40); tag (64,38) (180 ticks to dig) **[P]** |
| about 550 | wall open: `level_gather_fighters` (64,38). She already has Warlocks: beat them, heal, go on to her Heart **[P]** |
| then | **Lair** (62,42,65,45): late Lair made a Mistress desert at tick 1300 **[S]**. Hatchery (49,42,51,44) served at first, 2 Create Imps **[P]** |
| Heart down | Imps claim her ruin and rooms (Library, Training Room, Treasury), then her Portal. The Heart's place could not be claimed at first and barred the way: dig round it, (65..68,38) and (68,36..37). A Warlock of hers lived on and attacked imps: keep 2 fighters there **[P]** |
| then | tag the way to the neutral Portal (route under Map); the Salamander joins **[P]** |

Attacking Morgana and Belial at once held up the wall to tick 850 and lost the game **[S]**.

## Rooms **[P]**
- Second Training Room 5x5 (69..73,41..45), 12500 gold, joined by (67..68,43). (62,47,66,51) is behind lava **[S]**.
- **Free building land south**, (69..82,46..51), reached from (73,46). Built there after Belial: Lair (76..79,42..46), Hatchery 5x5 (74..78,47..51), Work Shop 4x4 (69..72,47..50), Guard Room 3x3 (79..81,47..49).
- Create Imp works on (55,41), not on the inner Heart tiles **[S]** **[P]**.

## Belial
- Way: (48,43), bridge (46..47,43), gold (43..45,43), rock (40,40), his corridor **[P]**. Claim up to (41,40) first **[S]**.
- All healed and fed, mana for Heals. Take the Salamander: without it the five lost two of three runs **[S]**.
- **No need to hurry:** the other guide says before tick 3600 **[S]**; we attacked at 5850 against 14 weak fighters **[P]**. Left long alone he grew to 16 at tick 9200 and beat 15 stronger ones in the corridor, twice **[S]**.
- His traps did no visible harm **[P]**.
- Never the banner on his Heart while many of his fighters live **[S]**. If the Heart stands after the attack: heal, feed, go again at once **[S]**.

## Kronos and Raksha
- Kronos comes to Belial's Heart as it falls: fight there, all in one place, with Heals **[S]** **[P]**.
- Then attack him while he is weak: over land (Map), of which only (17,26) still needed digging **[P]**. Along y 23 from Raksha's side there is one Reinforced Wall (17,24) **[S]**.
- The other guide says rest 720 to 960 ticks after Belial (a won game was lost here) and attack with 18 or more fit fighters of level 2 and up in one group, some kept home **[S]**. We marched on Kronos about 800 ticks after, straight from the fight with that troop **[P]**.
- **Raksha gets the strongest** and sends imps and Skeletons over (69..70,16) to the neutral Portal: Barricade or door on (71,16), two fighters. Kronos attacks Belial from about tick 3040; Kronos and Raksha take prisoners **[S]**.
- **Raksha last:** look where her army is. Here it was far north (y 5..17) with her Heart empty: wall open at 9253, banner on the Heart, her fighters came back one after another and lost. Two more Mistresses appeared for her (seen at 9303) **[P]**.
- If her army is at home, the other guide's way: fight it on Morgana's land first, then open (61,26) **[S]** **[G]**. After a raid, an army lying knocked out at (69,22) leaves her open **[S]**.
- Unused mana is Thunderbolts not cast; they need the target on your own land **[C]**.

## Three games from the other guide **[S]** (other tools)
One won at tick 6264 (Morgana 964, Belial 3540, Kronos 4924, Raksha last). One not won at 10800: all fighters lost at Belial's Heart around 2500. One lost at 6712: small groups sent at Kronos, and (61,26) opened with five weak fighters. Time was lost waiting with (43..45,43) and (40,40) not yet dug.

## Not tried
Mystery boxes, gems, Thunderbolt, Torture Chamber and Prison, attacking by drops alone, an attack on Raksha with her army at home, 11A and 11B.
