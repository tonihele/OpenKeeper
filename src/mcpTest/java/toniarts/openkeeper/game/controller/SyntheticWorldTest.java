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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.simsilica.es.EntityId;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.TaskComponent;

class SyntheticWorldTest {

    @Test
    void theWorkersFindWorkAndTimeMovesOnlyWhenStepped() {
        SyntheticWorld world = new SyntheticWorld(20, 16, 1);
        assertEquals(0, world.ticks());
        assertEquals(10, world.entityData().findEntities(null, CreatureComponent.class).size());

        world.step(40);

        assertEquals(40, world.ticks());
        assertEquals(10.0, world.game().getGameTimer().getGameTime(), 1e-9);
        assertTrue(world.errors().isEmpty(), () -> "errors: " + world.errors());
        long working = 0;
        for (EntityId creature : world.entityData().findEntities(null, CreatureComponent.class)) {
            if (world.entityData().getComponent(creature, TaskComponent.class) != null) {
                working++;
            }
        }
        assertTrue(working > 0, "some creature has a task");
        // The keeper's treasury holds the starting gold
        assertEquals(SyntheticWorld.STARTING_GOLD, world.game().getLevelInfo().getPlayer(SyntheticWorld.KEEPER).getGold());
    }

    @Test
    void theMapSizeIsBounded() {
        assertThrows(IllegalArgumentException.class, () -> new SyntheticWorld(SyntheticWorld.MIN_SIZE - 1, 16, 1));
        assertThrows(IllegalArgumentException.class, () -> new SyntheticWorld(20, SyntheticWorld.MAX_SIZE + 1, 1));
    }
}
