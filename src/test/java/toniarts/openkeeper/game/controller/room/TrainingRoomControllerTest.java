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
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.RoomFixtures.roomWithObjects;

class TrainingRoomControllerTest {

    @Test
    void roomWithOneDummyTakesTwoTrainees() {
        TrainingRoomController room = buildTrainingRoom(3);

        assertEquals(1, room.getFurnitureCount());
        assertEquals(2, room.getMaxCapacity(ObjectType.TRAINEE));
    }

    @Test
    void roomWithoutDummiesTakesNoTrainees() {
        TrainingRoomController room = buildTrainingRoom(2);

        assertEquals(0, room.getFurnitureCount());
        assertEquals(0, room.getMaxCapacity(ObjectType.TRAINEE));
    }

    @Test
    void dummiesFaceTileSeededRandomDirections() {
        Map<Point, Float> rotations = new HashMap<>();
        EntityData entityData = new DefaultEntityData();
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(
                IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("loadObject") && args.length == 5) {
                        rotations.put(new Point((Integer) args[2], (Integer) args[3]), (Float) args[4]);
                    }
                    return method.getName().equals("loadObject") ? entityData.createEntity() : null;
                });
        RoomInstance roomInstance = new RoomInstance(roomWithObjects((short) 7, (short) 14, (short) 0, (short) 0, (short) 29, (short) 0, (short) 0));
        for (int x = 10; x < 15; x++) {
            for (int y = 20; y < 25; y++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }

        new TrainingRoomController(entityData.createEntity(), entityData, null, roomInstance, objectsController, null).construct();

        assertEquals(9, rotations.size());
        rotations.forEach((tile, rotation) -> assertEquals(
                AbstractRoomController.getTileRandom(tile, 0x800) * 2 * Math.PI / 2048, rotation, 1e-4));
        assertTrue(rotations.values().stream().distinct().count() > 1);
    }

    private static TrainingRoomController buildTrainingRoom(int size) {
        EntityData entityData = new DefaultEntityData();
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(
                IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class},
                (proxy, method, args) -> method.getName().equals("loadObject") ? entityData.createEntity() : null);

        // Training Room objects in DK II: Training Dummy on the floor, Training Target on the wall
        RoomInstance roomInstance = new RoomInstance(roomWithObjects((short) 7, (short) 14, (short) 0, (short) 0, (short) 29, (short) 0, (short) 0));
        for (int x = 1; x <= size; x++) {
            for (int y = 1; y <= size; y++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }

        TrainingRoomController room = new TrainingRoomController(entityData.createEntity(), entityData, null, roomInstance, objectsController, null);
        room.construct();
        return room;
    }
}
