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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.storage.RoomCorpseControl;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GraveyardControllerBodyTakeoverTest {

    private static final short OWNER = 3;

    @Test
    void bodiesOnTheRoomTilesChangeOwnerAndOnlyFreeOnesAreReturned() {
        EntityData ed = new DefaultEntityData();
        List<Point> tiles = List.of(new Point(5, 5), new Point(5, 6));
        EntityId a = body(ed, 1, new Point(5, 5));
        EntityId b = body(ed, 3, new Point(5, 6));
        EntityId c = body(ed, 1, new Point(5, 6));
        ed.setComponent(c, new Stored(ed.createEntity(), ObjectType.CORPSE));
        EntityId d = body(ed, 1, new Point(9, 9));
        EntityId e = body(ed, 1, new Point(5, 5));
        ed.setComponent(e, new HauledBy(ed.createEntity()));

        assertEquals(List.of(a), GraveyardController.claimBodies(ed, lookup(ed), tiles, OWNER));

        assertEquals(OWNER, ed.getComponent(a, Owner.class).ownerId);
        assertEquals(OWNER, ed.getComponent(b, Owner.class).ownerId);
        assertEquals(OWNER, ed.getComponent(c, Owner.class).ownerId);
        assertEquals(1, ed.getComponent(d, Owner.class).ownerId);
        assertEquals(OWNER, ed.getComponent(e, Owner.class).ownerId);
    }

    @Test
    void onlyAsManyBodiesAsFitAreStored() {
        EntityData ed = new DefaultEntityData();
        EntityId room = ed.createEntity();
        IRoomController controller = (IRoomController) Proxy.newProxyInstance(
                IRoomController.class.getClassLoader(), new Class<?>[]{IRoomController.class},
                (proxy, method, args) -> method.getName().equals("getEntityId") ? room : (method.getName().equals("getOwnerId") ? (Object) OWNER : null));
        IKwdFile kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> null);
        IGameTimer timer = () -> 0.0;
        RoomCorpseControl control = new RoomCorpseControl(kwd, controller, ed, timer) {
            @Override
            protected List<Point> getCoordinates() {
                return new ArrayList<>(List.of(new Point(5, 5)));
            }

            @Override
            protected int getNumberOfAccessibleTiles() {
                return 1;
            }
        };
        EntityId first = body(ed, 1, new Point(5, 5));
        EntityId second = body(ed, 1, new Point(5, 5));
        List<EntityId> bodies = GraveyardController.claimBodies(ed, lookup(ed), List.of(new Point(5, 5)), OWNER);

        GraveyardController.storeBodies(ed, control, bodies);

        assertEquals(1, control.getCurrentCapacity());
        int stored = 0;
        for (EntityId id : List.of(first, second)) {
            Stored s = ed.getComponent(id, Stored.class);
            if (s != null) {
                stored++;
                assertEquals(room, s.room);
                assertEquals(new Vector3f(5, WorldUtils.FLOOR_HEIGHT, 5), ed.getComponent(id, Position.class).position);
            }
        }
        assertEquals(1, stored);
    }

    @Test
    void bodyUnderAnExtensionOfTheRoomIsTakenOver() {
        EntityData ed = new DefaultEntityData();
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room("Graveyard", (short) 14, (short) 1, Room.TileConstruction.NORMAL));
        roomInstance.setOwnerId(OWNER);
        roomInstance.addCoordinate(new Point(4, 4));
        IObjectsController objects = (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> ed.createEntity());
        GraveyardController graveyard = new GraveyardController(ed.createEntity(), ed, null, roomInstance, objects, () -> 0, lookup(ed));
        graveyard.construct();
        EntityId body = body(ed, 1, new Point(5, 5));

        for (int x = 4; x <= 6; x++) {
            for (int y = 4; y <= 6; y++) {
                if (x != 4 || y != 4) {
                    roomInstance.addCoordinate(new Point(x, y));
                }
            }
        }
        graveyard.construct();

        assertEquals(OWNER, ed.getComponent(body, Owner.class).ownerId);
        assertEquals(graveyard.getEntityId(), ed.getComponent(body, Stored.class).room);
    }

    @Test
    void whatIsLeftOfAGraveyardTakesItsOwnBodiesInAgain() {
        EntityData ed = new DefaultEntityData();
        IObjectsController objects = (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(),
                new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> ed.createEntity());
        GraveyardController graveyard = graveyard(ed, objects, 7);
        EntityId kept = body(ed, 1, new Point(5, 5));
        EntityId lost = body(ed, 1, new Point(5, 6));
        graveyard.construct();
        assertEquals(graveyard.getEntityId(), ed.getComponent(kept, Stored.class).room);
        assertEquals(graveyard.getEntityId(), ed.getComponent(lost, Stored.class).room);

        // An enemy takes the last row, the rest of the room becomes a new one
        graveyard.remove();
        assertNull(ed.getComponent(kept, Stored.class));
        assertEquals(Player.NEUTRAL_PLAYER_ID, ed.getComponent(kept, Owner.class).ownerId);
        GraveyardController rest = graveyard(ed, objects, 6);
        rest.construct();

        assertEquals(OWNER, ed.getComponent(kept, Owner.class).ownerId);
        assertEquals(rest.getEntityId(), ed.getComponent(kept, Stored.class).room);

        // Its tile is at the edge now, where no body is laid to rest
        assertNull(ed.getComponent(lost, Stored.class));
    }

    private static GraveyardController graveyard(EntityData ed, IObjectsController objects, int lastRow) {
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room("Graveyard", (short) 14, (short) 1, Room.TileConstruction.NORMAL));
        roomInstance.setOwnerId(OWNER);
        for (int x = 4; x <= 6; x++) {
            for (int y = 4; y <= lastRow; y++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }
        return new GraveyardController(ed.createEntity(), ed, null, roomInstance, objects, () -> 0, lookup(ed));
    }

    /**
     * Finds the entities by their position at the moment it is asked
     */
    private static IEntityPositionLookup lookup(EntityData ed) {
        return (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> ed.findEntities(null, Position.class).stream()
                        .filter(id -> WorldUtils.vectorToPoint(ed.getComponent(id, Position.class).position).equals(args[0]))
                        .toList());
    }

    private static EntityId body(EntityData ed, int owner, Point tile) {
        EntityId id = ed.createEntity();
        ed.setComponents(id, new CreatureComponent(), new Death(0), new Position(0, new Vector3f(tile.x + 0.2f, WorldUtils.FLOOR_HEIGHT, tile.y - 0.3f)),
                new Owner((short) owner, (short) owner));
        return id;
    }
}
