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
package toniarts.openkeeper.game.controller.room.storage;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import static org.junit.jupiter.api.Assertions.*;

class LibraryRandomSlotTest {
    private static final Point A = new Point(1, 0);
    private static final Point B = new Point(0, 2);
    private static final Point C = new Point(2, 2);
    private final EntityData data = new DefaultEntityData();
    private final Set<EntityId> furniture = new LinkedHashSet<>();
    private final EntityId roomEntity = data.createEntity();
    private RoomSpellBookControl books;
    private RoomSpecialControl specials;

    LibraryRandomSlotTest() {
        RoomInstance instance = new RoomInstance(RoomFixtures.room((short) 1, 0));
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                instance.addCoordinate(new Point(x, y));
            }
        }
        for (Point p : new Point[]{A, B, C}) {
            furniture.add(item(p));
        }
        IRoomController room = (IRoomController) Proxy.newProxyInstance(
                IRoomController.class.getClassLoader(), new Class<?>[]{IRoomController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEntityId" -> roomEntity;
                    case "getOwnerId" -> (short) 1;
                    case "getRoomInstance" -> instance;
                    case "getFloorFurniture" -> furniture;
                    case "getFloorFurnitureCount" -> furniture.size();
                    case "getObjectControl" -> args[0] == ObjectType.SPECIAL ? specials : books;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        specials = new RoomSpecialControl(null, room, data, () -> 0) {
            @Override protected int getNumberOfAccessibleTiles() { return furniture.size(); }
        };
        books = new RoomSpellBookControl(null, room, data, () -> 0) {
            @Override protected int getNumberOfAccessibleTiles() { return furniture.size(); }
        };
    }

    private static RandomGenerator fixed(int value) {
        return new RandomGenerator() {
            @Override public long nextLong() { return 0; }
            @Override public int nextInt(int bound) { return value; }
        };
    }

    @Test
    void startsAtRandomTileAndTakesFirstBookcaseAtOrAfterIt() {
        assertEquals(A, books.findRandomStartSlot(fixed(0)));
        assertEquals(B, books.findRandomStartSlot(fixed(2)));
        assertEquals(C, books.findRandomStartSlot(fixed(7)));
    }

    @Test
    void wrapsToTheStartOfTheRoom() {
        books.addItem(item(C), C);
        books.addItem(item(C), C);
        assertEquals(A, books.findRandomStartSlot(fixed(8)));
    }

    @Test
    void fullShelvesGiveNull() {
        for (Point p : new Point[]{A, B, C}) {
            books.addItem(item(p), p);
            books.addItem(item(p), p);
        }
        assertNull(books.findRandomStartSlot(fixed(3)));
    }

    @Test
    void specialAndBookTogetherFillATile() {
        specials.addItem(item(C), C);
        books.addItem(item(C), C);
        assertEquals(A, books.findRandomStartSlot(fixed(8)));
    }

    private EntityId item(Point point) {
        EntityId item = data.createEntity();
        data.setComponent(item, new Position(0, new Vector3f(point.x, WorldUtils.FLOOR_HEIGHT, point.y)));
        return item;
    }
}
