/* Copyright (C) 2026 OpenKeeper. SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.game.controller.room.storage;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The creatures that work in a Workshop or worship in a Temple are counted
 * by the room: each one takes a place while it is there and gives it back
 * when it leaves
 */
class RoomWorkerControlTest {

    private static final Point ANVIL = new Point(4, 4);
    private static final Point WORKBENCH = new Point(5, 3);

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId roomEntity = entityData.createEntity();
    private final EntityId anvil = furniture(ANVIL);
    private final EntityId workbench = furniture(WORKBENCH);

    @Test
    void aManufacturerWorksOnlyAtTheFurniture() {
        RoomManufacturerControl workshop = new RoomManufacturerControl(null, room(), entityData, () -> 0) {
            @Override
            protected int getNumberOfAccessibleTiles() {
                return getCoordinates().size();
            }
        };

        assertEquals(List.of(ANVIL, WORKBENCH), List.copyOf(workshop.getCoordinates()),
                "the floor furniture first, then the furniture on the walls");
        assertEquals(2, workshop.getMaxCapacity());

        EntityId worker = entityData.createEntity();
        assertSame(worker, workshop.addItem(worker, ANVIL));
        Stored stored = entityData.getComponent(worker, Stored.class);
        assertEquals(roomEntity, stored.room);
        assertEquals(ObjectType.MANUFACTURER, stored.objectType);
        assertEquals(1, workshop.getCurrentCapacity());

        workshop.removeItem(worker);
        assertNull(entityData.getComponent(worker, Stored.class));
        assertEquals(0, workshop.getCurrentCapacity());
        workshop.captured((short) 2);
        assertEquals(0, workshop.getCurrentCapacity(), "a captured Workshop keeps no workers");
    }

    @Test
    void aWorshipperIsCountedOnceAndOnlyWhileItIsThere() {
        RoomWorshipperControl temple = new RoomWorshipperControl(null, room(), entityData, () -> 0) {
            @Override
            protected int getNumberOfAccessibleTiles() {
                return 3;
            }
        };
        assertEquals(3, temple.getMaxCapacity());

        EntityId worshipper = entityData.createEntity();
        assertSame(worshipper, temple.addItem(worshipper, null));
        assertSame(worshipper, temple.addItem(worshipper, null));
        assertEquals(1, temple.getCurrentCapacity(), "the same worshipper takes one place");
        assertEquals(ObjectType.WORSHIPPER, entityData.getComponent(worshipper, Stored.class).objectType);

        EntityId stranger = entityData.createEntity();
        temple.removeItem(stranger);
        assertEquals(1, temple.getCurrentCapacity(), "one who never came gives no place back");

        temple.removeItem(worshipper);
        assertEquals(0, temple.getCurrentCapacity());
        assertNull(entityData.getComponent(worshipper, Stored.class));
        temple.captured((short) 2);
    }

    private EntityId furniture(Point tile) {
        EntityId entity = entityData.createEntity();
        entityData.setComponent(entity, new Position(0, new Vector3f(tile.x, WorldUtils.FLOOR_HEIGHT, tile.y)));
        return entity;
    }

    private IRoomController room() {
        return (IRoomController) Proxy.newProxyInstance(IRoomController.class.getClassLoader(),
                new Class<?>[]{IRoomController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEntityId" -> roomEntity;
                    case "getOwnerId" -> (short) 1;
                    case "getFloorFurniture" -> Set.of(anvil);
                    case "getFloorFurnitureCount" -> 1;
                    case "getWallFurniture" -> Set.of(workbench);
                    case "getWallFurnitureCount" -> 1;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
