---
name: dk2-m4-campaign
description: Walkthrough of Dungeon Keeper 2 campaign level 4 (M4, start argument level4) as OpenKeeper runs it: coordinates of Heart, both Portals, gold, rooms, enemy waves, the dry route into Lord Ludwig's castle and how the level was won. Use it to steer an M4 playtest. For general gameplay see dk2-gameplay; for the MCP calls see openkeeper-playtest.
---

# M4 (level4)

Recorded in playtests of a development build of OpenKeeper; the current game can differ in details, so check the live state.

From one won run **[O]** (about 2040 s), so one way that worked. Coordinates are [x, y].

## Start
- Heart x22-26 / y52-56. 3000 gold, 4 imps. Heart holds 16000.
- Neutral Portal x23-25 / y42-44, neutral Guard Room x23-25 / y36-38, both straight north. Claim them first: dig x23-25, y46-50 (gold on the way).
- Side Guard Rooms: west x4-6 / y51-53, east x43-45 / y51-53.
- Enemy (heroes) Portal x23-25 / y23-25 behind a door at (24,27), 3 Guards (3000 HP).
- Lord Ludwig's castle: rows 1-8 behind water; he is "Lord Of The Land" (7500 HP).
- Hero Gates (waves): (1,51-53), (48,51-53), (14-15,28-29), (34-35,28-29), and two inside the castle at y2-3.

## Rooms
Available: Lair, Hatchery, Treasury, Library, Training Room, Work Shop. Not available: Guard Room (only claimable), Wooden Bridge and the rest. No new room type was seen being unlocked.

Layout that worked (all 5x5 unless noted):

| Room | Tiles | Note |
|---|---|---|
| Lair | x16-20, y52-56 | gold inside |
| Hatchery | x28-32, y52-56 | gold inside |
| Library | x16-20, y46-50 | access (21,48),(22,48) |
| Training Room | x28-32, y46-50 | access (26,48),(27,48) |
| Treasury | x22-26, y58-61 (5x4) | behind the Heart |
| Work Shop | x10-14, y52-56 | brings Trolls |

Build times in that run: Lair and Hatchery about 400 s, Library, Treasury and Training Room 620-660 s, Work Shop 730 s. Nothing was built before 400 s, earlier is better.

Portal creatures: Goblin, Dark Elf, Firefly; Warlock needs the Library, Troll the Work Shop. One Portal gives 15, two give 20.

## Course
1. Speech 1 (start): Ludwig and his warriors must be slain. The drawbridge is destroyed.
2. About 330 s: speech 20 (Guard Room). About 380 s: first 2 Dwarves at the Guard Room. Three Thunderbolts killed them (mana is plentiful, a bolt costs 6000).
3. About 500 s: speech 26 (creature panel).
4. 720-960 s: waves of Guard/Dwarf/Thief from the Hero Gates, also from the far west. Drop all fighters next to them and bolt them (only on own land).
5. About 1080 s: drop 10 fighters at (24,29) before the enemy Portal door; they break it and knock out the 3 Guards. **Meanwhile an east wave reached the Heart and killed 2 imps: keep some fighters at home.**
6. About 1300 s: speech 21 (second Portal claimed), speech 13 (Possession).
7. About 1690 s: speech 27 (old servant "Bob" on guard alone; possess a Dark Elf and shoot him). Ignored without harm.

## Way into the castle (no bridge, no wall to break)
North of the enemy Portal is Impenetrable Rock. Go east: dig (35,32), x38 y23-25, x34-37 y23, x34 y20-22, x34 y13-18, then (32,5). The imps claim a path up x34-35 into the castle from the east. Once it is claimed up to y5, drop all fighters at (33,5). Win came about 100 s later: killing Ludwig ended the level.

## Pitfalls
- Thunderbolt is refused on enemies off your land.
- `level_can_dig` answers `notExplored` for the north; tagging from the claimed side still works step by step.
- After the win the game exits by itself; "no game listens" is expected.
