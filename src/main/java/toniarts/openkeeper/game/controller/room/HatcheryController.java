/*
 * Copyright (C) 2014-2016 OpenKeeper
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
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.ChickenGenerator;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.room.storage.RoomFoodControl;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Utils;

/**
 * The hatchery
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class HatcheryController extends NormalRoomController implements IChickenGenerator {

    private static final int TILES_PER_COOP = 6;
    private static final int MAX_COOPS = 36;

    private final IGameTimer gameTimer;
    private final IEntityPositionLookup entityPositionLookup;
    private RoomFoodControl roomFoodControl;

    public HatcheryController(EntityId entityId, EntityData entityData, IKwdFile kwdFile, RoomInstance roomInstance, IObjectsController objectsController, IGameTimer gameTimer, IEntityPositionLookup entityPositionLookup) {
        super(entityId, entityData, kwdFile, roomInstance, objectsController, ObjectType.FOOD);

        this.gameTimer = gameTimer;
        this.entityPositionLookup = entityPositionLookup;
        entityData.setComponent(entityId, new ChickenGenerator(gameTimer.getGameTime()));
    }

    @Override
    public void construct() {
        super.construct();

        roomFoodControl = addObjectControl(new RoomFoodControl(kwdFile, this, entityData, gameTimer) {

            @Override
            protected int getNumberOfAccessibleTiles() {
                return roomInstance.getCoordinates().size();
            }
        });
        takeInChickens();
    }

    /**
     * Every chicken standing on a Hatchery belongs to it: when the room's
     * objects are set up again, on being built, changed or taken over, DK II
     * gives the chickens on its tiles to the room's owner and puts those that
     * are in no room in the room, the free-range chickens and another
     * keeper's alike (DKII.EXE 0x4DEB70, called from 0x4DE5D0)
     */
    private void takeInChickens() {
        if (entityPositionLookup == null) {
            // The lookup isn't there yet while the map's rooms are loaded
            return;
        }
        for (Point tile : roomInstance.getCoordinates()) {
            for (EntityId chicken : entityPositionLookup.getEntitiesInLocation(tile)) {
                ObjectComponent object = entityData.getComponent(chicken, ObjectComponent.class);
                if (object != null && object.objectId == ObjectsController.OBJECT_CHICKEN_ID
                        && entityData.getComponent(chicken, Stored.class) == null) {
                    roomFoodControl.addItem(chicken, tile);
                }
            }
        }
    }

    @Override
    public Point getEntranceCoordinate() {
        // TODO: Should be maybe random available point, where there are no coops
        return Utils.getRandomItem(roomInstance.getCoordinates());
    }

    @Override
    public double getLastSpawnTime() {
        return getEntityComponent(ChickenGenerator.class).lastSpawnTime;
    }

    @Override
    public boolean hasSpawned() {
        return getEntityComponent(ChickenGenerator.class).spawned;
    }

    @Override
    public void onSpawn(double time, EntityId spawnedEntityId) {
        entityData.setComponent(this.entityId, new ChickenGenerator(time, true));
        if (spawnedEntityId != null) {
            this.roomFoodControl.addItem(spawnedEntityId, start);
        }
    }

    @Override
    public void captured(short playerId) {
        super.captured(playerId);
        entityData.setComponent(entityId, new ChickenGenerator(gameTimer.getGameTime()));
        takeInChickens();
    }

    @Override
    protected void constructObjects() {
        super.constructObjects();

        // DK II (0x4DE220) places the coops itself, not through the generic floor furniture.
        // The only objects we have are coops, so to allow maximum editability, all objects in the room generate chickens
        short coopId = roomInstance.getRoom().getObjects().get(0);
        for (Point tile : chooseCoopTiles(roomInstance.getCoordinates(), getCoopCount(roomInstance.getCoordinates().size()))) {
            EntityId coop = objectsController.loadObject(coopId, roomInstance.getOwnerId(), tile.x, tile.y);
            floorFurniture.add(coop);
            entityData.setComponent(coop, new ChickenGenerator());
        }
    }

    /**
     * Get the number of coops a hatchery of given size has
     *
     * @param tileCount the number of tiles in the hatchery
     * @return the number of coops
     */
    static int getCoopCount(int tileCount) {
        return Math.min(tileCount / TILES_PER_COOP, MAX_COOPS);
    }

    /**
     * Picks the coop tiles the way DK II does (0x4DE220): each coop goes on the
     * first room tile, in the given order, that has all its eight neighbours
     * in the room and no coop in them. When no tile qualifies, the rest of
     * the coops are left out.
     *
     * @param roomTiles the room tiles
     * @param count the number of coops wanted
     * @return the coop tiles
     */
    static List<Point> chooseCoopTiles(List<Point> roomTiles, int count) {
        Set<Point> room = new HashSet<>(roomTiles);
        List<Point> coops = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            Point found = null;
            for (Point p : roomTiles) {
                if (isCoopTile(room, coops, p)) {
                    found = p;
                    break;
                }
            }
            if (found == null) {
                break;
            }
            coops.add(found);
        }
        return coops;
    }

    private static boolean isCoopTile(Set<Point> room, List<Point> coops, Point p) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                Point neighbour = new Point(p.x + dx, p.y + dy);
                if (!room.contains(neighbour) || coops.contains(neighbour)) {
                    return false;
                }
            }
        }
        return true;
    }


}
