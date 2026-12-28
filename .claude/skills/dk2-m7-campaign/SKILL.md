---
name: dk2-m7-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 7 (M7, start argument level7) as OpenKeeper runs it: coordinates of Heart, neutral rooms and gold, the Giants, the lava route to the Lord's castle and how the level was won. Use it to steer an M7 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M7 (level7), won once

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

From one won run **[O]** (tick 13985, about 3500 s). Coordinates [x, y], map 73x49.

## Goal
Kill the Lord Of The Land (12000 HP) in his castle in the south-east, about (55,36..38). No speech names it outright **[G]**; the win came while bolting him. Speeches 3 and 5 speak of his fort and its passages.

## Start
- Heart (3..7,13..17), Portal (4..6,9..11), 4 imps, no gold.
- A dead keeper's Heart (20..24,11..15) with 3 Giants (4000 HP). Its rooms are free to claim: Hatchery (20..24,5..9), Work Shop (16..18,6..9), Lair (14..18,11..15), Library (26..28,8..10), Portal (26..28,12..14), Training Room (17..19,17..19), Torture Chamber (21..23,17..19), Treasury (25..27,17..19). Its Heart stores gold too.
- Gold: (8,15), (2,14), (14..17,2..4).
- Own rooms that worked: Lair (4..8,19..22), Training Room (11..14,5..7 and 11..13,8).

## Course
1. Imps claim toward the neutral rooms and lose a few to the Giants, who later march into the base. Young fighters and Thunderbolts on our land kill them.
2. East from (25,6): Giants at about (40,5) and (45,9), Wizard (47,7). One or two bolts plus a few fighters each.
3. More Giants (levels 1-2) walk into the base and reach the Heart: keep fighters and mana at home.
4. Guard Room (53..56,6..10) with 4 Guards. Claiming it brings Dark Elves.
5. Behind it locked doors (55,11), (56,14): put the Call to Arms on the next target beyond them, the army breaks the doors on the way (10000 mana).
6. Lava at (59,17), Wizard behind it; Hero Barricades (58/60,19); door (56,24).
7. Giants, Wizards and a Knight around (50..54,23..25). A small Hatchery there (50..52,23..25) fed the front.
8. Door (49,27), then down to (48,33). Lava at (51,32), wall (52..53,32..34) to dig.

## The castle
- The Lord has about 8 guards (Giants up to level 7, 10000 HP; Knights; Wizards), 68000 HP together. 14 fighters with 26000 HP are clearly weaker.
- Wooden Bridge (51,32) burns in about 30 s; the claimed tiles beyond it stay. No Stone Bridge was available.
- Imps dropped past the lava lured the group out onto our land. Then Thunderbolt the Lord again and again (mana 200000 was full).

## Thunderbolt and Heal
- Bolts need the target on our land. On Giants one bolt took thousands of HP (listed 150). The Lord lost far less per bolt.
- Heal restores a fighter fully.

## Pitfalls
- Imps auto-claim into enemy ground and die.
- Warlocks and Dark Elves turned angry, left or joined the heroes: beyond the lava at (59,17), with the Wooden Bridge burnt, they could reach neither a chicken nor the Treasury, mostly hunger (36 chickens sat at home) and later pay; one Warlock had no bed. Lava walkers that could walk home were picked up and dropped at the front again and again. Watch `level_summary.satisfaction`, build a small Hatchery beyond the lava or carry them home ("Satisfaction" in `dk2-gameplay`). **[O]**
- Call to Arms: every free creature walks to it; Salamanders cross lava directly.
