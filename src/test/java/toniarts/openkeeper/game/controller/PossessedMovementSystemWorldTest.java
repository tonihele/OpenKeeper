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
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.logic.PossessedMovementSystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Possessed creatures walk as their keeper steers them, but not through walls
 */
class PossessedMovementSystemWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private PossessedMovementSystem system;
    private EntityId creature;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        GameWorldController world = w.start();
        creature = world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 1, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);
        w.entityData.setComponent(creature, new Possessed(0, 0));
        system = new PossessedMovementSystem(w.entityData, world.getMapController(), w.positions(), world.getCreaturesController());
    }

    private Position position() {
        return w.entityData.getComponent(creature, Position.class);
    }

    @Test
    void creatureWalksInTheGivenDirectionAtTheGivenSpeed() {
        w.entityData.setComponent(creature, new PossessedMovement(new Vector2f(1, 0), 1.5f, 0f, 2f));

        system.processTick(0.5f);

        assertEquals(5f, position().position.x, 0.001f);
        assertEquals(4f, position().position.z, 0.001f);
        assertEquals(1.5f, position().rotation, 0.001f);
    }

    @Test
    void standingStillOnlyTurns() {
        w.entityData.setComponent(creature, new PossessedMovement(Vector2f.ZERO, 0.7f, 0f, 2f));
        float x = position().position.x;

        system.processTick(0.5f);

        assertEquals(x, position().position.x);
        assertEquals(0.7f, position().rotation, 0.001f);
    }

    @Test
    void wallsStopTheCreatureAtTheCentreOfItsTile() {
        w.entityData.setComponent(creature, new PossessedMovement(new Vector2f(1, 1), 0f, 0f, 4f));

        for (int i = 0; i < 100; i++) {
            system.processTick(0.1f);
        }

        // The rock at x 8 and z 8 is the last thing, the creature stays inside the last floor tile
        assertTrue(position().position.x < 7.5f && position().position.x >= 7f, "x " + position().position.x);
        assertTrue(position().position.z < 7.5f && position().position.z >= 7f, "z " + position().position.z);

        // Walking the other way works again
        w.entityData.setComponent(creature, new PossessedMovement(new Vector2f(-1, 0), 0f, 0f, 1f));
        system.processTick(1f);
        assertTrue(position().position.x < 7f);
    }

    @Test
    void entitiesWithoutAPositionAreSkipped() {
        w.entityData.removeComponent(creature, Position.class);
        w.entityData.setComponent(creature, new PossessedMovement(new Vector2f(1, 0), 0f, 0f, 1f));

        system.processTick(1f);

        assertTrue(w.entityData.getComponent(creature, Position.class) == null);
        system.start();
        system.stop();
    }
}
