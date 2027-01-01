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
package toniarts.openkeeper.game.controller.room;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Dungeon Heart starts with the health set for it in the level editor.
 */
class HeartInitialHealthTest {

    private static final int HEART_HEALTH = 10000;

    private final EntityData entityData = new DefaultEntityData();
    private EntityId heartObject;

    @Test
    void heartStartsWithTheEditorHealth() {
        heart(1).constructObjects();

        assertEquals(100, entityData.getComponent(heartObject, Health.class).health);
        assertEquals(HEART_HEALTH, entityData.getComponent(heartObject, Health.class).maxHealth);
    }

    @Test
    void heartWithoutEditorHealthStartsAtFullHealth() {
        heart(100).constructObjects();

        assertEquals(HEART_HEALTH, entityData.getComponent(heartObject, Health.class).health);
    }

    @Test
    void heartThatStartsDestroyedStoresNoGold() {
        FiveByFiveRotatedController heart = heart(0);
        heart.construct();
        assertFalse(heart.canStoreGold());

        heart = heart(100);
        heart.construct();
        assertTrue(heart.canStoreGold());
    }

    @Test
    void destroyedHeartLosesItsArchesAndSteps() {
        FiveByFiveRotatedController heart = heart(100);
        heart.construct();
        assertEquals(6, entityData.findEntities(null, ObjectComponent.class).size());

        heart.destroy();
        assertEquals(Set.of(heartObject), entityData.findEntities(null, ObjectComponent.class));
    }

    private FiveByFiveRotatedController heart(int initialHealth) {
        RoomInstance room = new RoomInstance(new Room(), RoomFixtures.roomThing(initialHealth));
        room.setDestroyed(initialHealth == 0);
        room.setOwnerId((short) 3);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 5; x++) {
                room.addCoordinate(new Point(x, y));
            }
        }
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> {
                    EntityId object = entityData.createEntity();
                    entityData.setComponent(object, new ObjectComponent((short) args[0], null));
                    if ((short) args[0] == FiveByFiveRotatedController.OBJECT_HEART_ID) {
                        entityData.setComponent(object, new Health(HEART_HEALTH, HEART_HEALTH));
                        heartObject = object;
                    }
                    return object;
                });
        return new FiveByFiveRotatedController(entityData.createEntity(), entityData, null, room, objectsController,
                Map.of(MiscType.MAX_GOLD_PER_DUNGEON_HEART_TILE, CreatureSleepFixtures.variable(MiscType.MAX_GOLD_PER_DUNGEON_HEART_TILE, 100)),
                null);
    }
}
