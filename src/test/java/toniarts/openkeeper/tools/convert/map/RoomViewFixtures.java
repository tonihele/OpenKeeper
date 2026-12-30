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
package toniarts.openkeeper.tools.convert.map;

import java.util.List;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.utils.Point;

/**
 * Rooms for the room construction tests, they need the package private setters
 */
public final class RoomViewFixtures {

    private RoomViewFixtures() {
    }

    /**
     * A room whose model pieces are named {@code resource + index}
     */
    public static Room room(String name, Room.TileConstruction construction, String resource) {
        Room room = RoomFixtures.room(name, construction);
        room.setRoomId((short) 99);
        room.setCompleteResource(WorldFixtures.artResource(resource, ArtResource.ArtResourceType.MESH, 0));
        return room;
    }

    /**
     * A room instance of the given tiles, optionally with a direction
     */
    public static RoomInstance instance(Room room, Thing.Room.Direction direction, List<Point> tiles) {
        Thing.Room thing = null;
        if (direction != null) {
            thing = RoomFixtures.roomThing(100);
            thing.setDirection(direction);
        }
        RoomInstance instance = new RoomInstance(room, thing);
        instance.addCoordinates(tiles);
        return instance;
    }

    public static WallSection wall(WallSection.WallDirection direction, Point... points) {
        return new WallSection(direction, List.of(points)); // skipcq: JAVA-W1035 the fixture builds the record the tests need
    }
}
