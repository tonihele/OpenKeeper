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
package toniarts.openkeeper.game.logic;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A door that is shut pushes the creatures out of its doorway, like DK II's
 * door tick (DKII.EXE 0x4A55F0)
 */
public final class DoorPushSystem implements IGameLogicUpdatable {

    /**
     * A shut door adds 0x80 to the creature's speed every tick. With the
     * friction of 0.92 a tick it builds up to 1600, a step of 100/4096 of a
     * tile a tick
     */
    private static final float SHUT_DOOR_PUSH = 100f / 4096f;

    /**
     * A locked door sets the creature's speed to 0x2000, a step of an eighth of
     * a tile a tick
     */
    private static final float LOCKED_DOOR_PUSH = 1f / 8f;

    private final EntityData entityData;
    private final IEntityPositionLookup entityPositionLookup;
    private final IMapController mapController;
    private final IKwdFile kwdFile;
    private final EntitySet doorEntities;

    public DoorPushSystem(EntityData entityData, IEntityPositionLookup entityPositionLookup, IMapController mapController,
            IKwdFile kwdFile) {
        this.entityData = entityData;
        this.entityPositionLookup = entityPositionLookup;
        this.mapController = mapController;
        this.kwdFile = kwdFile;

        doorEntities = entityData.getEntities(new FieldFilter(DoorComponent.class, "blueprint", false),
                DoorComponent.class, DoorViewState.class, Position.class);
    }

    @Override
    public void processTick(float tpf) {
        doorEntities.applyChanges();
        for (Entity door : doorEntities) {
            DoorComponent doorComponent = door.get(DoorComponent.class);

            // A Barricade never opens or locks, it always pushes like a shut door
            boolean barricade = kwdFile.getDoorById(doorComponent.doorId).getFlags().contains(Door.DoorFlag.IS_BARRICADE);
            boolean locked = doorComponent.locked && !barricade;
            if (!barricade && !locked && door.get(DoorViewState.class).open) {
                continue;
            }

            // Every creature in the doorway is pushed, whoever owns it
            Position doorPosition = door.get(Position.class);
            Point tile = WorldUtils.vectorToPoint(doorPosition.position);
            for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(tile)) {
                Position position = entityData.getComponent(entityId, Position.class);
                if (position == null || entityData.getComponent(entityId, CreatureComponent.class) == null) {
                    continue;
                }

                if (locked && entityData.getComponent(entityId, Unconscious.class) == null) {

                    // A locked door sets the creature's speed, its own walk doesn't count
                    entityData.removeComponent(entityId, Navigation.class);
                    moveOutToNearerSide(entityId, position, tile, doorPosition.rotation != 0);
                } else if (entityData.getComponent(entityId, Navigation.class) == null) {

                    // The push of a shut door is small next to a walk, so only a creature standing is moved by it
                    pushAwayFromClosedSides(entityId, position, tile);
                }
            }
        }
    }

    /**
     * Moves the creature along the passage through the door toward the side
     * of the doorway it is on. At the very middle it goes to the north or west
     *
     * @param entityId the creature
     * @param position its position
     * @param tile the door tile
     * @param eastWest whether the passage goes east and west, the door is
     * turned to stand between walls north and south
     */
    private void moveOutToNearerSide(EntityId entityId, Position position, Point tile, boolean eastWest) {
        float offset = eastWest ? position.position.x - tile.x : position.position.z - tile.y;
        float step = offset > 0 ? LOCKED_DOOR_PUSH : -LOCKED_DOOR_PUSH;
        move(entityId, position, eastWest ? step : 0, eastWest ? 0 : step);
    }

    /**
     * Pushes the creature away from the middle of the doorway, only along the
     * passage through it. A side that has no way out moves the middle to its
     * edge, so the push goes toward the open side
     *
     * @param entityId the creature
     * @param position its position
     * @param tile the door tile
     */
    private void pushAwayFromClosedSides(EntityId entityId, Position position, Point tile) {
        boolean westClosed = isClosed(tile.x - 1, tile.y);
        boolean eastClosed = isClosed(tile.x + 1, tile.y);
        boolean northClosed = isClosed(tile.x, tile.y - 1);
        boolean southClosed = isClosed(tile.x, tile.y + 1);
        boolean xClosed = westClosed && eastClosed;
        boolean zClosed = northClosed && southClosed;
        float x = xClosed ? 0 : position.position.x - getMiddle(tile.x, westClosed, eastClosed);
        float z = zClosed ? 0 : position.position.z - getMiddle(tile.y, northClosed, southClosed);

        // Right in the middle the creature goes the way it faces, DK II doesn't keep it off the walls
        // but here a step doesn't run into them
        if (x == 0 && z == 0) {
            x = xClosed ? 0 : FastMath.sin(position.rotation);
            z = zClosed ? 0 : FastMath.cos(position.rotation);
        }
        float length = FastMath.sqrt(x * x + z * z);
        if (length > 0) {
            move(entityId, position, x / length * SHUT_DOOR_PUSH, z / length * SHUT_DOOR_PUSH);
        }
    }

    private static float getMiddle(int coordinate, boolean lowerClosed, boolean upperClosed) {
        float middle = coordinate;
        if (upperClosed) {
            middle += 0.5f;
        }
        if (lowerClosed) {
            middle -= 0.5f;
        }
        return middle;
    }

    /**
     * A side of the doorway has no way out if the tile there is solid or has
     * a door
     */
    private boolean isClosed(int x, int y) {
        IMapTileInformation mapTile = mapController.getMapData().getTile(x, y);
        if (mapTile == null) {
            return true;
        }
        Terrain terrain = mapController.getTerrain(mapTile);
        if (terrain == null || terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            return true;
        }
        for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(x, y)) {
            DoorComponent doorComponent = entityData.getComponent(entityId, DoorComponent.class);
            if (doorComponent != null && !doorComponent.blueprint) {
                return true;
            }
        }
        return false;
    }

    private void move(EntityId entityId, Position position, float x, float z) {
        Vector3f newPosition = new Vector3f(position.position.x + x, position.position.y, position.position.z + z);
        entityData.setComponent(entityId, new Position(position.rotation, newPosition));
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        doorEntities.release();
    }

}
