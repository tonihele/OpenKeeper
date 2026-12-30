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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Doors and traps the level places
 */
class DoorsTrapsLoadWorldTest {

    private WorldHarness w;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.doors.put(2, WorldFixtures.door((short) 2, 100, 400));
        w.traps.put(5, WorldFixtures.trap((short) 5, 200));
        w.fill(3, 4, 3, 4, WorldHarness.ROCK, WorldHarness.NEUTRAL);
        w.fill(5, 4, 5, 4, WorldHarness.ROCK, WorldHarness.NEUTRAL);
        w.things.put(Thing.Door.class, List.of(
                DoorFixtures.placedDoor((short) 2, 4, 4, KEEPER, Thing.Door.DoorFlag.LOCKED),
                DoorFixtures.placedDoor((short) 2, 6, 6, KEEPER, Thing.Door.DoorFlag.BLUEPRINT),
                DoorFixtures.placedDoor((short) 2, 7, 7, (short) 90, Thing.Door.DoorFlag.LOCKED)));
        w.things.put(Thing.Trap.class, List.of(
                WorldFixtures.trapThing((short) 5, KEEPER, 2, 2, 3),
                WorldFixtures.trapThing((short) 5, KEEPER, 3, 2, 0),
                WorldFixtures.trapThing((short) 5, (short) 90, 4, 2, 3)));
        w.start();
    }

    private List<com.simsilica.es.EntityId> of(Class type) {
        return new ArrayList<>(w.entityData.findEntities(null, type));
    }

    @Test
    void doorsOfTheLevelStandWhereTheyAreAllowedToStand() {
        // The one between walls stays, the other two fell: no walls around, and no such player
        List<com.simsilica.es.EntityId> doors = of(DoorComponent.class);
        assertEquals(1, doors.size());
        DoorComponent door = w.entityData.getComponent(doors.get(0), DoorComponent.class);
        assertTrue(door.locked);
        assertFalse(door.blueprint);
    }

    @Test
    void trapsOfTheLevelAreArmedOrBlueprintsByTheirShots() {
        List<com.simsilica.es.EntityId> traps = of(TrapComponent.class);
        assertEquals(2, traps.size());
        long blueprints = traps.stream().filter(t -> w.entityData.getComponent(t, TrapViewState.class).blueprint).count();
        assertEquals(1, blueprints, "No shots means the trap is only a blueprint");
        long armed = traps.stream().filter(t -> w.entityData.getComponent(t, Health.class) != null).count();
        assertEquals(1, armed);
        for (com.simsilica.es.EntityId trap : traps) {
            assertTrue(w.world.getTrapsController().isValidEntity(trap));
            assertNotNull(w.world.getTrapsController().createController(trap));
        }
        assertFalse(w.world.getTrapsController().isValidEntity(w.entityData.createEntity()));
    }
}
