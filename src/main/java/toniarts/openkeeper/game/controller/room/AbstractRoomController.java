/*
 * Copyright (C) 2014-2015 OpenKeeper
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

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.DungeonHeart;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.game.map.WallSection.WallDirection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Base class for all rooms
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public abstract class AbstractRoomController extends AbstractRoomInformation implements IRoomController {

    /**
     * The type of object the room houses
     */
    public enum ObjectType {

        GOLD, LAIR, SPELL_BOOK, SPECIAL, RESEARCHER, PRISONER, TORTUREE, FOOD, TRAINEE(true), MANUFACTURER, CRATE, WORSHIPPER(true), GUARD(true), GAMBLER(true), CORPSE;

        private final boolean occupiedByCreatures;

        private ObjectType() {
            this(false);
        }

        private ObjectType(boolean occupiedByCreatures) {
            this.occupiedByCreatures = occupiedByCreatures;
        }

        /**
         * Tells whether the room's used capacity is the number of creatures
         * that are doing a job in it, like the trainees of a Training Room,
         * counted once they are in the room
         *
         * @return true if the creatures count
         */
        public boolean isOccupiedByCreatures() {
            return occupiedByCreatures;
        }

    };

    /**
     * How the objects are laid out, there is always a 1 tile margin from the
     * sides. I don't know where this information really is, so I hard coded it.
     */
    public enum RoomObjectLayout {

        /**
         * Allow side-to-side, every tile
         */
        ALLOW_NEIGHBOUR,
        /**
         * Allow a neighbouring object diagonally
         */
        ALLOW_DIAGONAL_NEIGHBOUR_ONLY,
        /**
         * No touching!
         */
        ISOLATED,
        /**
         * Inside tiles on a chessboard pattern of absolute tile coordinates
         * (DK II 0x454110, Guard Room, Workshop and Casino)
         */
        CHESSBOARD_INSIDE;

        /**
         * DK II shifts the chessboard per room with room byte +0x80, whose
         * source is unknown, so 0 is used for now
         */
        private static final int CHESSBOARD_PARITY = 0;

        /**
         * Is this absolute map tile on the room's furniture chessboard
         * (DK II 0x454110)? The caller makes sure it is an inside tile.
         *
         * @param x absolute tile x
         * @param y absolute tile y
         * @return true if furniture may stand on the tile
         */
        public static boolean isChessboardTile(int x, int y) {
            return (x + y + CHESSBOARD_PARITY) % 2 == 0;
        }
    }

    private static final float WALL_OBJECT_DISTANCE = 0x700 / 4096f;

    protected final EntityData entityData;
    protected final IKwdFile kwdFile;
    protected final RoomInstance roomInstance;
    private final Map<ObjectType, IRoomObjectControl> objectControls = new HashMap<>();
    protected boolean[][] map;
    protected Point start;
    protected final IObjectsController objectsController;
    protected final Set<EntityId> floorFurniture = new HashSet<>();
    protected final Set<EntityId> wallFurniture = new HashSet<>();
    private final Set<EntityId> pillars;

    protected AbstractRoomController(EntityId entityId, EntityData entityData, IKwdFile kwdFile,
            RoomInstance roomInstance, IObjectsController objectsController, ObjectType defaultStorageType) {
        super(entityId);

        this.entityData = entityData;
        this.kwdFile = kwdFile;
        this.roomInstance = roomInstance;
        this.objectsController = objectsController;
        if (hasPillars()) {
            pillars = new HashSet<>();
        } else {
            pillars = Collections.emptySet();
        }

        entityData.setComponents(entityId,
                new RoomComponent(roomInstance.getRoom().getRoomId(), roomInstance.isDestroyed(), defaultStorageType, roomInstance.getCenter()),
                new Owner(roomInstance.getOwnerId(), roomInstance.getOwnerId()),
                new Health(roomInstance.getHealth(), roomInstance.getMaxHealth())
        );
    }

    @Override
    public void setHealth(int health) {
        Health healthComponent = getEntityComponent(Health.class);
        entityData.setComponent(entityId, new Health(health, healthComponent.maxHealth));
    }

    protected void setupCoordinates() {
        map = roomInstance.getCoordinatesAsMatrix();
        start = roomInstance.getMatrixStartPoint();
    }

    @Override
    public void construct() {
        setupCoordinates();

        // Construct the room objects
        removeObjects();
        constructObjects();
        if (hasPillars()) {
            pillars.addAll(constructPillars());
        }
    }

    private boolean hasPillars() {
        return getPillarObject(roomInstance.getEntity().getRoomId()) != null;
    }

    /**
     * Construct room pillars. Info in:
     * https://github.com/tonihele/OpenKeeper/issues/116
     *
     * @return the list of pillars constructed
     */
    protected List<EntityId> constructPillars() {
        // TODO: Maybe replace with something similar than the object placement ENUM, there are only few different scenarios of constructing the pillars
        return Collections.emptyList();
    }

    /**
     * Construct room objects
     */
    protected void constructObjects() {

        // Floor objects 0-2
        Room room = roomInstance.getRoom();
        int index = -1;
        if (isFloorFurnitureEnabled()
                && (room.getObjects().get(0) > 0 || room.getObjects().get(1) > 0 || room.getObjects().get(2) > 0)) {

            // Object map
            boolean[][] objectMap = new boolean[map.length][map[0].length];

            for (int x = 0; x < map.length; x++) {
                for (int y = 0; y < map[x].length; y++) {

                    // Skip non-room tiles
                    if (!map[x][y]) {
                        continue;
                    }

                    // See neighbouring tiles
                    boolean N = hasSameTile(map, x, y - 1);
                    boolean NE = hasSameTile(map, x + 1, y - 1);
                    boolean E = hasSameTile(map, x + 1, y);
                    boolean SE = hasSameTile(map, x + 1, y + 1);
                    boolean S = hasSameTile(map, x, y + 1);
                    boolean SW = hasSameTile(map, x - 1, y + 1);
                    boolean W = hasSameTile(map, x - 1, y);
                    boolean NW = hasSameTile(map, x - 1, y - 1);

                    if (N && NE && E && SE && S && SW && W && NW) {

                        // Building options
                        N = hasSameTile(objectMap, x, y - 1);
                        NE = hasSameTile(objectMap, x + 1, y - 1);
                        E = hasSameTile(objectMap, x + 1, y);
                        SE = hasSameTile(objectMap, x + 1, y + 1);
                        S = hasSameTile(objectMap, x, y + 1);
                        SW = hasSameTile(objectMap, x - 1, y + 1);
                        W = hasSameTile(objectMap, x - 1, y);
                        NW = hasSameTile(objectMap, x - 1, y - 1);
                        if (getRoomObjectLayout() == RoomObjectLayout.ALLOW_DIAGONAL_NEIGHBOUR_ONLY
                                && (N || E || S || W)) {
                            continue;
                        }
                        if (getRoomObjectLayout() == RoomObjectLayout.CHESSBOARD_INSIDE
                                && !RoomObjectLayout.isChessboardTile(start.x + x, start.y + y)) {
                            continue;
                        }
                        if (getRoomObjectLayout() == RoomObjectLayout.ISOLATED
                                && (N || E || S || W || NE || SE || SW || NW)) {
                            continue;
                        }
                        do {
                            if (index > 1) {
                                index = -1;
                            }
                            index++;
                        } while (room.getObjects().get(index) == 0);

                        // Add object
                        objectMap[x][y] = true;
                        EntityId object = constructFloorObject(room.getObjects().get(index), new Point(start.x + x, start.y + y));
                        floorFurniture.add(object);
                    }
                }
            }
        }

        // Wall objects 3-5, the list ends at the first empty slot
        List<Short> wallObjects = new ArrayList<>(3);
        for (short objectId : room.getObjects().subList(3, 6)) {
            if (objectId == 0) {
                break;
            }
            wallObjects.add(objectId);
        }

        // DK II (0x4EDFC0) picks each tile's object by a random number seeded from the tile
        for (Map.Entry<Point, WallDirection> tile : WallSection.findWallFurnitureTiles(roomInstance).entrySet()) {
            Point p = tile.getKey();
            wallFurniture.addAll(constructWallObject(wallObjects.get(getTileRandom(p, wallObjects.size())), p, tile.getValue()));
        }
    }

    /**
     * Places a floor object at the centre of a room tile.
     */
    protected EntityId constructFloorObject(short objectId, Point p) {
        return objectsController.loadObject(objectId, (short) 0, p.x, p.y);
    }

    /**
     * Picks a repeatable furniture choice from absolute map coordinates, using
     * DK II's tile-seeded random number generator (0x4EDFC0).
     */
    public static int getTileRandom(Point p, int bound) {
        int seed = random(nextSeed(p.y), 0x2286) ^ random(nextSeed(p.x), 0x16F2);
        return random(nextSeed(seed), bound);
    }

    /**
     * Places a wall object on a room tile, against the wall and facing into
     * the room
     *
     * @param objectId the object
     * @param p the room tile
     * @param direction the way the wall faces
     * @return the objects placed
     */
    protected List<EntityId> constructWallObject(short objectId, Point p, WallDirection direction) {
        return List.of(loadWallObject(objectId, p, direction, WALL_OBJECT_DISTANCE, 0));
    }

    /**
     * Loads an object next to a wall, facing into the room
     *
     * @param objectId the object
     * @param p the room tile
     * @param direction the way the wall faces
     * @param distance how far from the tile centre towards the wall, in tiles
     * @param height how high above the floor, in tiles
     * @return the object
     */
    protected final EntityId loadWallObject(short objectId, Point p, WallDirection direction, float distance, float height) {
        Point wall = WallSection.getWallNeighbour(p, direction);
        Vector3f position = WorldUtils.pointToVector3f(p).addLocal((wall.x - p.x) * distance, 0, (wall.y - p.y) * distance);

        // DK II turns the object the way the wall faces, into the room (yaw ((k + 2) & 3) << 9).
        // A model looks down its +Z, south at angle 0, but a wall facing north has angle 0, so
        // the object is half a turn round from the wall's angle
        float rotation = direction.getAngle() + FastMath.PI;
        EntityId object = objectsController.loadObject(objectId, (short) 0, position.clone(), rotation);
        if (height != 0) {
            entityData.setComponent(object, new Position(rotation, position.setY(WorldUtils.FLOOR_HEIGHT + height)));
        }
        return object;
    }

    /**
     * DK II's random numbers (badRandomCall, 0x5558D0)
     */
    private static int nextSeed(int seed) {
        return seed * 0x19660D + 0x3C6EF35F;
    }

    private static int random(int seed, int bound) {
        return Integer.remainderUnsigned(Integer.rotateRight(seed, 13), bound);
    }

    /** Ordinary floor furniture is enabled by SPECIAL_TILES; dedicated room routines may opt in. */
    protected boolean isFloorFurnitureEnabled() {
        return roomInstance.getRoom().getFlags().contains(Room.RoomFlag.SPECIAL_TILES);
    }

    protected static boolean hasSameTile(boolean[][] map, int x, int y) {

        // Check for out of bounds
        if (x < 0 || x >= map.length || y < 0 || y >= map[x].length) {
            return false;
        }
        return map[x][y];
    }

    protected RoomObjectLayout getRoomObjectLayout() {
        return RoomObjectLayout.ALLOW_NEIGHBOUR;
    }

    public boolean isTileAccessible(Integer fromX, Integer fromY, int toX, int toY) {
        return true;
    }

    @Override
    public final boolean isTileAccessible(Point from, Point to) {
        return isTileAccessible(from != null ? from.x : null, (from != null ? from.y : null), to.x, to.y);
    }

    protected final <T extends IRoomObjectControl> T addObjectControl(T control) {
        IRoomObjectControl existingControl = objectControls.putIfAbsent(control.getObjectType(), control);
        if (existingControl == null) {
            return control;
        }

        // construct() is also used when rooms are expanded. Keep the existing
        // control so that it retains its stored-object index; otherwise those
        // objects can no longer be removed when the room is later sold.
        control.destroy();
        existingControl.updateMaxCapacity();
        return (T) existingControl;
    }

    /**
     * The room no longer stores this type of objects. The control is
     * destroyed, which leaves the stored objects on the floor.
     *
     * @param objectType the type of objects
     */
    protected final void removeObjectControl(ObjectType objectType) {
        IRoomObjectControl control = objectControls.remove(objectType);
        if (control != null) {
            control.destroy();
        }
    }

    @Override
    public boolean hasObjectControl(ObjectType objectType) {
        return objectControls.containsKey(objectType);
    }

    @Override
    public <T extends IRoomObjectControl> T getObjectControl(ObjectType objectType) {
        return (T) objectControls.get(objectType);
    }

    @Override
    public void remove() {
        roomInstance.setDestroyed(true);

        // Destroy the controls
        for (IRoomObjectControl control : objectControls.values()) {
            control.destroy();
        }

        // Remove objects
        removeObjects();

        // Remove us
        entityData.removeEntity(entityId);
    }

    private void removeObjects() {

        // Clear the old ones
        // TODO: recycle?
        for (EntityId entity : pillars) {
            entityData.removeEntity(entity);
        }
        pillars.clear();
        for (EntityId entity : floorFurniture) {
            entityData.removeEntity(entity);
        }
        floorFurniture.clear();
        for (EntityId entity : wallFurniture) {
            entityData.removeEntity(entity);
        }
        wallFurniture.clear();
    }

    @Override
    public void destroy() {
        RoomComponent roomComponent = new RoomComponent(getRoomComponent());
        roomComponent.destroyed = true;
        entityData.setComponent(entityId, roomComponent);
    }

    @Override
    public boolean isDestroyed() {
        return getRoomComponent().destroyed;
    }

    @Override
    public boolean isDungeonHeart() {
        return getEntityComponent(DungeonHeart.class) != null;
    }

    private RoomComponent getRoomComponent() {
        return getEntityComponent(RoomComponent.class);
    }

    /**
     * Can store gold to the room?
     *
     * @return can store gold
     */
    @Override
    public boolean canStoreGold() {
        return hasObjectControl(ObjectType.GOLD);
    }

    @Override
    public int getMaxCapacity(ObjectType objectType) {
        IRoomObjectControl control = objectControls.get(objectType);
        if (control != null) {
            return control.getMaxCapacity();
        }

        return 0;
    }

    @Override
    public int getUsedCapacity(ObjectType objectType) {
        IRoomObjectControl control = objectControls.get(objectType);
        if (control != null) {
            return control.getCurrentCapacity();
        }

        return 0;
    }

    @Override
    public final RoomInstance getRoomInstance() {
        return roomInstance;
    }

    /**
     * Is the room at full capacity
     *
     * @return max capacity used
     */
    @Override
    public boolean isFullCapacity() {
        return getUsedCapacity() >= getMaxCapacity();
    }

    /**
     * Get the room type
     *
     * @return the room type
     */
    @Override
    public Room getRoom() {
        return roomInstance.getRoom();
    }

    @Override
    public void captured(short playerId) {

        // Nothing, hmm, should we move some logic here from the MapController
        roomInstance.setOwnerId(playerId);
        entityData.setComponent(entityId, new Owner(playerId, playerId));

        // Notify the controls
        for (IRoomObjectControl control : objectControls.values()) {
            control.captured(playerId);
        }
    }

    @Override
    public int getScriptFurnitureCount() {
        return isRemoved() ? 0 : RoomScriptFurnitureCounter.count(this, entityData);
    }

    /**
     * Get the total number of furniture in room
     *
     * @return furniture count
     */
    public int getFurnitureCount() {
        return wallFurniture.size() + floorFurniture.size();
    }

    /**
     * Get the number of floor furniture in a room
     *
     * @return floor furniture count
     */
    @Override
    public int getFloorFurnitureCount() {
        return floorFurniture.size();
    }

    /**
     * Get the number of wall furniture in a room
     *
     * @return wall furniture count
     */
    @Override
    public int getWallFurnitureCount() {
        return wallFurniture.size();
    }

    @Override
    public Set<EntityId> getFloorFurniture() {
        return floorFurniture;
    }

    @Override
    public Set<EntityId> getWallFurniture() {
        return wallFurniture;
    }

    /**
     * Get the object ID for the room pillars
     *
     * @param roomId the room ID
     * @return the object ID for the room pillar or {@code null} if not found
     */
    protected static Short getPillarObject(short roomId) {

        // FIXME: Is this data available somewhere??
        switch (roomId) {
            case 1:  // Treasury
                return 76;
            case 2:  // Lair
                // Object 77 exists, but native DK II does not use lair pillars (#607).
                return null;
            case 4:  // Hatchery
                return 78;
            case 10:  // Workshop
                return 80;
            case 11:  // Prison
                //return 81; // Model exists, but not used by the game
                return null;
            case 12:  // Torture
                return 82;
            case 13:  // Temple
                //return 83; // This is the actual model, but place candle sticks instead...
                return 111;
            case 14: // Graveyard
                return 84;
            case 15: // Casino
                return 85;
            case 16: // Pit
                return 79;
            case 26: // Crypt
                return 141;
            default:
                return null; // No pillars
        }
    }

    @Override
    protected <T extends EntityComponent> T getEntityComponent(Class<T> type) {
        return entityData.getComponent(entityId, type);
    }
}
