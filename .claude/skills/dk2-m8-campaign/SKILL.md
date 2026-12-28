---
name: dk2-m8-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 8 (M8, start argument level8, Snapdragon) as OpenKeeper runs it: coordinates, bridges to the five Wizards and Lord Titus, how each fight was won, gold, food, enemy raids and pitfalls. Use it to steer an M8 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M8 (level8), won

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

One win **[O]** at game time 4691 s (about tick 18760); it continued from a saved state of an earlier run at tick 3121. Coordinates [x, y], map 84x50. Ticks are approximate.
**[C]** read in the code or shown by a tool's own description, **[O]** seen in the run, **[G]** guess.

## Goal
Defeat the five Guardian Wizards, then Lord Titus **[O]**. Knocking them out was enough; no Hero Gate was destroyed (this build can't do that; see "Hero Gates" in dk2-gameplay).

## Map
- Heart (32..36,41..45). Lava around the start, water in the west and north.
- Neutral rooms: Hatchery (26..28,42..44), Lair (31..35,32..35), Portal (40..42,36..38), Treasury 9000 gold (9..11,36..38), Training Room (18..21,25..27), Guard Room (14,29..31), Torture Chamber (9..13,10..16), Prison (15..19,20..23), Casino (32..34,22..26), Library (50..52,14..17), Work Shop (53..56,27..29), Hatchery (40..42,18..20).
- Wizards at start: 1 (49,38), 2 (22,32), 3 (49,26), 4 (20,14), 5 (45,16), levels 1 to 5, with Guards and Dwarves (5 with Giants). Lord Titus (35,4). The parties move.

## Winning order
| Tick | What |
|---|---|
| 300 to 700 | Dig (29,43), (32,39); claim Hatchery; Stone Bridge (33,36..37), (34,38); claim Lair |
| 1400 to 1700 | Fighters at (37,37) break door (38,37); claim Portal |
| 1950 | **Wizard 1** beaten on the Portal (one Thunderbolt, all fighters) |
| 2300 | Wooden Bridge (46..49,37), gold (50,36..38) |
| 3150 | West door (24,39) broken from (25,39); Wooden Bridge (23,35..39), (22,35..37) |
| 5400 to 5550 | Door (46,32) broken from (46,33); **Wizard 3** party beaten at (45..46,29..30) |
| 5960 | **Wizard 2** party walked to our Hatchery and Heart and was knocked out there |
| 6050 to 7100 | Barricade (22,33); bridges (22,29..32), (20..21,29); door (20,28); Training Room |
| 10300 to 11000 | Barricades (23,29..30); bridge (24..25,29); bridge (28..30,26); door (31,26); Casino |
| 11000 to 12900 | Door (31,22); bridges (29..30,22), (29,21); gold (26..27,20..21); path west |
| 13000 to 14100 | Bridges (28,17..20), (23..26,17); **Wizard 4** knocked out at (28,17) |
| 14800 | Prison claimed |
| 16000 to 17000 | Dig (33..34,16..17), (35,18), (38,17..19); Stone Bridge (39,18); claim Hatchery (40..42,18..20) |
| 17600 to 17950 | Stone Bridge (41..45,17); **Wizard 5** knocked out |
| 18600 to 18760 | All fighters to (33,8); **Lord Titus** beaten |

## Routes and bridges
- A bridge needs our land next to it (`BRIDGE_NOT_ANCHORED`): order one straight piece, wait until imps claimed the far side, order the next **[O]**.
- To the Training Room: (22,34)..(23,34) bridge, break barricade (22,33) from (22,34), bridge north, door (20,28) from (20,29).
- To the Casino: break barricades (23,29..30) from (22,29), bridge (24..25,29), claim the dug gold ground (26..29,27..30), bridge (28..30,26), door (31,26).
- To Wizard 4: from the Casino's west door (31,22), bridge (29..30,22) and (29,21), dig (26..27,20..21), then north (28,17..20) and west (23..26,17) to the neutral Wooden Bridge (15..22,12..18).
- To Wizard 5: dig east from (33,16) to (38,19), Stone Bridge (39,18) (lava), through the Hatchery, Stone Bridge (41..45,17). Row 17 lies right next to Wizard 5 at (45,16). `level_dig_path` with `"bridges":true` plans the whole way with the bridges and their price; without it, it only names the lava.
- To Lord Titus: our imps claim (33,7..9) from the neutral keeper-less Heart area (30..36,10..14) by themselves; `level_dig_path` from (33,15) to (32,6) needed only 3 claimed tiles.

## How the fights were won
| Fight | Our army | How |
|---|---|---|
| Wizard 1 | 6 fighters plus first arrivals, level 1 to 2 | on our Portal, 1 Thunderbolt |
| Wizard 3 | 13 to 14, level 2 to 3 | fighters at the broken door, no bolt, though several waded into water |
| Wizard 2 (by then level 4) | part of the army, level 2 to 4 | it came to us: fought on our floor |
| Wizard 4 (2625 HP) | about 18, mostly level 4 | 2 bolts in `stun` mode (12000 mana) plus fighters |
| Wizard 5 (3000 HP) | about 22, level 4 to 5 | all on (44,17); 1 stun bolt, then 5 bolts `spam` (30000 mana); heal between short waits |
| Lord Titus (12000 HP) | about 22, level 4 to 5 | all on (33,8); no bolt possible; fighters alone, within about 100 ticks |

- **Thunderbolt** costs 6000 mana and works only on our own land **[C]**. About 150 damage on a standing target, about 280 on one lying down **[O]**. A running `stun` order blocks a second order: cancel with `level_orders {"cancel":"thunderbolt"}` **[O]**. It was refused on Titus at (33,6), an enemy tile **[O]**.
- **Heal** costs 5000 mana for 16000 health **[C]**. `level_heal_fighters` ends once nobody is below the limit, so call it again after every short wait (24 to 40 ticks) in a fight **[O]**.
- Mana grew from 6000 to about 190000 with the claimed land (income 195 per second at tick 18000) **[O]**.

## Losses
- 9 fighters knocked out at Wizard 5 (5 Goblins, 2 Mistresses, Troll, Rogue). Causes: 7 level 5 Giants plus a level 5 Guard (8000 and 6000 HP) and fighters going from healthy to down between two heal calls **[O/G]**. The narrow bridge was not the cause: creatures do not block each other **[C]**. 4 extra imps (Create Imp) carried them off; afterwards nobody lay unconscious, but the army counted 1 Goblin and 1 Mistress fewer **[O]**, probably dead **[G]**.
- 3 to 4 more were down when Titus fell (no effect).
- 1 Goblin knocked out in the water at (45,29), not recovered; 1 Firefly down in the western fort; several imps killed where they walked to claim enemy-side tiles (west fort, (33,7)) **[O]**.

## Rooms, gold, food
- Own floor is very scarce at the start; dug-out gold ground is the building land later.
- Gold dug: (29,43), (32,39), (50,36..38), (43,31), (44,31..32), (26..29,27..30), (26..27,20..21), (27,19), (29,17), (33..34,16..17), (35,18), (38,17..19). Up to 35000 in store **[O]**. The 9000 gold Treasury in the far west was not needed.
- Pay days cost 6300 at first, 9000 to 12700 later. One pay day near tick 5000 emptied the store: dig east of the Portal before it.
- Forward Treasury (26..27,20..21) and (23..25,21), built about tick 16000.
- One Hatchery (9 tiles) fed about 16 fighters poorly: hunger and 1 to 2 angry around tick 15000. Build a second on the gold ground, here (26..29,27..29), and claim the one at (40..42,18..20) **[O]**.
- Training Room (12 tiles): only 0 to 2 trainees seen most of the time, and the Portal refused more Salamanders until it has room. Most fighters reached level 4.
- Lair: 3 Mistresses unhappy about beds around tick 17000; single tiles were added.
- Recruits: Goblins, Fireflies; Salamanders with the Training Room; Rogues with the Casino; a Skeleton from the Prison; 2 Dark Elves and 3 Mistresses of the neutral rooms became ours **[O]**.

## Enemy raids
- Thieves and Dwarves from the north-east onto the Portal area (about ticks 2500, 4060, 4400).
- A Dwarf and a Guard from the south-west near the Hatchery door (22,43) (about tick 4000).
- The Wizard 2 party walked through water to the Heart (5700 to 5960).
- A level 5 Giant with Dwarves into the Casino (about 11500).
- Level 4 Dwarf diggers from the Prison and the north bridge (11500 to 15400).
- Titus's party attacked imps at (31..33,7..11) from about 16700 and went back home.

## Pitfalls
- Water: fighters chase into it, and whoever is knocked out there is lost. Pick them up and drop them behind.
- Giants pile up at the Hero Gate (44,14..15): 1 around tick 3000, 4 around 14800, 7 at 17700 **[O]**. The later Wizard 5 is attacked, the harder **[G]**.

## Next time faster (all [G])
- Training Room, then Casino route at once; do not wait for training that hardly happens.
- Second Hatchery as soon as there are about 15 fighters.
- Attack Wizard 5 before the Giants pile up, with heals called more often, or draw only the Wizard onto our bridge and bolt him.
- Titus needs no preparation beyond a healthy army.

## Not tried
Library, Work Shop, Guard Room, Torture Chamber, traps and doors; the mystery boxes at (48,37), (17,13), (20,13); `level_boxes` and `level_open_box` can open them now, once their tile is yours. The last two lie in water.
