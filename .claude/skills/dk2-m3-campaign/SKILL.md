---
name: dk2-m3-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 3 (M3, Greed, start argument level3) as OpenKeeper runs it: coordinates of Heart, Portal, gold, rooms and enemy keep, how the Portal is scripted, and how the Lord was killed. Use it to steer an M3 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M3 walkthrough (level3, Greed)

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

From playtests **[O]** unless tagged; **[G]** = read in the level script. Coordinates are `[x, y]`, times game seconds.

## Start

- Heart x 24–28, y 34–38 in a water moat; land bridges at (26,32) north, (26,40) south, row y 36 west (x 22–23) and east (x 29–31). 15 000 gold, 6 imps, speech 2 "mine all the gold".
- Portal x 25–27, y 28–30, neutral: tag wall (26,31), ours by about 80 s.
- Enemy keep in the north around (25,4–7): Lord of the Land 6000 HP, Knight 4000, Dwarves, a Thief. Hero Gates (25,4), (45,14), (9,13).
- Mostly water with dirt corridors (row y 22–23, x 13–35).
- Gold: (31–33,35–37) by the Heart, (25–27,24–25) (tag x 24, y 24–31 and (24–25,31)), (25–26,18–19), (18–19,20–21), (31–33,20–21), (31,20).

## Winning plan (won at 697 s)

1. **Rooms first:** Lair, Treasury, Hatchery 4x4, **Workshop 5x5**.
2. **Then mine all the gold.** When it is gone the Lord marches (speech 33, about 490 s) on our Heart (at the Portal (26,30) by 525 s).
3. Drop the fighters by the Heart (six Trolls at (24,34)) and Thunderbolt the Lord there; `level_status.result` says won.

Speech 33 fires when these veins are empty **[G]**: (32–33,35–37), (25–27,24–25), (25–26,18–19), (25,19), (18–19,19–21), (12–13,18–20), (31–32,20–21). Mine them only when ready.

## Build order and places

- 0 s: tag (26,31) and gold (31–33,35–37); Lair block x 16–21, y 35–37 (west, wall (21,36); claim (19,36) too); Hatchery block (26,41) plus x 24–28, y 42–44 (claimable only after (26,41) is dug).
- ~80–150 s: Treasury (32–33,35–37) 1800, Lair 5400, Hatchery 4500. Library x 16–21, y 38–40 (10 800) by ~330 s.
- Workshop x 16–18, y 41–43 and Training Room x 19–21, y 41–43 worked but were 3x3, too small under the room rule: **enlarge them** (4x4 coordinates not tried).
- The Heart holds 16 000, the first Treasury 18 000: a second one (30–31,35–37, 1200) is needed if you bank more.
- Lair extension holes at (18,36–37) stay claimed floor without a room: build Lair on them.
- Mana reaches 200 000; Thunderbolt is researched from the start.
- Traps: Sentry Traps at (24,24), (24,29) accepted, (25,26) refused (a room tile).

## The Portal is scripted **[G]**

- Claiming it closes the Portals and sends one Firefly 3 s later. Without a Workshop they reopen 20 s after the claim.
- Building the Workshop closes them again: one Troll comes 20 s later, they open 45 s after the Workshop.
- Scripted arrivals do not count in `level_status.portal.attracted` (0 of 15), and can arrive while `level_portal_creatures` says closed.
- Without a big enough room nothing came for 640 s despite Lair, Hatchery, Library, Treasury: the Workshop is what brings Trolls. Later Thieves and Dwarves joined.

## Kill and pitfalls

- Thunderbolt only on our land. If the Lord walks into our Lair (x 14–20, y 33–37) or our northern gold dig (25,20), bolt him there: about 20 casts for 6000 HP.
- Two casts on him at our own tiles (26,18), (27,19) were refused, cause unknown (perhaps a solid tile **[?]**).
- Imps wander into the keep ((26,9), (24,9), (29,8)) and die; Create Imp gets dearer.
- The east block x 35–37, y 34–38 stayed tagged but undug **[?]**.
- In two earlier runs the game quit during the last casts (about 1100 s), result unread.
