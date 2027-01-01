---
name: dk2-m9-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 9 (M9, start argument level9, Silverstream, "Ambush") as OpenKeeper runs it: coordinates of Heart, gems, three hero outposts, Lord Voss's route and timing, the ambush and why the first run was lost. Use it to steer an M9 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M9 (level9), won on the second try

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

Attempt 1 **[O]**: Lord escaped, lost at tick 6831. Attempt 2 (continued from a saved state of attempt 1 at tick 3890): **won at tick 6112**, the Lord killed at (95,32). Coordinates [x, y]. **[O]** seen, **[G]** guess.

## Goal
- Destroy the three hero outposts (Guard Rooms) where the Knight looks for help (speech 2) **[O]**, then stop Lord Voss, who carries the Gem.
- Lord Voss walks west to east along the river. **If he reaches the east Hero Gate (116,31), the level is lost** (flag 3, speech 13) **[O]**.

## Map
- Heart (74..78,36..40). Given: Hatchery (74..78,42..46), Lair (80..82,41..46), Portal (80..82,37..39), Work Shop (84..86,41..43), Treasury (75..77,25..27), one Imp, 1500 gold.
- North exit: door (76,30), Wooden Bridge (76,31..32) over the river.
- **Gems (82,24)**: endless gold next to the Treasury. Bridge (79..80,25), tag (81,23..25), then (82,24). Store limit about 43000.
- Outposts: west (27..29,31..33), 8 Guards L1-2; middle (59..61,31..33), 4 Guards L1; east (91..93,31..33), 2 Guards L2 (Sentry Trap at (92,29)).
- River is water: creatures wade through it, but no drops and no Thunderbolt there.
- Hero Gates: west (2,31..33), east (116..117,31..32). Neutral Torture Chamber (110..112,46..48) with a level 5 Mistress (not visited).

## Available
Lair, Hatchery, Library, Training Room, Treasury, Work Shop, Casino, Guard Room, Prison, Torture Chamber, bridges; Wooden/Braced Door, Barricade; Sentry, Gas, Fear, Alarm Trap; Create Imp, Thunderbolt, Heal, Possession, Sight of Evil, Call to Arms **[O]**. The Portals open only after a while (before about tick 580); then Bile Demons (Hatchery 25), Trolls, Warlocks (Library), Dark Elves (Guard Room).

## Room layout used **[O]**
- Training Room 5x5 (68..72,42..46), dig rock west of the Hatchery.
- Library (78..82,47..50), south of the Lair.
- Guard Room (88..92,43..45), east of the Work Shop.

## What happened
| Tick | What |
|---|---|
| 0 to 250 | bridge (79..80,25), gems; free Imps from the Heart, more by Create Imp |
| 580 | Portals open |
| 900 to 1600 | Training, Library, Guard Room; 30000+ gold |
| 1700 to 2300 | East outpost: dig (92,38..41), (92,34), bridge (92,36..37); 4 Bile Demons |
| 2600 to 3850 | Middle outpost: dig (60..67,42), (60,36..41), bridge (60,37); 5 fighters |
| about 4830 | speech 8: "the Knight and his companions sally forth" |
| 5376 | Lord L5 (12000 HP) + 4 Knights L4 (7000 HP) seen at (28,33); the West Guards join them |
| 5874 / 5979 / 6181 | Lord at (51,31) / (57,32) / (64,32) |
| 6271 / 6402 / 6512 / 6606 | (75,31) / (91,32) / (93,32) / (101,30) |
| 6831 | Lord out through the east gate with 800 HP: lost |

He does about 9 tiles per 150 ticks, more when pushed **[O]**.

## Fights
- Middle outpost ambush: 15 fighters at (60,34), one `stun` order on the Lord: 16 bolts took him from 12000 to 5800, but cost 96000 mana. Seven weak fighters fell at once; the Bile Demons ran off (FLEE) at full health.
- Bridge (76,31): 4400. East outpost: 800. Then he left our land; only Call to Arms was left and too slow.

## How it was won (attempt 2) **[O]**
| Tick | What |
|---|---|
| 3950 to 4550 | Wooden Bridges all along the river: (93..96,36), (96,30..35), (97..107,30..31), narrows (107..111,27..29), (110..115,29..32) up to the east gate; (62..90,31..32); then (36..58,31..32). About 100 tiles, roughly 17000 gold; gems pay for it |
| about 4830 | Lord appears at (6,32) (speech 8) |
| 5332 | all 14 fighters picked into the hand (Lord at (28,33)) |
| 5675 | Lord at (59,32): all dropped at (61,32) on the middle outpost, `level_thunderbolt` mode `stun` on the Lord |
| 5675 to 5740 | 8 bolts: 12000 to 9000; Heal while fighters fall |
| 5838 to 6110 | Lord runs east on the bridges, falls again and again under `stun` bolts (about 370 damage each): 6200, 3600, 400 |
| 6112 | Lord dies: speech 12, won. Killing him alone wins; escort and West outpost stayed |

## Tips
- **Bridge the river first.** Bridges are your land: Thunderbolt works on the Lord everywhere, right up to the gate. This decided the level.
- Creatures (the Lord too) walk faster over bridges: from x=34 to 59 in about 130 ticks.
- Full mana (200000) is about 32 bolts, enough to kill him from 12000 if nothing else is spent. Stop healing once the rest of the mana is just enough for the remaining bolts.
- Doors cannot stop him on the river: a barricade on a bridge is refused (rooms take no doors).
- A Bridge order must touch your land or bridge; order the river in pieces, one after another (rock tiles in the rectangle are left out).
- Pick the army up into the hand and drop it on the Lord when he arrives; dropped fighters that stand too early walk back to training.
- Dark Elves and Warlocks of level 1 fall at once against the Knights. Unconscious fighters were not rescued.
- In attempt 1 healthy-looking Bile Demons ran from the fight.

## Why attempt 1 was lost
No own land east of x=94 (only Call to Arms was left), Thunderbolt mana partly spent while fighters fled, Lord escaped with 800 HP.

## Not tried
Taking the west outpost (compare said "unclear" with 12 fighters; 8 Guards would have been a second fight). Traps had no visible effect (no observation).
