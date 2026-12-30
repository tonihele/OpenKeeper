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

import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;
import static toniarts.openkeeper.game.controller.WorldHarness.ROCK;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;
import static toniarts.openkeeper.game.controller.WorldHarness.WORKSHOP_TERRAIN;

/**
 * Placing, selling and using doors and traps
 */
class GameWorldDoorsAndTrapsTest {

    private static final short DOOR_ID = 2;
    private static final short TRAP_ID = 5;
    private static final Point DOOR_TILE = new Point(4, 4);
    private static final Point TRAP_TILE = new Point(6, 6);

    private WorldHarness w;
    private GameWorldController world;
    private Door door;
    private Trap trap;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.fill(1, 3, 1, 3, WORKSHOP_TERRAIN, KEEPER);
        w.fill(3, 4, 3, 4, ROCK, WorldHarness.NEUTRAL);
        w.fill(5, 4, 5, 4, ROCK, WorldHarness.NEUTRAL);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 1000));
        door = WorldFixtures.door(DOOR_ID, 100, 400);
        trap = WorldFixtures.trap(TRAP_ID, 200);
        w.doors.put((int) DOOR_ID, door);
        w.traps.put((int) TRAP_ID, trap);
        w.settings.put(MiscType.TRAP_SELL_VALUE_PERCENTAGE_OF_COST, VariableFixtures.miscVariable(MiscType.TRAP_SELL_VALUE_PERCENTAGE_OF_COST, 25));
        world = w.start();
        w.playerControllers.get(KEEPER).getDoorControl().setTypeAvailable(door, true, true);
        w.playerControllers.get(KEEPER).getTrapControl().setTypeAvailable(trap, true, true);
    }

    private List<EntityId> doors() {
        EntitySet set = w.entityData.getEntities(DoorComponent.class);
        try {
            return new ArrayList<>(set.getEntityIds());
        } finally {
            set.release();
        }
    }

    private List<EntityId> traps() {
        EntitySet set = w.entityData.getEntities(TrapComponent.class);
        try {
            return new ArrayList<>(set.getEntityIds());
        } finally {
            set.release();
        }
    }

    @Test
    void placingADoorLeavesABlueprintAndTakesTheGold() {
        world.placeDoor(DOOR_ID, DOOR_TILE, KEEPER);

        List<EntityId> placed = doors();
        assertEquals(1, placed.size());
        DoorComponent component = w.entityData.getComponent(placed.get(0), DoorComponent.class);
        assertTrue(component.blueprint);
        assertEquals(DOOR_ID, component.doorId);
        assertEquals(KEEPER, w.entityData.getComponent(placed.get(0), Owner.class).ownerId);
        assertEquals(900, w.keepers.get(KEEPER).getGold());
    }

    @Test
    void doorPlacementIsRefusedWhenTheRulesAreBroken() {
        w.keepers.get(KEEPER).setGold(50);
        world.placeDoor(DOOR_ID, DOOR_TILE, KEEPER);
        assertTrue(doors().isEmpty(), "Too poor");
        w.keepers.get(KEEPER).setGold(1000);

        world.placeDoor(DOOR_ID, new Point(7, 7), KEEPER);
        assertTrue(doors().isEmpty(), "Not between walls");

        world.placeDoor((short) 77, DOOR_TILE, KEEPER);
        world.placeDoor(DOOR_ID, new Point(-1, 40), KEEPER);
        world.placeDoor(DOOR_ID, DOOR_TILE, (short) 55);
        world.placeDoor(DOOR_ID, DOOR_TILE, RIVAL);
        assertTrue(doors().isEmpty(), "Unknown door, tile, player or a keeper without the door");

        w.playerControllers.get(KEEPER).getDoorControl().setTypeAvailable(door, true, false);
        world.placeDoor(DOOR_ID, DOOR_TILE, KEEPER);
        assertTrue(doors().isEmpty(), "Not researched yet");
        w.playerControllers.get(KEEPER).getDoorControl().setTypeAvailable(door, true, true);

        world.placeDoor(DOOR_ID, DOOR_TILE, KEEPER);
        w.positioned.addAll(doors());
        world.placeDoor(DOOR_ID, DOOR_TILE, KEEPER);
        assertEquals(1, doors().size(), "The tile is taken");
    }

    @Test
    void soldDoorsReturnAPartOfTheCost() {
        world.placeDoor(DOOR_ID, DOOR_TILE, KEEPER);
        w.positioned.addAll(doors());
        int before = w.keepers.get(KEEPER).getGold();
        w.settings.put(MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, VariableFixtures.miscVariable(MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, 40));

        w.sell(DOOR_TILE.x, DOOR_TILE.y, DOOR_TILE.x, DOOR_TILE.y, RIVAL);
        assertEquals(1, doors().size(), "Only the owner sells");

        w.sell(DOOR_TILE.x, DOOR_TILE.y, DOOR_TILE.x, DOOR_TILE.y, KEEPER);

        assertTrue(doors().isEmpty());
        assertEquals(before + 40, w.keepers.get(KEEPER).getGold());
    }

    @Test
    void builtDoorLocksAndUnlocksWhenTheOwnerInteractsWithIt() {
        world.placeDoor(DOOR_ID, DOOR_TILE, KEEPER);
        EntityId blueprint = doors().get(0);
        w.positioned.add(blueprint);

        world.interact(blueprint, KEEPER);
        assertFalse(w.entityData.getComponent(blueprint, DoorComponent.class).locked, "A blueprint can not be locked");

        world.getDoorsController().buildDoor(blueprint);
        world.interact(blueprint, RIVAL);
        assertFalse(w.entityData.getComponent(blueprint, DoorComponent.class).locked, "Not the owner");

        world.interact(blueprint, KEEPER);
        assertTrue(w.entityData.getComponent(blueprint, DoorComponent.class).locked);
        world.interact(blueprint, KEEPER);
        assertFalse(w.entityData.getComponent(blueprint, DoorComponent.class).locked);
    }

    @Test
    void trapsNeedAWorkshopAndGold() {
        world.placeTrap(TRAP_ID, TRAP_TILE, KEEPER);

        List<EntityId> placed = traps();
        assertEquals(1, placed.size());
        assertEquals(TRAP_ID, w.entityData.getComponent(placed.get(0), TrapComponent.class).trapId);
        assertEquals(800, w.keepers.get(KEEPER).getGold());

        w.positioned.add(placed.get(0));
        world.placeTrap(TRAP_ID, TRAP_TILE, KEEPER);
        assertEquals(1, traps().size(), "Taken");

        world.placeTrap((short) 99, TRAP_TILE, KEEPER);
        world.placeTrap(TRAP_ID, new Point(99, 99), KEEPER);
        world.placeTrap(TRAP_ID, new Point(5, 6), (short) 55);
        world.placeTrap(TRAP_ID, new Point(5, 6), RIVAL);
        assertEquals(1, traps().size());

        w.keepers.get(KEEPER).setGold(10);
        world.placeTrap(TRAP_ID, new Point(5, 6), KEEPER);
        assertEquals(1, traps().size(), "Too poor");
    }

    @Test
    void trapsAreSoldForTheirShare() {
        world.placeTrap(TRAP_ID, TRAP_TILE, KEEPER);
        EntityId placed = traps().get(0);
        w.positioned.add(placed);
        int before = w.keepers.get(KEEPER).getGold();

        w.sell(TRAP_TILE.x, TRAP_TILE.y, TRAP_TILE.x, TRAP_TILE.y, RIVAL);
        assertEquals(1, traps().size());
        w.sell(TRAP_TILE.x, TRAP_TILE.y, TRAP_TILE.x, TRAP_TILE.y, KEEPER);

        assertTrue(traps().isEmpty());
        assertNull(w.entityData.getComponent(placed, TrapComponent.class));
        assertEquals(before + 50, w.keepers.get(KEEPER).getGold());
        assertNotNull(world.getTrapsController());
    }
}
