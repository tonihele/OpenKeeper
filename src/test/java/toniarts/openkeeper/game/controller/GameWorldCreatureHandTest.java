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
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;

/**
 * Creatures in the keeper's hand
 */
class GameWorldCreatureHandTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        world = w.start();
    }

    private EntityId spawn(short owner) {
        EntityId creature = world.getCreaturesController().spawnCreature(KNIGHT, owner, 1, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(creature);
        return creature;
    }

    @Test
    void ownerCanSlapACreatureAndNobodyElse() {
        EntityId creature = spawn(KEEPER);

        world.interact(creature, RIVAL);
        assertNull(w.entityData.getComponent(creature, Slapped.class));

        world.interact(creature, KEEPER);
        assertNotNull(w.entityData.getComponent(creature, Slapped.class));
        assertEquals(1, w.events.stream().filter(e -> e.length > 1 && e[1] == GameEventType.HAND_SLAP).count());
        assertEquals(1, w.events.stream().filter(e -> e.length > 1 && e[1] == GameEventType.SLAPPED).count());
    }

    @Test
    void creaturePickedUpLeavesTheWorldAndLandsWhereItIsDropped() {
        EntityId creature = spawn(KEEPER);

        world.pickUp(creature, KEEPER);

        assertEquals(creature, w.playerControllers.get(KEEPER).getHandControl().peek());
        assertNotNull(w.entityData.getComponent(creature, InHand.class));
        assertNull(w.entityData.getComponent(creature, Position.class));
        assertNull(w.entityData.getComponent(creature, CreatureAi.class));

        world.drop(creature, new Point(5, 5), new Vector2f(5.2f, 5.4f), null, KEEPER);

        assertTrue(w.playerControllers.get(KEEPER).getHandControl().isEmpty());
        assertNull(w.entityData.getComponent(creature, InHand.class));
        Position position = w.entityData.getComponent(creature, Position.class);
        assertEquals(5.2f, position.position.x, 0.001f);
        assertEquals(5.4f, position.position.z, 0.001f);
        assertNotNull(w.entityData.getComponent(creature, CreatureFall.class), "It falls from the hand");
        assertEquals(KEEPER, w.entityData.getComponent(creature, Owner.class).controlId);
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == GameEventType.PICKED_UP));
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == GameEventType.DROPPED));
    }

    @Test
    void enemyCreaturesCanNotBePickedUp() {
        EntityId enemy = spawn(RIVAL);

        world.pickUp(enemy, KEEPER);

        assertTrue(w.playerControllers.get(KEEPER).getHandControl().isEmpty());
    }

    @Test
    void creatureIsOnlyDroppedWhenItIsTheOneOnTopOfTheHand() {
        EntityId first = spawn(KEEPER);
        EntityId second = spawn(KEEPER);
        world.pickUp(first, KEEPER);
        world.pickUp(second, KEEPER);

        world.drop(first, new Point(5, 5), new Vector2f(5, 5), null, KEEPER);
        assertEquals(second, w.playerControllers.get(KEEPER).getHandControl().peek());
        assertEquals(2, w.playerControllers.get(KEEPER).getHandControl().getCount());

        // Rock can't be dropped on
        world.drop(second, new Point(0, 0), new Vector2f(0, 0), null, KEEPER);
        assertEquals(2, w.playerControllers.get(KEEPER).getHandControl().getCount());
    }
}
