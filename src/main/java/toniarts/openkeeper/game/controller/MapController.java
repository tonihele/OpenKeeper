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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector2f;
import com.jme3.util.SafeArrayList;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureEfficiency;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.control.Container;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.map.FlashTileControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.OptionLevel;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.game.listener.RoomListener;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapData;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.map.MapData;
import toniarts.openkeeper.game.map.MapInformation;
import toniarts.openkeeper.game.map.MapTileController;
import toniarts.openkeeper.game.state.session.SaveGame;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.game.map.WallSection;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * This is controller for the map related functions
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class MapController extends Container implements IMapController {

    private static final short GOLD_TERRAIN_ID = 6;
    private static final short CLAIMED_MANA_VAULT = 32;

    private final IMapData mapData;
    private final IKwdFile kwdFile;
    private final IGameTimer gameTimer;
    private final IObjectsController objectsController;
    private final Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private final EntityData entityData;
    private IEntityPositionLookup entityPositionLookup;
    private final IMapInformation<IMapTileController> mapInformation;
    private final ILevelInfo levelInfo;
    private final GameEventService gameEventService;
    private final Consumer<Short> enemyBreachListener;
    private final Consumer<Short> dungeonBreachListener;

    private final Map<EntityId, IRoomController> roomControllers = new HashMap<>();
    private final SafeArrayList<MapListener> mapListeners = new SafeArrayList<>(MapListener.class);
    private final Map<Short, SafeArrayList<RoomListener>> roomListeners = new HashMap<>();

    /**
     * Load map data from a KWD file straight (new game), or from the entities
     * of a loaded game
     *
     * @param kwdFile the KWD file
     * @param objectsController objects controller
     * @param gameSettings the game settings
     * @param gameTimer
     * @param entityData
     * @param levelInfo
     * @param gameEventService
     * @param saveGame the loaded game, {@code null} for a new game
     */
    public MapController(IKwdFile kwdFile, IObjectsController objectsController,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            IGameTimer gameTimer, EntityData entityData, ILevelInfo levelInfo,
            GameEventService gameEventService, @Nullable SaveGame saveGame) {
        this(kwdFile, objectsController, gameSettings, gameTimer, entityData, levelInfo,
                gameEventService, playerId -> { }, playerId -> { }, saveGame);
    }

    /**
     * Load map data from a KWD file straight (new game), with the breach listeners
     *
     * @param kwdFile the KWD file
     * @param objectsController objects controller
     * @param gameSettings the game settings
     * @param gameTimer
     * @param entityData
     * @param levelInfo
     * @param gameEventService
     * @param enemyBreachListener told when an enemy breaks into a dungeon
     * @param dungeonBreachListener told when a dungeon wall is breached
     */
    public MapController(IKwdFile kwdFile, IObjectsController objectsController,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            IGameTimer gameTimer, EntityData entityData, ILevelInfo levelInfo,
            GameEventService gameEventService, Consumer<Short> enemyBreachListener,
            Consumer<Short> dungeonBreachListener) {
        this(kwdFile, objectsController, gameSettings, gameTimer, entityData, levelInfo,
                gameEventService, enemyBreachListener, dungeonBreachListener, null);
    }

    /**
     * Load map data from a KWD file straight (new game), or from the entities
     * of a loaded game, with the breach listeners
     *
     * @param kwdFile the KWD file
     * @param objectsController objects controller
     * @param gameSettings the game settings
     * @param gameTimer
     * @param entityData
     * @param levelInfo
     * @param gameEventService
     * @param enemyBreachListener told when an enemy breaks into a dungeon
     * @param dungeonBreachListener told when a dungeon wall is breached
     * @param saveGame the loaded game, {@code null} for a new game
     */
    public MapController(IKwdFile kwdFile, IObjectsController objectsController,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            IGameTimer gameTimer, EntityData entityData, ILevelInfo levelInfo,
            GameEventService gameEventService, Consumer<Short> enemyBreachListener,
            Consumer<Short> dungeonBreachListener, @Nullable SaveGame saveGame) {

        this.kwdFile = kwdFile;
        this.objectsController = objectsController;
        this.mapData = saveGame != null ? new MapData(kwdFile, entityData) : new MapData(kwdFile, entityData, levelInfo.getPlayers().values());
        this.gameSettings = gameSettings;
        this.gameTimer = gameTimer;
        this.entityData = entityData;
        this.mapInformation = new MapInformation(mapData, kwdFile, levelInfo.getPlayers().values());
        this.levelInfo = levelInfo;
        this.gameEventService = gameEventService;
        this.enemyBreachListener = enemyBreachListener;
        this.dungeonBreachListener = dungeonBreachListener;

        // Load rooms
        loadRooms(saveGame);
    }

    private void loadRooms(SaveGame saveGame) {

        // The rooms placed in the editor first, they have settings of their own
        for (Thing.Room thing : kwdFile.getThings(Thing.Room.class)) {
            loadRoom(new Point(thing.getPosX(), thing.getPosY()), thing, saveGame);
        }

        // Go through the tiles and detect any rooms
        for (int y = 0; y < mapData.getHeight(); y++) {
            for (int x = 0; x < mapData.getWidth(); x++) {
                loadRoom(new Point(x, y), null, saveGame);
            }
        }
    }

    private void loadRoom(Point p, Thing.Room thing, SaveGame saveGame) {
        IMapTileController mapTile = mapData.getTile(p);
        if (!kwdFile.getTerrain(mapTile.getTerrainId()).getFlags().contains(Terrain.TerrainFlag.ROOM)) {
            return;
        }

        if (roomControllers.containsKey(mapTile.getRoomId())) {
            return;
        }

        // Find it
        RoomInstance roomInstance = new RoomInstance(kwdFile.getRoomByTerrain(mapTile.getTerrainId()), thing);
        Keeper owner = levelInfo.getPlayer(mapTile.getOwnerId());
        // As in the original, a heart set to 0 % in the level editor starts destroyed
        roomInstance.setDestroyed(roomInstance.getRoom() == kwdFile.getDungeonHeart()
                && (owner == null || owner.isDestroyed() || roomInstance.getInitialHealth() == 0));
        roomInstance.setOwnerId(mapTile.getOwnerId());
        findRoom(p, roomInstance);
        roomInstance.setWallSections(WallSection.findWallSections(roomInstance, mapData, kwdFile));
        int health = 0;
        int maxHealth = 0;
        for (Point coordinate : roomInstance.getCoordinates()) {
            IMapTileController roomTile = mapData.getTile(coordinate);
            health += roomTile.getHealth();
            maxHealth += roomTile.getMaxHealth();
        }
        roomInstance.setHealth(health);
        roomInstance.setMaxHealth(maxHealth);

        // Create a controller for it, a loaded game has the room already
        EntityId entityId = saveGame != null && mapTile.getRoomId() != null ? mapTile.getRoomId() : entityData.createEntity();
        RoomComponent savedRoom = entityData.getComponent(entityId, RoomComponent.class);
        IRoomController roomController = RoomControllerFactory.constructRoom(entityId, entityData, kwdFile, roomInstance, objectsController, gameSettings, gameTimer, entityPositionLookup);
        if (saveGame != null) {

            // The new controller starts the room over, a collapsed Hero Gate stays collapsed
            if (savedRoom != null) {
                entityData.setComponent(entityId, savedRoom);
            }
            saveGame.restoreRoom(roomController);
        } else {
            roomController.construct();
        }
        roomControllers.put(roomController.getEntityId(), roomController);

        // Set the room instance to the tiles
        for (Point roomCoordinate : roomInstance.getCoordinates()) {
            IMapTileController roomTile = mapData.getTile(roomCoordinate);
            roomTile.setRoomId(roomController.getEntityId());
        }

        // TODO: A bit of a design problem here
        /**
         * Unclear responsibilities between the world and map controller. Also a result of how we handle the
         * building and selling by destroying rooms. But at least keep anyone who is listening intact
         */
        notifyOnBuild(roomController.getRoomInstance().getOwnerId(), roomController);
    }

    /**
     * Find the room starting from a certain point, rooms are never diagonally attached. Like DK II (0x4EC900,
     * 0x44F5D0) only the tiles of the room's own owner join it, a room of another keeper is a room of its own.
     *
     * @param p starting point
     * @param roomInstance the room instance
     */
    private void findRoom(Point p, RoomInstance roomInstance) {
        IMapTileController tile = getMapData().getTile(p);

        // Get the terrain
        Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.ROOM) || tile.getOwnerId() != roomInstance.getOwnerId()) {
            return;
        }

        if (roomInstance.hasCoordinate(p)) {
            return;
        }

        if (roomInstance.getRoom().equals(kwdFile.getRoomByTerrain(terrain.getTerrainId()))) {

            // Add the coordinate
            roomInstance.addCoordinate(p);

            // Find north
            findRoom(new Point(p.x, p.y - 1), roomInstance);

            // Find east
            findRoom(new Point(p.x + 1, p.y), roomInstance);

            // Find south
            findRoom(new Point(p.x, p.y + 1), roomInstance);

            // Find west
            findRoom(new Point(p.x - 1, p.y), roomInstance);
        }
    }

    @Override
    public IMapData getMapData() {
        return mapData;
    }

    @Override
    public void addListener(MapListener listener) {
        mapListeners.add(listener);
    }

    @Override
    public void removeListener(MapListener listener) {
        mapListeners.remove(listener);
    }

    @Override
    public void removeListener(short playerId, RoomListener listener) {
        SafeArrayList<RoomListener> listeners = roomListeners.get(playerId);
        if (listeners == null) {
            return;
        }
        listeners.remove(listener);
    }

    @Override
    public void addListener(short playerId, RoomListener listener) {
        SafeArrayList<RoomListener> listeners = roomListeners.get(playerId);
        if (listeners == null) {
            listeners = new SafeArrayList<>(RoomListener.class);
        }
        listeners.add(listener);
        roomListeners.put(playerId, listeners);
    }

    private void notifyOnBuild(short playerId, IRoomController room) {
        if (roomListeners != null && roomListeners.containsKey(playerId)) {
            for (RoomListener listener : roomListeners.get(playerId)) {
                listener.onBuild(room);
            }
        }
    }

    private void notifyOnCaptured(short playerId, IRoomController room) {
        if (roomListeners != null && roomListeners.containsKey(playerId)) {
            for (RoomListener listener : roomListeners.get(playerId)) {
                listener.onCaptured(room);
            }
        }
    }

    private void notifyOnCapturedByEnemy(short playerId, IRoomController room) {
        if (roomListeners != null && roomListeners.containsKey(playerId)) {
            for (RoomListener listener : roomListeners.get(playerId)) {
                listener.onCapturedByEnemy(room);
            }
        }
    }

    private void notifyOnSold(short playerId, IRoomController room) {
        if (roomListeners != null && roomListeners.containsKey(playerId)) {
            for (RoomListener listener : roomListeners.get(playerId)) {
                listener.onSold(room);
            }
        }
    }

    @Override
    public void selectTiles(Vector2f start, Vector2f end, boolean select, short playerId) {
        List<Point> updatableTiles = new ArrayList<>();
        for (int x = (int) Math.max(0, start.x); x < Math.min(kwdFile.getMap().getWidth(), end.x + 1); x++) {
            for (int y = (int) Math.max(0, start.y); y < Math.min(kwdFile.getMap().getHeight(), end.y + 1); y++) {
                IMapTileController tile = getMapData().getTile(x, y);
                if (tile == null) {
                    continue;
                }
                Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
                if (!terrain.getFlags().contains(Terrain.TerrainFlag.TAGGABLE)) {
                    continue;
                }
                if (select && !TileWork.canDamageTile(terrain, tile.getOwnerId(), playerId)) {
                    continue;
                }
                tile.setSelected(select, playerId);
                updatableTiles.add(tile.getLocation());
            }
        }
        //Point[] tiles = updatableTiles.toArray(new Point[updatableTiles.size()]);
        //mapLoader.updateTiles(tiles);

        // Notify
        notifyTileChange(updatableTiles);
        if (!updatableTiles.isEmpty()) {
            gameEventService.emitToPlayer(GameEventType.TILES_TAGGED, playerId);
        }
    }

    @Override
    public boolean isSelected(Point p, short playerId) {
        return mapInformation.isSelected(p, playerId);
    }

    @Override
    public boolean isSelected(IMapTileController tile, short playerId) {
        return mapInformation.isSelected(tile, playerId);
    }

    @Override
    public boolean isTaggable(Point p) {
        return mapInformation.isTaggable(p);
    }

    @Override
    public boolean isBuildable(Point p, short playerId, short roomId) {
        return mapInformation.isBuildable(p, playerId, roomId);
    }

    @Override
    public boolean isClaimable(Point p, short playerId) {
        return mapInformation.isClaimable(p, playerId);
    }

    @Override
    public boolean isSellable(Point p, short playerId) {
        return mapInformation.isSellable(p, playerId);
    }

    @Override
    public boolean isWater(Point p) {
        return mapInformation.isWater(p);
    }

    @Override
    public boolean isLava(Point p) {
        return mapInformation.isLava(p);
    }

    @Override
    public void setTiles(List<IMapTileController> tiles) {
        mapInformation.setTiles(tiles);
    }

    private void notifyTileChange(Point updatedTile) {
        List<Point> mapTiles = new ArrayList<>(1);
        mapTiles.add(updatedTile);
        notifyTileChange(mapTiles);
    }

    private void notifyTileChange(List<Point> updatedTiles) {
        for (MapListener mapListener : mapListeners.getArray()) {
            mapListener.onTilesChange(updatedTiles);
        }
    }

    @Override
    public Collection<IRoomController> getRoomControllers() {
        return roomControllers.values();
    }

    @Override
    public IRoomController getRoomControllerByCoordinates(Point p) {
        IMapTileInformation tile = getMapData().getTile(p);
        if (tile == null) {
            return null;
        }

        return roomControllers.get(tile.getRoomId());
    }

    @Override
    public IRoomController getRoomController(EntityId entityId) {
        return roomControllers.get(entityId);
    }

    @Override
    public void removeRoomInstances(EntityId... instances) {
        for (EntityId instance : instances) {

            // Signal the room
            IRoomController roomController = roomControllers.remove(instance);
            roomController.remove();

            for (Point roomCoordinate : roomController.getRoomInstance().getCoordinates()) {

                // Remove room from the tile
                IMapTileController roomTile = mapData.getTile(roomCoordinate);
                if (roomTile.getRoomId().equals(roomController.getEntityId())) {
                    roomTile.setRoomId(null);
                }
            }

            // TODO: A bit of a design problem here
            /**
             * Unclear responsibilities between the world and map controller. Also a result of how we handle
             * the building and selling by destroying rooms. But at least keep anyone who is listening intact
             */
            notifyOnSold(roomController.getRoomInstance().getOwnerId(), roomController);
        }
    }

    /**
     * Get rooms by function.<br> FIXME: Should the player have ready lists?
     *
     * @param objectType the function
     * @param playerId the player id, can be null
     * @return list of rooms that match the criteria
     */
    @Override
    public List<IRoomController> getRoomsByFunction(ObjectType objectType, Short playerId) {
        List<IRoomController> roomsList = new ArrayList<>();
        for (Map.Entry<EntityId, IRoomController> entry : roomControllers.entrySet()) {
            if (playerId != null && entry.getValue().getOwnerId() != playerId) {
                continue;
            }
            if (entry.getValue().hasObjectControl(objectType)) {
                roomsList.add(entry.getValue());
            }
        }

        return roomsList;
    }

    @Override
    public void updateRooms(Point[] coordinates) {
        for (Point p : coordinates) {
            loadRoom(p, null, null);
        }
    }

    @Override
    public boolean isRepairableWall(Point p, short playerId) {
        return mapInformation.isRepairableWall(p, playerId);
    }

    @Override
    public boolean isRepairableWall(IMapTileController tile, Terrain terrain, short playerId) {
        return mapInformation.isRepairableWall(tile, terrain, playerId);
    }

    @Override
    public boolean isClaimableWall(Point p, short playerId) {
        return mapInformation.isClaimableWall(p, playerId);
    }

    @Override
    public boolean isClaimableWall(IMapTileController tile, Terrain terrain, short playerId) {
        return mapInformation.isClaimableWall(tile, terrain, playerId);
    }

    @Override
    public boolean isClaimableTile(Point p, short playerId) {
        return mapInformation.isClaimableTile(p, playerId);
    }

    @Override
    public boolean isClaimableTile(IMapTileController tile, Terrain terrain, short playerId) {
        return mapInformation.isClaimableTile(tile, terrain, playerId);
    }

    @Override
    public boolean isClaimableRoom(Point p, short playerId) {
        return mapInformation.isClaimableRoom(p, playerId);
    }

    @Override
    public boolean isClaimableRoom(IMapTileController tile, Terrain terrain, short playerId) {
        return mapInformation.isClaimableRoom(tile, terrain, playerId);
    }

    @Override
    public Terrain getTerrain(IMapTileInformation tile) {
        return mapInformation.getTerrain(tile);
    }

    @Override
    public void applyClaimTile(Point point, short playerId, ICreatureController creature) {
        IMapTileController tile = getMapData().getTile(point);
        Terrain terrain = getTerrain(tile);
        // Nobody's reinforced wall is repaired, not dug out (DKII.EXE 0x497960)
        if (terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) && tile.getOwnerId() != playerId
                && !(terrain.getFlags().contains(Terrain.TerrainFlag.SOLID) && tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID)) {
            if (terrain.getFlags().contains(Terrain.TerrainFlag.ROOM)) {
                damageRoom(point, playerId, creature);
            } else {
                damageTile(point, playerId, creature);
            }
        } else {
            // TODO: Room healing
            healTile(point, playerId, creature);
        }
    }

    @Override
    public int damageTile(Point point, short playerId, ICreatureController creature) {
        IMapTileController tile = getMapData().getTile(point);
        if (tile == null) {
            throw new IllegalArgumentException("Cannot damage a missing tile at " + point + "!");
        }
        Terrain terrain = getTerrain(tile);
        if (!TileWork.canDamageTile(terrain, tile.getOwnerId(), playerId)) {
            String terrainName = terrain != null ? terrain.getName() : "unknown terrain";
            throw new UnsupportedOperationException("Wat?! Tried to damage tile " + terrainName + " at " + point + "!");
        }

        int damage = getDamage(tile, terrain, playerId, creature);
        int returnedGold = 0;

        // Do the damage
        boolean tileDestroyed;
        if (tile.getGold() > 0) { // Mine
            if (terrain.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE)) {

                // Gems never run out: a blow does no damage and always yields the same small amount
                tileDestroyed = false;
                returnedGold = (int) getLevelVariable(Variable.MiscVariable.MiscType.GOLD_MINED_FROM_GEMS);
            } else {
                TileWork.Mining mining = TileWork.mine(entityData.getComponent(tile.getEntityId(), Gold.class).maxGold, tile.getMaxHealth(), tile.getHealth(), tile.getGold(), damage);
                tile.setHealth(mining.health());
                tile.setGold(mining.gold());
                returnedGold = mining.released();
                tileDestroyed = mining.isExhausted();
            }
        } else { // Apply damage
            tileDestroyed = applyDamage(tile, damage);
        }

        // See the results
        if (tileDestroyed) {
            // Separate creature wall-attack breach events are tracked in issue #974.
            if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)
                    && !terrain.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE)
                    && terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)
                    && tile.getOwnerId() != playerId
                    && terrain.getDestroyedTypeTerrainId() != terrain.getTerrainId()) {
                // DKII emits 56 to the owner before 57 to the worker, before replacement.
                dungeonBreachListener.accept(tile.getOwnerId());
                enemyBreachListener.accept(playerId);
            }

            // TODO: effect, drop loot & checks, claimed walls should also get destroyed if all adjacent tiles are not in cotrol anymore
            // The tile is dead
//            if (terrain.getDestroyedEffectId() != 0) {
//                effectManager.load(worldNode,
//                        WorldUtils.pointToVector3f(point).addLocal(0, MapViewController.FLOOR_HEIGHT, 0),
//                        terrain.getDestroyedEffectId(), false);
//            }
            gameEventService.emit(GameEventType.TERRAIN_DESTROYED, ThingFlag.TERRAIN, terrain.getTerrainId(), point);
            changeTerrain(tile, terrain.getDestroyedTypeTerrainId());

            // Taking an enemy's floor destroys the traps on it, they take their own health as damage (DKII.EXE 0x4977F0)
            if (!terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                destroyTraps(point);
            }

//            updateRoomWalls(tile);
//            mapLoader.updateTiles(mapLoader.getSurroundingTiles(tile.getLocation(), true));
            // Notify
//            notifyTileChange(point);
            // Notify
            notifyTileChange(tile.getLocation());

        } else if (terrain.getFlags().contains(Terrain.TerrainFlag.DECAY)) {
//            mapLoader.updateTiles(point);
        }

        return returnedGold;
    }

    private void destroyTraps(Point point) {
        for (EntityId trap : entityPositionLookup.getEntitiesInLocation(point)) {
            Health health = entityData.getComponent(trap, Health.class);
            if (health != null && entityData.getComponent(trap, TrapComponent.class) != null) {
                EntityController.setDamage(entityData, trap, health.health);
            }
        }
    }

    @Override
    public void setEntityPositionLookup(IEntityPositionLookup entityPositionLookup) {
        this.entityPositionLookup = entityPositionLookup;
    }

    @Override
    public void applyTerrainDamage(Point point, int damage) {
        IMapTileController tile = getMapData().getTile(point);
        if (tile == null) {
            return;
        }

        Terrain terrain = getTerrain(tile);
        if (applyDamage(tile, damage)) {
            changeTerrain(tile, terrain.getDestroyedTypeTerrainId());
            notifyTileChange(tile.getLocation());
        }
    }

    /**
     * How much one application of work damages a tile
     *
     * @param tile the tile
     * @param terrain the tile's terrain
     * @param playerId the player doing the damage
     * @param creature the worker, {@code null} if nobody is working
     * @return the damage
     */
    private int getDamage(IMapTileController tile, Terrain terrain, short playerId, ICreatureController creature) {
        // Calculate the damage, the work variables are rates per game second
        if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {

            // One swing, DK II's 0x496E00 and 0x4971D0. A swing lands one tick's worth of the rate
            Variable.MiscVariable.MiscType rate;
            int multiplier = 1;
            if (tile.getGold() > 0) {

                // Mining damages the seam like any dig, the gold comes out in proportion
                rate = Variable.MiscVariable.MiscType.MINE_GOLD_HEALTH;
            } else if (creature != null && creature.getCreature() != kwdFile.getImp()) {

                // Other diggers than imps hit six times the own wall rate, whoever owns the tile
                rate = Variable.MiscVariable.MiscType.DIG_OWN_WALL_HEALTH;
                multiplier = 6;
            } else if (terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)) {
                rate = (tile.getOwnerId() == playerId ? Variable.MiscVariable.MiscType.DIG_OWN_WALL_HEALTH : Variable.MiscVariable.MiscType.DIG_ENEMY_WALL_HEALTH);
            } else {
                rate = Variable.MiscVariable.MiscType.DIG_ROCK_HEALTH;
            }
            return TileWork.perSwing(multiplier * ((int) getLevelVariable(rate) / kwdFile.getGameLevel().getTicksPerSec()), getEfficiency(creature));
        } else if (terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) && tile.getOwnerId() != playerId) {

            // Attack enemy tile, which goes on every tick (DK II 0x497670)
            return TileWork.perSwing((int) getLevelVariable(Variable.MiscVariable.MiscType.ATTACK_TILE_HEALTH) / kwdFile.getGameLevel().getTicksPerSec(), getEfficiency(creature));
        }
        throw new UnsupportedOperationException("Wat?! Tried to damage tile " + terrain.getName() + " at " + tile.getLocation() + "!");
    }

    /**
     * Heal a tile
     *
     * @param point the point
     * @param playerId the player applying the healing
     * @param creature the worker, {@code null} if nobody is working
     */
    @Override
    public void healTile(Point point, short playerId, ICreatureController creature) {
        IMapTileController tile = getMapData().getTile(point);
        Terrain terrain = getTerrain(tile);

        // See the amount of healing, the work variables are rates per game second
        float rate;
        boolean oneTicksWorth = false;
        if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {

            if (terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE) && tile.getOwnerId() == playerId) {

                // Repairing, which goes on every tick (DK II 0x497AC0)
                rate = getLevelVariable(Variable.MiscVariable.MiscType.REPAIR_WALL_HEALTH);
                oneTicksWorth = true;
            } else {

                // Reinforcing rock, and nobody's reinforced wall, which stays nobody's at full health (DK II 0x497960, 0x452F60)
                rate = getLevelVariable(Variable.MiscVariable.MiscType.REINFORCE_WALL_HEALTH);
                oneTicksWorth = true;
            }
        } else if (TileWork.convertsAtFullHealth(terrain)) {

            // Claiming ground nobody owns, which goes on every tick (DK II 0x4974C0)
            rate = getLevelVariable(Variable.MiscVariable.MiscType.CLAIM_TILE_HEALTH);
            oneTicksWorth = true;
        } else {
            rate = getLevelVariable(Variable.MiscVariable.MiscType.REPAIR_TILE_HEALTH);
        }

        // Apply
        int healing = oneTicksWorth
                ? TileWork.perTick((int) rate / kwdFile.getGameLevel().getTicksPerSec(), getEfficiency(creature))
                : TileWork.perApplication(rate, getEfficiency(creature));
        if (applyHealing(tile, healing)) {

            // TODO: checks
            // The tile is upgraded; the claim effect (terrain.getMaxHealthEffectId()) is
            // triggered client-side, see PlayerMapViewState.updateTiles()
            if (TileWork.convertsAtFullHealth(terrain)) {
                changeTerrain(tile, terrain.getMaxHealthTypeTerrainId(), playerId);
                gameEventService.emit(GameEventType.TERRAIN_CONVERTED, ThingFlag.TERRAIN,
                        terrain.getTerrainId(), point);
            }
            if (terrain.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                reinforceCorners(point, playerId);
            }

//            updateRoomWalls(tile);
//            mapLoader.updateTiles(mapLoader.getSurroundingTiles(tile.getLocation(), true));
            // Notify
//            notifyTileChange(point);
            // Notify
            notifyTileChange(tile.getLocation());
        } else if (terrain.getFlags().contains(Terrain.TerrainFlag.DECAY)) {
//            mapLoader.updateTiles(point);
        }
    }

    /**
     * A finished wall also finishes the outer corners it closes with a
     * diagonal wall of the player's. Such a corner touches the floor only
     * diagonally, so no worker can stand next to it. As in the original
     * (DKII.EXE 0x466390), the corner is a neutral wall that isn't finished,
     * and the other tile shared by the two walls is open.
     *
     * @param point the wall just finished
     * @param playerId the player who finished it
     */
    private void reinforceCorners(Point point, short playerId) {
        for (int dx = -1; dx <= 1; dx += 2) {
            for (int dy = -1; dy <= 1; dy += 2) {
                IMapTileController diagonal = getMapData().getTile(point.x + dx, point.y + dy);
                if (diagonal != null && diagonal.getOwnerId() == playerId && diagonal.isAtFullHealth()
                        && getTerrain(diagonal).getFlags().contains(Terrain.TerrainFlag.SOLID)) {
                    reinforceCorner(getMapData().getTile(point.x + dx, point.y), getMapData().getTile(point.x, point.y + dy), playerId);
                    reinforceCorner(getMapData().getTile(point.x, point.y + dy), getMapData().getTile(point.x + dx, point.y), playerId);
                }
            }
        }
    }

    private void reinforceCorner(IMapTileController corner, IMapTileController open, short playerId) {
        if (corner == null || open == null || corner.getOwnerId() != Player.NEUTRAL_PLAYER_ID || corner.isAtFullHealth()
                || getTerrain(open).getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            return;
        }
        Terrain terrain = getTerrain(corner);
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.SOLID) || terrain.getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE)
                || terrain.getGoldValue() != 0) {
            return;
        }
        applyHealing(corner, corner.getMaxHealth());
        if (TileWork.convertsAtFullHealth(terrain)) {
            changeTerrain(corner, terrain.getMaxHealthTypeTerrainId());
        }
        corner.setOwnerId(playerId);
        notifyTileChange(corner.getLocation());
    }

    /**
     * Damage a room. As in DK II (0x497BF0, 0x4E5300) a blow lands a tick's
     * worth on the room as a whole, and the room is the claimer's once its
     * health is gone.
     *
     * @param point tile coordinate
     * @param playerId for the player
     * @param creature the worker, {@code null} if nobody is working
     */
    private void damageRoom(Point point, short playerId, ICreatureController creature) {
        IMapTileController tile = getMapData().getTile(point);

        // Calculate the damage
        short owner = tile.getOwnerId();
        Variable.MiscVariable.MiscType rate = (owner == Player.NEUTRAL_PLAYER_ID
                ? Variable.MiscVariable.MiscType.CONVERT_NEUTRAL_ROOM_HEALTH
                : Variable.MiscVariable.MiscType.CONVERT_ROOM_HEALTH);
        int damage = TileWork.perSwing((int) getLevelVariable(rate) / kwdFile.getGameLevel().getTicksPerSec(), getEfficiency(creature));

        // Get the room
        IRoomController room = getRoomControllerByCoordinates(point);
        List<IMapTileController> roomTiles = new ArrayList<>();
        for (Point p : room.getRoomInstance().getCoordinates()) {
            roomTiles.add(getMapData().getTile(p));
        }

        // Apply the damage equally to all tiles, what the tiles with the least health can't take goes to the others
        roomTiles.sort(Comparator.comparingInt(IMapTileController::getHealth));
        int currentHealth = 0;
        int tilesLeft = roomTiles.size();
        for (IMapTileController roomTile : roomTiles) {
            int tileDamage = Math.min(roomTile.getHealth(), Math.ceilDiv(damage, tilesLeft--));
            applyDamage(roomTile, tileDamage);
            damage -= tileDamage;
            currentHealth += roomTile.getHealth();
        }

        if (currentHealth == 0) {
            captureRoom(room, playerId);
        } else {
            room.setHealth(currentHealth);
        }
    }

    @Override
    public void changeRoomOwner(Point point, short playerId) {
        IRoomController room = getRoomControllerByCoordinates(point);
        if (room == null || getMapData().getTile(point).getOwnerId() == playerId) {
            return;
        }
        captureRoom(room, playerId);
    }

    private void captureRoom(IRoomController room, short playerId) {
        List<Point> roomTiles = room.getRoomInstance().getCoordinates();
        short owner = getMapData().getTile(roomTiles.getFirst()).getOwnerId();
        for (Point p2 : roomTiles) {
            IMapTileController roomTile = getMapData().getTile(p2);
            roomTile.setOwnerId(playerId); // Claimed!
            applyHealing(roomTile, roomTile.getMaxHealth());

            // The client plays claim effects from these ownership transitions.
            // TODO: Claimed room wall tiles lose the claiming I think?
        }

        // Notify
        notifyTileChange(roomTiles);
        room.captured(playerId);
        room.setHealth(room.getMaxHealth());
        notifyOnCapturedByEnemy(owner, room);
        notifyOnCaptured(playerId, room);
        if (playerId != owner && playerId != 0 && playerId != Player.NEUTRAL_PLAYER_ID) {
            gameEventService.emitToPlayer(GameEventType.ROOM_CAPTURED, ThingFlag.ROOM,
                    room.getRoom().getRoomId(), playerId);
        }
    }

    /**
     * How efficiently a creature works, 80% for a fresh imp, more when
     * slapped
     */
    private int getEfficiency(ICreatureController creature) {
        if (creature == null) {
            return TileWork.FULL_EFFICIENCY;
        }
        CreatureEfficiency efficiency = entityData.getComponent(creature.getEntityId(), CreatureEfficiency.class);
        return efficiency != null ? efficiency.efficiencyPercentage : TileWork.FULL_EFFICIENCY;
    }

    private boolean applyDamage(IMapTileController tile, int damage) {
        tile.setHealth(Math.max(0, tile.getHealth() - damage));
        return (tile.getHealth() == 0);
    }

    public boolean applyHealing(IMapTileController tile, int healing) {
        tile.setHealth((int) Math.min(tile.getMaxHealth(), (long) tile.getHealth() + healing));
        return tile.isAtFullHealth();
    }

    private void changeTerrain(IMapTileController tile, short terrainId) {
        changeTerrain(tile, terrainId, (short) 0);
    }

    private void changeTerrain(IMapTileController tile, short terrainId, short playerId) {
        short previousKeeper = manaVaultKeeper(tile);
        tile.setTerrainId(terrainId);
        Terrain terrain = getTerrain(tile);
        MapTileController.setAttributesFromTerrain(entityData, tile, terrain);

        // Terrain that can't be owned, like the rock or the path left of a dug out wall, belongs to nobody
        // (DKII.EXE 0x44FC40)
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)) {
            tile.setOwnerId(Player.NEUTRAL_PLAYER_ID);
        } else if (playerId != 0) {
            tile.setOwnerId(playerId);
        }

        // If the terrain is not taggable anymore, reset the tagging data
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.TAGGABLE)
                || !TileWork.canDamageTile(terrain, tile.getOwnerId(), Player.KEEPER1_ID)) {
            tile.setSelected(false, Player.KEEPER1_ID);
        }
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.TAGGABLE)
                || !TileWork.canDamageTile(terrain, tile.getOwnerId(), Player.KEEPER2_ID)) {
            tile.setSelected(false, Player.KEEPER2_ID);
        }
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.TAGGABLE)
                || !TileWork.canDamageTile(terrain, tile.getOwnerId(), Player.KEEPER3_ID)) {
            tile.setSelected(false, Player.KEEPER3_ID);
        }
        if (!terrain.getFlags().contains(Terrain.TerrainFlag.TAGGABLE)
                || !TileWork.canDamageTile(terrain, tile.getOwnerId(), Player.KEEPER4_ID)) {
            tile.setSelected(false, Player.KEEPER4_ID);
        }

        updateRoomWalls(tile.getLocation());

        // Attacking a vault first leaves it neutral. A later claim can be finished by any keeper.
        short keeper = manaVaultKeeper(tile);
        if (previousKeeper != keeper) {
            if (previousKeeper != 0) {
                gameEventService.emitToPlayer(GameEventType.MANA_VAULT_LOST, previousKeeper);
            }
            if (keeper != 0) {
                gameEventService.emitToPlayer(GameEventType.MANA_VAULT_CLAIMED, keeper);
            }
        }
    }

    private static short manaVaultKeeper(IMapTileInformation tile) {
        short owner = tile.getOwnerId();
        return tile.getTerrainId() == CLAIMED_MANA_VAULT
                && owner >= Player.KEEPER1_ID && owner <= Player.KEEPER5_ID ? owner : 0;
    }

    @Override
    public void alterTerrain(Point pos, short terrainId, short playerId) {
        IMapTileController tile = getMapData().getTile(pos.x, pos.y);
        if (tile == null) {
            return;
        }

        changeTerrain(tile, terrainId, playerId);

        notifyTileChange(tile.getLocation());
    }

    @Override
    public void transferRoom(IRoomController room, short playerId) {
        short previousOwner = room.getOwnerId();
        List<Point> roomTiles = room.getRoomInstance().getCoordinates();
        for (Point p : roomTiles) {
            getMapData().getTile(p).setOwnerId(playerId);
        }

        notifyTileChange(roomTiles);
        room.captured(playerId);
        notifyOnCapturedByEnemy(previousOwner, room);
        notifyOnCaptured(playerId, room);
    }

    private float getLevelVariable(Variable.MiscVariable.MiscType variable) {
        return gameSettings.get(variable).getValue();
    }

    @Override
    public void flashTiles(List<Point> points, short playerId, int time) {
        List<Point> tilesToUpdate = new ArrayList<>(points.size());

        // Mark the tiles as being flashed
        for (Point point : points) {
            if (!getMapData().getTile(point).isFlashed(playerId)) {
                getMapData().getTile(point).setFlashed(true, playerId);
                tilesToUpdate.add(point);
            }
        }

        // Set a control that will turn them off at some point if they are timed
        if (time > 0) {
            addControl(new FlashTileControl(points, playerId, time));
        }

        // Notify listeners
        if (!tilesToUpdate.isEmpty()) {
            for (MapListener mapListener : mapListeners.getArray()) {
                mapListener.onTileFlash(tilesToUpdate, true, playerId);
            }
        }
    }

    @Override
    public void unFlashTiles(List<Point> points, short playerId) {
        List<Point> tilesToUpdate = new ArrayList<>(points.size());

        // Mark the tiles as being unflashed
        // Hmm, we don't really keep track, so it is entirely possible that we still have a flash control for given tile
        // But technically it shouldn't matter, as it will just eventually set the flashing false and die out
        for (Point point : points) {
            if (getMapData().getTile(point).isFlashed(playerId)) {
                getMapData().getTile(point).setFlashed(false, playerId);
                tilesToUpdate.add(point);
            }
        }

        // Notify listeners
        if (!tilesToUpdate.isEmpty()) {
            for (MapListener mapListener : mapListeners.getArray()) {
                mapListener.onTileFlash(tilesToUpdate, false, playerId);
            }
        }
    }

    @Override
    public void revealTiles(List<Point> points, short playerId) {
        for (MapListener mapListener : mapListeners.getArray()) {
            mapListener.onTilesReveal(points, true, playerId);
        }
    }

    @Override
    public void concealTiles(List<Point> points, short playerId) {
        for (MapListener mapListener : mapListeners.getArray()) {
            mapListener.onTilesReveal(points, false, playerId);
        }
    }

    @Override
    public void revealSightOfEvil(Point centre, int radius, int durationTicks, short playerId) {
        for (MapListener mapListener : mapListeners.getArray()) {
            mapListener.onSightOfEvil(centre, radius, durationTicks, playerId);
        }
    }

    @Override
    public void disableFogOfWar(short playerId) {
        for (MapListener mapListener : mapListeners.getArray()) {
            mapListener.onFogOfWarDisabled(playerId);
        }
    }

    @Override
    public void setFogOfWar(boolean fogOfWar) {

        // DK II (0x50C800) reveals the whole map when the option is off, like the Reveal Map special does (0x451EF0)
        if (!fogOfWar) {
            for (short playerId : levelInfo.getPlayers().keySet()) {
                if (playerId >= Player.KEEPER1_ID) {
                    disableFogOfWar(playerId);
                }
            }
        }
    }

    @Override
    public void resetFogOfWar(short playerId) {
        for (MapListener mapListener : mapListeners.getArray()) {
            mapListener.onFogOfWarReset(playerId);
        }
    }

    @Override
    public void setGoldDensity(OptionLevel goldDensity) {
        if (goldDensity == OptionLevel.NORMAL) {
            return; // The normal gold, a mined seam keeps its maximum
        }

        // DK II (0x50C800) changes the gold of the Gold terrain alone, the gems stay as they are
        for (IMapTileController tile : mapData) {
            if (tile.getTerrainId() == GOLD_TERRAIN_ID) {
                int gold = goldDensity.apply(tile.getGold());
                entityData.setComponent(tile.getEntityId(), new Gold(gold, gold));
            }
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
    }

    @Override
    public void processTick(float tpf) {
        this.update(tpf);
    }

    @Override
    public Set<Point> getTerrainBatches(List<Point> startingPoints, int x1, int x2, int y1, int y2) {
        Set<Point> batches = new HashSet<>();
        for (Point start : startingPoints) {
            findTerrainBatch(start, null, batches, x1, x2, y1, y2);
        }
        return batches;
    }

    private void findTerrainBatch(Point p, Short terrainId, Set<Point> batches, int x1, int x2, int y1, int y2) {

        // See the constraints
        if (p.x < x1 || p.x >= x2 || p.y < y1 || p.y >= y2) {
            return;
        }

        IMapTileController tile = getMapData().getTile(p);
        if (terrainId == null) {
            terrainId = tile.getTerrainId();
        }

        if (!batches.contains(p)) {
            if (tile.getTerrainId() == terrainId) {

                // Add the coordinate
                batches.add(p);

                // Find north
                findTerrainBatch(new Point(p.x, p.y - 1), terrainId, batches, x1, x2, y1, y2);

                // Find east
                findTerrainBatch(new Point(p.x + 1, p.y), terrainId, batches, x1, x2, y1, y2);

                // Find south
                findTerrainBatch(new Point(p.x, p.y + 1), terrainId, batches, x1, x2, y1, y2);

                // Find west
                findTerrainBatch(new Point(p.x - 1, p.y), terrainId, batches, x1, x2, y1, y2);
            }
        }
    }

    @Override
    public int getPlayerSkeletonCapacity(short playerId) {
        int capacity = 0;
        for (IRoomController roomController : getRoomsByFunction(AbstractRoomController.ObjectType.PRISONER, playerId)) {
            capacity += roomController.getObjectControl(AbstractRoomController.ObjectType.PRISONER).getMaxCapacity();
        }

        return capacity;
    }

    @Override
    public boolean isSolid(Point p) {
        return mapInformation.isSolid(p);
    }

    @Override
    public void addRoomCoordinate(EntityId roomInstance, Collection<Point> points) {
        RoomInstance instance = roomControllers.get(roomInstance).getRoomInstance();
        instance.addCoordinates(points);
        instance.setWallSections(WallSection.findWallSections(instance, mapData, kwdFile));
        for (Point point : points) {
            getMapData().getTile(point).setRoomId(roomInstance);
        }
    }

    /**
     * A tile next to rooms has become a wall or stopped being one. Like in DK
     * II (MyRooms_4ECDB0, 0x4ECDB0), the rooms next to it that have wall
     * furniture lay out their furniture again.
     *
     * @param p the changed tile
     */
    private void updateRoomWalls(Point p) {
        Set<IRoomController> rooms = new HashSet<>();
        for (Point neighbour : WorldUtils.getSurroundingTiles(mapData, p, false)) {
            IRoomController roomController = getRoomControllerByCoordinates(neighbour);
            if (roomController != null && roomController.getRoom().getFlags().contains(Room.RoomFlag.SPECIAL_WALLS)) {
                rooms.add(roomController);
            }
        }
        for (IRoomController roomController : rooms) {
            RoomInstance instance = roomController.getRoomInstance();
            instance.setWallSections(WallSection.findWallSections(instance, mapData, kwdFile));
            roomController.construct();
        }
    }
}
