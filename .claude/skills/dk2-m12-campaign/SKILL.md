---
name: dk2-m12-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 12 (M12, start argument level12) as OpenKeeper runs it: coordinates of Heart, Graveyard, stronghold, boxes, neutral Skeletons and Keeper Malachai, the hero clock that the third Skeleton starts, Vampires from dead heroes, the faster way that won (all near Skeletons at once, fight at the walkway), the slower first win and why one run was lost. Use it to steer an M12 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M12 (level12), won twice

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

**[O]** = seen in playtests, **[C]** read in the code or the level data, **[G]** guess. Ticks, 4 = 1 game second. Coordinates [x, y], map 61x66. Rooms, Vampires and combat: see [dk2-gameplay](../dk2-gameplay/SKILL.md).

**One lost run, then two wins:** tick 21305 (two Skeletons until the heroes were dead; loaded twice from a saved state), then about tick 10206 (all near Skeletons at once). In both a human helped and chose key steps. One win per way is evidence, not proof that it is safe, or that an agent wins alone.

## Goal
- Destroy Keeper Malachai's Heart at (40..44,7..11), centre (42,9). Yours, (13..17,51..55), destroyed: lost. No time limit. **[C]**
- The Portal Gem need not be claimed; the Horned Reaper comes for it after the win. **[C]**

## The one idea
**Prepare with at most two Skeletons, then take all near ones at once and fight every wave at our end of the walkway.** The third Skeleton starts the hero clock **[C]**, so start it only when the Graveyard, Training Room and Guard Room stand. **[O]**

## Start
- Heart, 4 imps, 2000 gold, **no Portal**: your army is Vampires (from dead heroes) and Skeletons. **[C]**
- Placed in the stronghold: 39 heroes (31 Dwarves, 8 Guards), many of them hurt. **[O]**
- Malachai: 1 Dark Elf, 2 Mistresses, 1 Warlock, imps; his Portal (46..48,18..20) brings more, 18 fighters by about tick 7200. **[O]**

## The hero clock **[C]**
| After you own 3 Skeletons | What |
|---|---|
| 1 s | 6 hurt Dwarves from the entrance room (28..32,39..43) |
| 240 s | 9 hurt Dwarves from the west treasury (23..25,39..42) |
| 360 s, then every 120 s | 2 Dwarves (level 2-4) from the Hero Gate (10..11,44..45), over water |
| 720 s | 12 full-health Dwarves from the east treasury (35..37,39..42) |

- Seen with ten taken at tick 3370: the waves of 6 at once, 9 at about 4330, gate parties from about 4810, the 12 at about 6250. **[O]**
- The gate parties stop at level time 1800 s (tick 7200). Then Malachai also gets a level 3 Rogue. **[C]**
- The other waves use placed Dwarves, so each one killed before shrinks them. **[G]**
- **Two of your creatures inside (17..43,24..44)** send the west Guards (18..20,33..35) at you. **[C]**
- Before the clock, hurt Dwarves and Guards still come: they attack imps on the walkway, Guards walk into the Graveyard. That is food for it. **[O]**

## Map
**(30,50), the gap in the Graveyard wall, is the only way from the stronghold and the water to our Heart** while we dig no second way to the water; Hero Gate parties wade but pass it too. **[C]** Digging (34,53) opens one, down the water at x 34 (the second win's Treasury did; harmless there). **[O]**

| What | Where **[C]** |
|---|---|
| Graveyard, neutral, 5x5, 8 places | (28..32,51..55); open side (28,56) |
| Water walkway to the stronghold | (30,45..50) |
| Hero Wooden Doors | (30,44) entrance, (26,41) (34,41) treasuries, (30,38), (24,38), (36,38), (21,34) |
| Locked Steel Door | (30,36); behind it Skeleton level 5 at (30,34) |
| Spike Traps / hero Sentry Traps | (28,43) (32,43) / (22,33) (26,32) (34,33) (36,35) |
| Good boxes | Make Safe (23,26); Heal All (30,33) (5,34); Increase Gold (54,33); Increase Level (24,6) |
| **Bad boxes** | Stun Imps (10,23), Make Unhappy (12,12) |
| Gold seams near home, 3000 a tile **[O]** | (20,56) (23,56) (21,58) (30..31,59) (35,57) (40,52) (14,62) (10,49) |
| Way to Malachai | water (rows 23..24), islet with Sentry Traps (29..31,22), Sentry (31,19), Wooden Bridge (30,20..21), Braced Door (30,18), Boulder (30,16) |
| Malachai's base | Steel Door (28,7), Sentry (27,7), Spike Traps round the Heart |

**Neutral Skeletons** (19; one of yours within 3 tiles takes them **[C]**): south (30,62) (29,61) (39,58) (37,59); south-west (16,61) (10,58) (9,58) (8,58) (5,52) (5,50) (4,51); far (55,46) (57,21) (56,22) (7,23) (16,17) (12,13) (11,12); level 5 (30,34). **[O]**

## The faster winning way **[O]**
| Tick | What |
|---|---|
| 0 | dig (17,56..57) and (18..25,57) to (28,56); the Graveyard is claimed early |
| 600 to 2500 | Guard Room (30,49),(30,50); Training Room (37..41,49..54), 29 tiles, 12 places; Lair (20..23,58..60) |
| 2600 to 3000 | Thunderbolt kills hurt Guards at the Heart; 2 Skeletons train; one level 1 Skeleton dies to a Guard, the only one lost |
| 3370 | take all near Skeletons (south and south-west, 10 with those owned); heal guard on |
| 3400 to 6000 | meet each wave at the Guard Room/Graveyard. Skeletons chase into the stronghold: fetch them back |
| 5200 | Vampire 1 (hero bodies): drop it into the Training Room |
| 6030 to 6400 | Call to Arms on (30,50) for the 12 Dwarves: all down; lower it |
| 7000 to 8200 | Vampires 2 to 4; Skeletons clear the stronghold; the last hero is dead by about 8000 |
| 8200 to 9000 | train the Vampires (level 2 to 4 at the attack); keep level 1 ones out |
| 9000 | heal guard, Wooden Bridge (30,23..24), banner (30,23): **Malachai's army walks into it and dies, no loss of ours** |
| 9650 to 10206 | banner on his Heart (42,11): won |

- The Guard Room takes exactly 1 guard per tile **[C]**; it was accepted on the walkway and mattered little, the fights happened around it. **[O]**
- At the bridge: 10 Skeletons (level 4 to 6) and 4 Vampires (2 to 4). **[O]**

## The slower way (first win) **[O]**
Own at most two Skeletons until every placed hero is dead (last one down at tick 13688; the third Skeleton joined later, so no clock wave ever came). Kill hurt heroes near home for bodies, train 2 Vampires, clear the west rooms under the heal guard with the banner at (24,33), (24,35), then (32,41), (36,38), (34,34). Then the other Skeletons, train, bridge, banner (30,23), (32,14), (41,14), (42,11). 4 of 7 Skeletons died at the Heart.

- Neither win built a Prison, Hatchery, Library or Workshop. Vampires and Skeletons need no food. **[O]**

## Why one run was lost **[O]**
2 Skeletons died to 4 hurt Dwarves on the walkway before there were rooms or a heal guard; the third started the clock (about tick 2500); Vampires fought at level 1 and died for good; imps woke the Guards; the 12 Dwarves reached the Heart. Lost at 6069.

## Bodies and Vampires
- 5 hero bodies = 1 Vampire; at most 8. Imps, Skeletons and Vampires leave no body. **[C]**
- A knocked out enemy dies after 60 s, the body then lasts 60 s. An imp carries it only from **your claimed floor**: claim the floor in front of the fight first. **[C]** **[O]**
- Imps flee from enemies and leave bodies lying; drop them beside the body, cast more imps. **[O]**
- **Vampires cannot walk on water** (bridge them), Skeletons and imps can. **[C]**
- **Vampires never train on their own:** drop them into the Training Room, again after every fight or sleep. **[C]** **[O]** Level 1 to 2 took about 600 ticks in the first win, the next levels about 1000 each.

## Pitfalls
- **Level 1 Vampires out of every fight:** they die for good. From level 2 they come back at the Graveyard, one level lower. **[C]** **[O]**
- **Heal guard** (`level_heal_fighters` with `guardSeconds`) before every fight, check `level_orders` and start it again. Knocked out does not exist for Vampires and Skeletons. **[C]** **[O]**
- **Prison or Graveyard:** an open Prison takes knocked out enemies away from the Graveyard. Build none, or close it with `level_prison_intake`. **[C]**
- **Keep imps out of the stronghold** while the heroes live: they claim north on their own, die and wake the Guards. **[O]**
- Thunderbolt needs its target on your own land. **[C]**
- Lose the Graveyard and there are no new Vampires and no returns. **[C]**

## Not tried
Heal All, Increase Level and Increase Gold boxes (only Make Safe was opened, it worked), converting heroes (Torture Chamber), doors and traps of our own, the lightning guard (`level_lightning_guard`) on (30,49),(30,50), the Hero Gate, a win without a human's help.
