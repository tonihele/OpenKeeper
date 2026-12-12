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
package toniarts.openkeeper.game.controller.player;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.data.Keeper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The keeper's hand is a stack: the last thing picked up is on top and is
 * dropped first
 */
class PlayerHandControlTest {

    private static final short KEEPER = 3;

    private final EntityData entityData = new DefaultEntityData();
    private final PlayerHandControl hand = new PlayerHandControl(new Keeper(false, KEEPER), 3, entityData);

    @Test
    void theLastPickedUpIsOnTopAndDroppedFirst() {
        EntityId first = creature();
        EntityId second = creature();
        hand.push(first, 1);
        hand.push(second, 2);

        assertEquals(second, hand.peek());
        assertEquals(first, hand.peek(1));
        assertNull(hand.peek(2));
        assertEquals(2, entityData.getComponent(first, InHand.class).index);
        assertEquals(1, entityData.getComponent(second, InHand.class).index);

        assertEquals(second, hand.pop());
        assertNull(entityData.getComponent(second, InHand.class));
        assertEquals(first, hand.peek());
        assertNull(hand.peek(1));
        assertEquals(1, hand.getCount());

        assertEquals(first, hand.pop());
        assertTrue(hand.isEmpty());
        assertNull(hand.pop());
        assertNull(hand.peek());
    }

    @Test
    void aFullHandTakesNothingMore() {
        for (int i = 0; i < 3; i++) {
            hand.push(creature(), i);
        }

        assertTrue(hand.isFull());
        assertThrows(IllegalStateException.class, () -> hand.push(creature(), 3));
        assertEquals(3, hand.getCount());
    }

    private EntityId creature() {
        EntityId entityId = entityData.createEntity();
        entityData.setComponent(entityId, new CreatureComponent());
        return entityId;
    }
}
