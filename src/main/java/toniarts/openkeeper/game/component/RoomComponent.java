/*
 * Copyright (C) 2014-2021 OpenKeeper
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
package toniarts.openkeeper.game.component;

import com.simsilica.es.EntityComponent;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.utils.Point;

/**
 * A base room component. This entity is a room
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class RoomComponent implements EntityComponent {

    public short roomId;
    public boolean destroyed = false;

    /**
     * Default storage type, maybe null
     */
    public AbstractRoomController.ObjectType defaultStorageType;

    /**
     * Room center, for convenience
     */
    public Point location;

    /**
     * How the wall pieces and the furniture along the walls are lined up, see
     * {@link RoomInstance#getWallAlignment()}
     */
    public Point wallAlignment = RoomInstance.UNALIGNED;

    public RoomComponent() {
        // For serialization
    }

    public RoomComponent(RoomComponent roomComponent) {
        roomId = roomComponent.roomId;
        destroyed = roomComponent.destroyed;
        defaultStorageType = roomComponent.defaultStorageType;
        location = roomComponent.location;
        wallAlignment = roomComponent.wallAlignment;
    }

    public RoomComponent(short roomId, boolean destroyed, Point location) {
        this(roomId, destroyed, null, location);
    }

    public RoomComponent(short roomId, boolean destroyed, AbstractRoomController.ObjectType defaultStorageType, Point location) {
        this.roomId = roomId;
        this.destroyed = destroyed;
        this.defaultStorageType = defaultStorageType;
        this.location = location;
    }

}
