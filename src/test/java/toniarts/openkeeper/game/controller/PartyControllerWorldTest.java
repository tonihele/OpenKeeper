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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector2f;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.creature.IPartyController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.creature.PartyType;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hero parties: members, leader and what they can do together
 */
class PartyControllerWorldTest {

    private static final short DWARF = 14;
    private static final short THIEF = 18;

    private WorldHarness w;
    private GameWorldController world;
    private ICreaturesController creatures;
    private Thing.GoodCreature leaderMember;
    private Thing.GoodCreature followerMember;

    @BeforeEach
    void setUp() {
        start(false);
    }

    private void start(boolean workerThief) {
        w = new WorldHarness();
        w.addCreature(DWARF);
        Creature thief = w.addCreature(THIEF);
        if (workerThief) {
            thief.getFlags().add(Creature.CreatureFlag.IS_WORKER);
        }
        leaderMember = WorldFixtures.goodCreature(DWARF, Thing.Creature.CreatureFlag.LEADER);
        followerMember = WorldFixtures.goodCreature(THIEF, Thing.Creature.CreatureFlag.FOLLOWER);
        w.things.put(Thing.HeroParty.class, List.of(WorldFixtures.heroParty((short) 3, "Raiders", 21, leaderMember, followerMember)));
        world = w.start();
        creatures = world.getCreaturesController();
    }

    private IPartyController spawn() {
        creatures.spawnHeroParty((short) 3, PartyType.NONE, new Vector2f(4, 4));
        return creatures.getParty((short) 3);
    }

    @Test
    void partyKnowsItsOwnData() {
        IPartyController party = spawn();

        assertTrue(party.isCreated());
        assertEquals((short) 3, party.getPartyId());
        assertEquals(21, party.getTriggerId());
        assertEquals("Raiders", party.getName());
        assertEquals(PartyType.NONE, party.getType());
        assertEquals(2, party.getMembers().size());
        assertEquals(2, party.getActualMembers().size());
        assertEquals(toniarts.openkeeper.tools.convert.map.Player.GOOD_PLAYER_ID, party.getOwnerId());
        assertSame(party, creatures.getPartyById(party.getId()));
        assertEquals(1, creatures.getParties().size());
    }

    @Test
    void leaderIsTheMemberWithTheLeaderFlagAndAFollowerTakesOverWhenItFalls() {
        IPartyController party = spawn();
        ICreatureController leader = party.getPartyLeader();
        assertEquals(DWARF, w.entityData.getComponent(leader.getEntityId(), toniarts.openkeeper.game.component.CreatureComponent.class).creatureId);
        assertTrue(party.isPartyLeader(leader));
        ICreatureController follower = party.getActualMembers().stream().filter(c -> !c.equals(leader)).findFirst().orElseThrow();
        assertFalse(party.isPartyLeader(follower));

        w.entityData.setComponent(leader.getEntityId(), new Unconscious(0));

        assertTrue(party.isPartyLeader(follower));
        assertEquals(follower, party.getPartyLeader());
    }

    @Test
    void partyWithoutWorkersCanNotTunnelOrFlyAndMovesInAllDirections() {
        IPartyController party = spawn();

        assertFalse(party.isWorkersAvailable());
        assertFalse(party.canFly());
        assertFalse(party.canWalkOnWater());
        assertFalse(party.canWalkOnLava());
        assertTrue(party.canMoveDiagonally());
        assertFalse(party.canBreakDoor(w.entityData.createEntity()));
    }

    @Test
    void partyWithAWorkerDigsItsWayAndAvoidsDiagonals() {
        start(true);
        IPartyController party = spawn();
        ICreatureController worker = party.getActualMembers().iterator().next();

        assertTrue(party.isWorkersAvailable());
        assertFalse(party.canMoveDiagonally());
        w.terrains.get(WorldHarness.ROCK).getFlags().add(toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.DWARF_CAN_DIG_THROUGH);
        assertEquals(5f, party.getCost(world.getMapController().getMapData().getTile(1, 1),
                world.getMapController().getMapData().getTile(0, 1), world.getMapController(), w.positions()), "A worker digs through rock");
        assertNotNull(worker);
    }

    @Test
    void incapacitatedMembersDoNotCount() {
        IPartyController party = spawn();
        party.getActualMembers().forEach(member -> w.entityData.removeComponent(member.getEntityId(), Health.class));

        // Nobody standing: every ability question gets the "nobody cannot" answer
        assertTrue(party.canFly());
        assertTrue(party.canWalkOnWater());
        assertTrue(party.canWalkOnLava());
        assertFalse(party.isWorkersAvailable());
    }

    @Test
    void partiesAreEqualByTheirIdsAndAReSpawnedPartyIsANewOne() {
        IPartyController first = spawn();
        creatures.spawnHeroParty((short) 3, PartyType.NONE, new Vector2f(5, 5));
        IPartyController second = creatures.getParty((short) 3);

        assertNotEquals(first, second);
        assertNotEquals(first.hashCode(), second.hashCode());
        assertEquals(first, first); // skipcq: JAVA-E1012 equals must be reflexive
        assertFalse(first.equals(null));
        assertFalse(first.equals("party"));
        assertNull(creatures.getPartyById(-5));
    }
}
