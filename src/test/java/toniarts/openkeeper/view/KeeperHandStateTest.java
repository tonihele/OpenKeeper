/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.view;

import com.simsilica.es.EntityComponentListener;
import com.simsilica.es.EntityContainer;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.ViewType;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeeperHandStateTest {

    /**
     * The thing in the hand has a view control of its own that watches the
     * entity. Once dropped nobody needs it any more
     */
    @Test
    void droppedThingIsNoLongerWatched() throws Exception {
        Set<EntityComponentListener> listeners = new HashSet<>();
        DefaultEntityData entityData = new DefaultEntityData() {
            @Override
            public void addEntityComponentListener(EntityComponentListener listener) {
                super.addEntityComponentListener(listener);
                listeners.add(listener);
            }

            @Override
            public void removeEntityComponentListener(EntityComponentListener listener) {
                super.removeEntityComponentListener(listener);
                listeners.remove(listener);
            }
        };
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> GameObjectFixtures.gameObject("Gold"));
        KeeperHandState hand = new KeeperHandState(8, kwdFile, entityData, Player.KEEPER1_ID) {
            @Override
            protected void updateCursor() {
            }
        };
        var field = KeeperHandState.class.getDeclaredField("inHandLoader");
        field.setAccessible(true);
        EntityContainer<?> inHand = (EntityContainer<?>) field.get(hand);
        inHand.start();
        Set<EntityComponentListener> withEmptyHand = Set.copyOf(listeners);

        EntityId gold = entityData.createEntity();
        entityData.setComponent(gold, new InHand(0, Player.KEEPER1_ID, ViewType.OBJECT, (short) 1, 0));
        inHand.update();
        assertFalse(hand.isEmpty());

        entityData.removeComponent(gold, InHand.class);
        inHand.update();

        assertTrue(hand.isEmpty());
        assertEquals(withEmptyHand, listeners);
        entityData.close();
    }
}
