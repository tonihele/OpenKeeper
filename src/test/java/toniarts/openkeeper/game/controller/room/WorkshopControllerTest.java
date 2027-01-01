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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.RoomFixtures.room;

class WorkshopControllerTest {

    private final EntityData entityData = new DefaultEntityData();
    private final List<Vector2f> pillars = new ArrayList<>();

    @Test
    void roomWithOneWorkBenchTakesTwoWorkers() {
        WorkshopController room = buildWorkshop(3);

        assertEquals(1, room.getFurnitureCount());
        assertEquals(2, room.getMaxCapacity(ObjectType.MANUFACTURER));
    }

    @Test
    void roomWithoutFurnitureTakesNoWorkers() {
        WorkshopController room = buildWorkshop(2);

        assertEquals(0, room.getFurnitureCount());
        assertEquals(0, room.getMaxCapacity(ObjectType.MANUFACTURER));
    }

    @Test
    void workerIsNotStoredInAWorkshopThatIsGone() {
        WorkshopController room = buildWorkshop(3);
        EntityId worker = entityData.createEntity();
        room.getObjectControl(ObjectType.MANUFACTURER).addItem(worker, null);

        // The room is extended, the worker is still in it
        room.construct();
        assertNotNull(entityData.getComponent(worker, Stored.class));
        assertEquals(1, room.getUsedCapacity(ObjectType.MANUFACTURER));

        room.remove();
        assertNull(entityData.getComponent(worker, Stored.class));
    }

    @Test
    void pillarsStandInTheOuterCornersOfTheRoom() {
        buildWorkshop(2);

        // DK II units, 4096 to a tile: 1531 and 1422 from the middle of the tile, so clear of the crate in the middle
        assertEquals(4, pillars.size());
        assertPillar(1, 1, -1422, -1531);
        assertPillar(1, 2, -1531, 1422);
        assertPillar(2, 1, 1531, -1422);
        assertPillar(2, 2, 1422, 1531);
    }

    @Test
    void noPillarWhereTheRoomGoesOnDiagonally() {
        buildWorkshop(List.of(new Point(1, 1), new Point(2, 2)));

        // Three corners each, not the ones where the two tiles touch
        assertEquals(6, pillars.size());
        assertPillar(1, 1, -1422, -1531);
        assertPillar(1, 1, 1531, -1422);
        assertPillar(1, 1, -1531, 1422);
        assertPillar(2, 2, 1422, 1531);
        assertPillar(2, 2, 1531, -1422);
        assertPillar(2, 2, -1531, 1422);
    }

    private void assertPillar(int x, int y, int offsetX, int offsetY) {
        Vector2f expected = WorldUtils.pointToVector2f(x, y).addLocal(offsetX / 4096f, offsetY / 4096f);
        assertTrue(pillars.stream().anyMatch(pillar -> pillar.distance(expected) < 0.001f), expected + " not in " + pillars);
    }

    private WorkshopController buildWorkshop(int size) {
        List<Point> tiles = new ArrayList<>();
        for (int x = 1; x <= size; x++) {
            for (int y = 1; y <= size; y++) {
                tiles.add(new Point(x, y));
            }
        }
        return buildWorkshop(tiles);
    }

    private WorkshopController buildWorkshop(List<Point> tiles) {
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(
                IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class},
                (proxy, method, args) -> {
                    if (!method.getName().equals("loadObject")) {
                        return null;
                    }
                    if (args[2] instanceof Vector2f pillar) {
                        pillars.add(pillar);
                        return entityData.createEntity();
                    }
                    return furniture(entityData, (int) args[2], (int) args[3]);
                });

        // Workshop objects in DK II: Steel Bucket, Anvil, Work Bench, Anvil, Steel Bucket
        RoomInstance roomInstance = new RoomInstance(room((short) 10, List.of((short) 16, (short) 15, (short) 46, (short) 15, (short) 16, (short) 0)));
        tiles.forEach(roomInstance::addCoordinate);

        WorkshopController room = new WorkshopController(entityData.createEntity(), entityData, null, roomInstance, objectsController, null);
        room.construct();
        return room;
    }

    private static EntityId furniture(EntityData entityData, int x, int y) {
        EntityId entityId = entityData.createEntity();
        entityData.setComponent(entityId, new Position(0, WorldUtils.pointToVector3f(x, y)));
        return entityId;
    }
}
