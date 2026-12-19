/*
 * Copyright (C) 2014-2018 OpenKeeper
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
package toniarts.openkeeper.game.controller;

import com.simsilica.es.EntityId;
import java.util.Collection;
import java.util.OptionalInt;
import toniarts.openkeeper.game.controller.door.IDoorController;
import toniarts.openkeeper.utils.Point;

/**
 * Handles doors
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public interface IDoorsController extends IEntityWrapper<IDoorController> {

    enum DoorCountMode { ALL, BLUEPRINTS, BUILT }

    /** Counts placed owned doors in the roster; type zero selects all types. */
    int getDoorCount(short playerId, short doorId, DoorCountMode mode);

    /**
     * Places a built, unlocked door, as a level script does (DKII.EXE script
     * action 0x518AD0, case 0x27). A door that can't stand on the tile falls
     * right away
     *
     * @param doorId the door
     * @param tile the tile to place it on
     * @param ownerId the owning keeper
     * @return the door entity
     */
    public EntityId addDoor(short doorId, Point tile, short ownerId);

    /**
     * Places a door blueprint. The door isn't built, it waits for its crate
     * from the workshop
     *
     * @param doorId the door
     * @param tile the tile to place it on
     * @param ownerId the owning keeper
     * @return the door entity
     */
    public EntityId addDoorBlueprint(short doorId, Point tile, short ownerId);

    /**
     * Builds the door of a blueprint when its crate is delivered
     *
     * @param blueprint the blueprint, nothing happens if it is not a blueprint
     * (anymore)
     */
    public void buildDoor(EntityId blueprint);

    /**
     * Holds a door open, even a locked one, for the level's door picked time
     * (DKII.EXE 0x4A6DF0)
     *
     * @param door the door, nothing happens if it is a blueprint
     */
    public void pickDoor(EntityId door);

    /**
     * Sells the keeper's door or door blueprint on the tile. The door is gone,
     * the caller returns the gold to the keeper
     *
     * @param entitiesOnTile the entities on the tile
     * @param playerId the selling keeper
     * @return the gold the sale returns, empty if the keeper has no door
     * there
     */
    public OptionalInt sellDoor(Collection<EntityId> entitiesOnTile, short playerId);

}
