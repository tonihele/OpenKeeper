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
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * Taking gold from the treasury to the hand and dropping it back
 */
class GameWorldHandGoldTest {

    private WorldHarness w;
    private GameWorldController world;
    private PlayerHandControl hand;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 1200));
        world = w.start();
        hand = w.playerControllers.get(KEEPER).getHandControl();
    }

    @Test
    void goldTakenToTheHandIsLimitedByThePileSizeAndLeavesTheTreasury() {
        world.getGold(2000, KEEPER);

        EntityId pile = hand.peek();
        assertNotNull(pile);
        assertEquals(500, w.entityData.getComponent(pile, Gold.class).gold, "The pile outside the treasury has a limit");
        assertEquals(700, w.keepers.get(KEEPER).getGold());
    }

    @Test
    void notEnoughGoldMakesASmallerPileAndNoneMakesNothing() {
        w.keepers.get(KEEPER).setGold(0);
        world.getGold(300, KEEPER);
        assertTrue(hand.isEmpty());

        w.keepers.get(KEEPER).setGold(1200);
        world.getGold(100, KEEPER);
        assertEquals(100, w.entityData.getComponent(hand.peek(), Gold.class).gold);
    }

    @Test
    void goldDroppedOnATreasuryGoesBackToIt() {
        world.getGold(400, KEEPER);
        EntityId pile = hand.peek();

        world.drop(pile, new Point(2, 1), new Vector2f(2, 1), null, KEEPER);

        assertTrue(hand.isEmpty());
        assertEquals(1200, w.keepers.get(KEEPER).getGold());
        assertNull(w.entityData.getComponent(pile, ObjectComponent.class), "The pile of the hand is gone");
    }

    @Test
    void goldDroppedOnBareLandStaysThereAsALoosePile() {
        world.getGold(400, KEEPER);
        EntityId pile = hand.peek();

        world.drop(pile, new Point(5, 5), new Vector2f(5.5f, 5.5f), null, KEEPER);

        assertTrue(hand.isEmpty());
        assertEquals(800, w.keepers.get(KEEPER).getGold());
        long loosePiles = w.entityData.findEntities(null, Gold.class, ObjectComponent.class).stream()
                .filter(id -> w.entityData.getComponent(id, Gold.class).gold == 400)
                .count();
        assertEquals(1, loosePiles);
    }

    @Test
    void fullHandTakesNoMoreGold() {
        for (int i = 0; i < 8; i++) {
            world.getGold(10, KEEPER);
        }
        assertTrue(hand.isFull());
        int gold = w.keepers.get(KEEPER).getGold();

        world.getGold(10, KEEPER);

        assertEquals(gold, w.keepers.get(KEEPER).getGold());
    }
}
