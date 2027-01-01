---
name: dk2-m6-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 6 variant A (M6, start argument level6a) as OpenKeeper runs it: coordinates of Heart, rooms and gold, the hero waves, the bridge into Lord Ironhelm's castle and how the level was won. Use it to steer an M6 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M6 (Level6a), won once (about 8250 ticks)

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

From one won run **[O]**. Times are ticks. Level6b is not covered. Map 70x70.

## Objective
- Speeches 14, 3, 4, 5 (t6): Lord Ironhelm's castle is besieged; use the Mistress wisely.
- No explicit win goal is announced. The game ended `won` at t8246, while our army stood at (34,53) after attacking Lord Ironhelm (Lord of the Land, 10500 HP, moves about between (30..38, 59..65)). The Lord's entity was gone shortly after, so killing him is taken to be the goal. Not checked in the level script.

## Start state
- Heart (30..34,19..23), 7500 gold. 6 imps, 12 fighters (Mistresses, Goblins, Trolls, Warlocks).
- Rooms already built: Treasury (22..24,11..13), Prison (30..34,13..17), Library (26..28,14..17), Torture Chamber (36..38,14..17), Lair (24..28,19..23), Hatchery (36..40,19..23), Guard Rooms (26..28,25..28) and (40..43,26..28), Training Room (30..34,25..29), Work Shop (36..38,25..28).
- No Portal (`level_status.portal` capacity 0). More fighters come only from converted prisoners, Skeletons and the player-2 creatures at (16..18,4..6).
- Available from the start: all basic rooms, Wooden Bridge, Wooden Door, Barricade, Sentry Trap, Fear Trap, Create Imp, Thunderbolt, Possession. Heal came by research (speech 10, t480).

## Gold
- Seam next to the Treasury, (14..22,3..10), about 75000. Digging it frees the player-2 Trolls and Warlock, which then join.
- North (29..33,2..6), east (58..62,24..27). The first two were enough; we never ran short.

## Hero waves
- First at about t300 from the south through the water at (33,32). Then waves every few hundred ticks, from the south (33,31) and from the east (46,17..25). The largest (11 heroes) reached the Heart at about t6400 and took a quarter of its health.
- Heroes walk through water; no bridge protects you.
- Knocked-out heroes end up in the Prison and become Skeletons or converts: the army grew from 12 to 22.

## What worked
- Training Room runs by itself; the starting army reached level 4-5.
- Guard the outer ways, not only the Heart (house rule): Sentry and Fear Traps about (43..45,19..21), (27,29..30), (33,30); Wooden Doors at (27,24), (32,24), (29,21), (35,21); Skeletons beside the Fear Traps.
- Send only as many fighters as a wave needs (house rule).
- Knocked-out creatures: pick up an imp and drop it within 2 tiles of the body (house rule). Only works on our own land.
- Wooden Bridge (27,32..34), 600 gold, is the way in: imps claim on to (27,40), the Hero Barricade is at (27,41)/(29,41).
- Then keep dropping the army on the claimed tile nearest to the Lord and a few imps with it, so the claimed land grows: at t6660 the front was (33,43), at t8190 (34,53). No Call to Arms is needed.
- Thunderbolt only works on targets standing on own land; mana was plentiful (170000+) from the middle of the level on.

## Pitfalls
- Using only a few bolts while heroes reach the Heart costs Heart health; cast early.
- A big wave can destroy Lair and Prison tiles; order them again with `level_build_room`.
- Prisoners in your Prison can be picked up and dropped in the Torture Chamber (see `dk2-gameplay`, "Converting prisoners"). Heal works on them.
- The Portals bring nothing on this level: it has no creature pool (`level_portal_creatures` says so).
