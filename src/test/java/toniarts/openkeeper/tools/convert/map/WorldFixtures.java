/*
 * Copyright (C) 2014-2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper.  If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.tools.convert.map;

import java.util.EnumSet;
import java.util.List;

/**
 * Builds the rooms, players and trap definitions of a small synthetic world. Lives in the data classes' own package
 * because their setters are {@code protected} (parser-only).
 */
public final class WorldFixtures {

    private WorldFixtures() {
    }

    public static Room room(short roomId, String name, short terrainId, int cost, int returnPercentage,
            Room.TileConstruction construction, Room.RoomFlag... flags) {
        Room room = new Room();
        room.setRoomId(roomId);
        room.setName(name);
        room.setTerrainId(terrainId);
        room.setCost(cost);
        room.setReturnPercentage((short) returnPercentage);
        room.setTileConstruction(construction);
        EnumSet<Room.RoomFlag> set = EnumSet.noneOf(Room.RoomFlag.class);
        set.addAll(List.of(flags));
        room.setFlags(set);
        room.setObjects(List.of((short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0));
        return room;
    }

    /**
     * Sets the objects of the room: three floor, then three wall objects
     */
    public static Room roomObjects(Room room, int... objectIds) {
        List<Short> objects = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            objects.add(i < objectIds.length ? (short) objectIds[i] : (short) 0);
        }
        room.setObjects(objects);
        return room;
    }

    public static GameLevel level(int ticksPerSecond) {
        GameLevel level = CreatureSleepFixtures.level(ticksPerSecond);
        level.setLvlFlags(EnumSet.noneOf(GameLevel.LevFlag.class));
        return level;
    }

    public static Player player(short playerId, int startingGold) {
        Player player = new Player();
        player.setPlayerId(playerId);
        player.setStartingGold(startingGold);
        player.setName("Player " + playerId);
        return player;
    }

    public static Thing.Room roomThing(int x, int y, int initialHealth) {
        return RoomFixtures.roomThing(initialHealth, x, y);
    }

    public static Terrain terrain(short terrainId, short destroyedTypeTerrainId, int maxHealth, Terrain.TerrainFlag... flags) {
        Terrain terrain = TerrainFixtures.terrain(terrainId, TerrainFixtures.flags(flags), 0, maxHealth, maxHealth, terrainId);
        terrain.setDestroyedTypeTerrainId(destroyedTypeTerrainId);
        return terrain;
    }

    public static void setLiquids(GameMap map, Terrain water, Terrain lava) {
        map.setWater(water);
        map.setLava(lava);
    }

    public static void setTile(GameMap map, int x, int y, short terrainId, short owner) {
        map.setTile(x, y, TerrainFixtures.tile(terrainId, owner));
    }

    public static Trap trap(short trapId, int goldCost) {
        Trap trap = new Trap();
        trap.setTrapId(trapId);
        trap.setGoldCost(goldCost);
        trap.setFlags(EnumSet.noneOf(Trap.TrapFlag.class));
        return trap;
    }

    public static Door door(short doorId, int goldCost, int health) {
        Door door = DoorFixtures.door(doorId, goldCost, health);
        return door;
    }

    public static Creature creature(short creatureId, Creature.CreatureFlag... flags) {
        EnumSet<Creature.CreatureFlag> set = EnumSet.noneOf(Creature.CreatureFlag.class);
        set.addAll(List.of(flags));
        Creature creature = ShotFixtures.creature(creatureId, set, EnumSet.noneOf(Creature.CreatureFlag3.class));
        creature.setMeleeAttackType(Creature.AttackType.MELEE_BLUNT);
        creature.setSpells(List.of());
        creature.getAttributes().setHp(100);
        creature.getAttributes().setMaxGoldHeld(1000);
        creature.getAttributes().setSpeed(2f);
        creature.getAttributes().setRunSpeed(4f);
        creature.getAttributes().setShuffleSpeed(1f);
        creature.getAttributes().setPossessionManaCost((short) 50);
        return creature;
    }

    public static KeeperSpell spell(short spellId, int manaCost, float rechargeTime, short shotTypeId,
            KeeperSpell.CastRule castRule, KeeperSpell.TargetRule targetRule) {
        KeeperSpell spell = ShotFixtures.keeperSpell(castRule, targetRule, manaCost, rechargeTime, spellId);
        spell.setShotTypeId(shotTypeId);
        spell.setFlags(EnumSet.noneOf(KeeperSpell.KeeperSpellFlag.class));
        return spell;
    }

    public static Variable.Availability availability(int playerId, Variable.Availability.AvailabilityType type, int typeId,
            Variable.Availability.AvailabilityValue value) {
        Variable.Availability availability = new Variable.Availability();
        availability.setPlayerId(playerId);
        availability.setType(type);
        availability.setTypeId(typeId);
        availability.setValue(value);
        return availability;
    }

    public static Variable.PlayerAlliance alliance(int playerOne, int playerTwo) {
        Variable.PlayerAlliance alliance = new Variable.PlayerAlliance();
        alliance.setPlayerIdOne(playerOne);
        alliance.setPlayerIdTwo(playerTwo);
        return alliance;
    }

    /** A spell with a research time: it can be researched unless the level says otherwise */
    public static KeeperSpell researchableSpell(short spellId, int researchTime) {
        KeeperSpell spell = spell(spellId, 100, 5f, (short) 7, KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.LAND);
        spell.setBonusRTime(researchTime);
        return spell;
    }

    public static Thing.GoodCreature goodCreature(short creatureId, Thing.Creature.CreatureFlag role) {
        Thing.GoodCreature member = new Thing.GoodCreature();
        member.setCreatureId(creatureId);
        member.setLevel((short) 1);
        member.setInitialHealth(100);
        member.setFlags(EnumSet.of(role));
        return member;
    }

    public static Thing.HeroParty heroParty(short id, String name, int triggerId, Thing.GoodCreature... members) {
        Thing.HeroParty party = new Thing.HeroParty();
        party.setId(id);
        party.setName(name);
        party.setTriggerId(triggerId);
        party.setHeroPartyMembers(List.of(members));
        return party;
    }

    public static Thing.Object objectThing(short objectId, short playerId, int x, int y, int money, int keeperSpellId, int triggerId) {
        Thing.Object object = new Thing.Object();
        object.setObjectId(objectId);
        object.setPlayerId(playerId);
        object.setPosX(x);
        object.setPosY(y);
        object.setMoneyAmount(money);
        object.setKeeperSpellId(keeperSpellId);
        object.setTriggerId(triggerId);
        return object;
    }

    private static void place(Thing.Creature creature, short creatureId, int x, int y, int gold) {
        creature.setCreatureId(creatureId);
        creature.setPosX(x);
        creature.setPosY(y);
        creature.setGoldHeld(gold);
    }

    public static Thing.GoodCreature placedHero(short creatureId, int x, int y, int health, Thing.Creature.CreatureFlag... flags) {
        Thing.GoodCreature hero = new Thing.GoodCreature();
        place(hero, creatureId, x, y, 0);
        hero.setLevel((short) 2);
        hero.setInitialHealth(health);
        hero.setTriggerId(0);
        EnumSet<Thing.Creature.CreatureFlag> set = EnumSet.noneOf(Thing.Creature.CreatureFlag.class);
        set.addAll(List.of(flags));
        hero.setFlags(set);
        hero.setFlags2(EnumSet.noneOf(Thing.Creature.CreatureFlag2.class));
        return hero;
    }

    public static Thing.GoodCreature tool(Thing.GoodCreature hero) {
        hero.setFlags2(EnumSet.of(Thing.Creature.CreatureFlag2.I_AM_A_TOOL));
        return hero;
    }

    public static Thing.GoodCreature diesInstantly(Thing.GoodCreature hero) {
        hero.setFlags2(EnumSet.of(Thing.Creature.CreatureFlag2.DIES_INSTANTLY));
        return hero;
    }

    public static Thing.NeutralCreature placedNeutral(short creatureId, int x, int y) {
        Thing.NeutralCreature neutral = new Thing.NeutralCreature();
        place(neutral, creatureId, x, y, 0);
        neutral.setLevel((short) 1);
        neutral.setInitialHealth(100);
        neutral.setTriggerId(0);
        neutral.setFlags(EnumSet.of(Thing.Creature.CreatureFlag.WILL_FIGHT));
        return neutral;
    }

    public static Thing.KeeperCreature placedKeeperCreature(short creatureId, short playerId, int x, int y, int gold) {
        Thing.KeeperCreature creature = new Thing.KeeperCreature();
        place(creature, creatureId, x, y, gold);
        creature.setPlayerId(playerId);
        creature.setLevel((short) 3);
        creature.setInitialHealth(100);
        creature.setFlags(EnumSet.of(Thing.Creature.CreatureFlag.WILL_FIGHT));
        return creature;
    }

    public static Thing.DeadBody deadBody(short creatureId, short playerId, int x, int y) {
        Thing.DeadBody body = new Thing.DeadBody();
        place(body, creatureId, x, y, 0);
        body.setPlayerId(playerId);
        return body;
    }

    public static Terrain terrain(short terrainId, short destroyedTypeTerrainId, int maxHealth, int goldValue, Terrain.TerrainFlag... flags) {
        Terrain terrain = TerrainFixtures.terrain(terrainId, TerrainFixtures.flags(flags), goldValue, maxHealth, maxHealth, terrainId);
        terrain.setDestroyedTypeTerrainId(destroyedTypeTerrainId);
        return terrain;
    }

    public static Thing.Trap trapThing(short trapId, short playerId, int x, int y, int shots) {
        Thing.Trap trap = new Thing.Trap();
        trap.setTrapId(trapId);
        trap.setPlayerId(playerId);
        trap.setPosX(x);
        trap.setPosY(y);
        trap.setNumberOfShots((short) shots);
        return trap;
    }

    public static GameObject withSpeed(GameObject object, float speed) {
        object.setSpeed(speed);
        return object;
    }

    public static ArtResource artResource(String name, ArtResource.ArtResourceType type, int fps, ArtResource.ArtResourceFlag... flags) {
        ArtResource resource = new ArtResource();
        resource.setName(name);
        resource.setType(type);
        EnumSet<ArtResource.ArtResourceFlag> set = EnumSet.noneOf(ArtResource.ArtResourceFlag.class);
        set.addAll(List.of(flags));
        resource.setFlags(set);
        resource.setData(ArtResource.KEY_FPS, fps);
        resource.setData(ArtResource.KEY_FRAMES, 4);
        resource.setData(ArtResource.KEY_WIDTH, 1);
        return resource;
    }

}
