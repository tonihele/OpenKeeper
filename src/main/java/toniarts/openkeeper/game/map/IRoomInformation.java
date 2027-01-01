/*
 * Copyright (C) 2014-2024 OpenKeeper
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
package toniarts.openkeeper.game.map;

import com.simsilica.es.EntityId;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Casino;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.utils.Point;

/**
 * A kind of a room container with no editing functionalities
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface IRoomInformation {

    /**
     * Get the entity ID of this room
     *
     * @return
     */
    EntityId getEntityId();

    int getHealth();

    int getMaxHealth();

    Integer getHealthPercent();

    /**
     * Is room at full health
     *
     * @return true if full health
     */
    boolean isAtFullHealth();

    short getOwnerId();

    short getRoomId();

    /**
     * The room centre tile
     *
     * @return the room centre
     */
    Point getLocation();

    /**
     * Are we the dungeon heart? Data-driven (an entity-component check, not
     * a hardcoded room-type id) so it stays correct for modded room data.
     *
     * @return are we?
     */
    boolean isDungeonHeart();

    /**
     * Is this room instance destroyed?
     *
     * @see #isRemoved()
     * @return is the room destroyed
     */
    boolean isDestroyed();

    /**
     * Get maximum capacity by default storage type
     *
     * @return maximum capacity
     */
    int getMaxCapacity();

    /**
     * Get used capacity by default storage type
     *
     * @return current used capacity
     */
    int getUsedCapacity();

    /**
     * Get maximum capacity by the object type
     *
     * @param objectType the storage type
     * @return maximum capacity
     */
    int getMaxCapacity(AbstractRoomController.ObjectType objectType);

    /**
     * Get used capacity by the object type
     *
     * @param objectType the storage type
     * @return current used capacity
     */
    int getUsedCapacity(AbstractRoomController.ObjectType objectType);

    AbstractRoomController.ObjectType getDefaultStorageType();

    /**
     * How the wall pieces and the furniture along the walls are lined up
     *
     * @return the alignment, see {@link RoomInstance#getWallAlignment()}
     */
    default Point getWallAlignment() {
        return RoomInstance.UNALIGNED;
    }

    /**
     * How the Casino pays out
     *
     * @return the pay out, {@code null} if the room isn't a Casino
     */
    default Casino.PayOut getCasinoPayOut() {
        return null;
    }

    /**
     * Is the room an open Prison. Only an open Prison takes in captives
     *
     * @return true if the room is an open Prison
     */
    default boolean isPrisonOpen() {
        return false;
    }

    /**
     * Checks if the room have been removed from the plain of existence.
     * Meaning that the entity does not exist anymore...
     *
     * @return true if removed and this room instance should not be accessed by any means
     */
    boolean isRemoved();
}
