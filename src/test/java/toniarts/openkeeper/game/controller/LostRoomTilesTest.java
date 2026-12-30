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
package toniarts.openkeeper.game.controller;

import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.storage.RoomLairControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * What a keeper loses with a destroyed room tile, and when an attacked room
 * falls
 */
class LostRoomTilesTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;
    private static final short LAIR_TERRAIN_ID = 20;
    private static final int ROOM_TILE_HEALTH = 10000;
    private static final Point FIRST = new Point(1, 1);
    private static final Point SECOND = new Point(2, 1);

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 660, 660, PATH_ID);
    private final Terrain lairTerrain = TerrainFixtures.terrain(LAIR_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, ROOM_TILE_HEALTH, ROOM_TILE_HEALTH, PATH_ID);
    private final Room lair = RoomFixtures.room("Lair", (short) 2, LAIR_TERRAIN_ID, Room.TileConstruction.NORMAL,
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final GameWorldController world = world();
    private final IMapController map = world.getMapController();

    @Test
    void onlyTheBedOnTheDestroyedTileIsLost() {
        EntityId lostBed = bed(FIRST);
        EntityId bed = bed(SECOND);

        world.destroyRoomTiles(List.of(FIRST));

        assertNull(entityData.getComponent(lostBed, Position.class));
        assertNotNull(entityData.getComponent(bed, Position.class));
        assertEquals(List.of(bed), List.copyOf(getLairControl(SECOND).getItems()));
    }

    /**
     * DK II keeps one health for the whole room (DKII.EXE 0x4E5300)
     */
    @Test
    void roomFallsWhenTheHealthOfAllItsTilesIsGone() {
        map.getMapData().getTile(FIRST).setHealth(100);

        for (int blow = 1; blow <= 10; blow++) {
            map.applyClaimTile(SECOND, ENEMY_ID, null);
            assertEquals(KEEPER_ID, map.getMapData().getTile(FIRST).getOwnerId());
        }
        assertEquals(100, map.getMapData().getTile(FIRST).getHealth() + map.getMapData().getTile(SECOND).getHealth());

        map.applyClaimTile(SECOND, ENEMY_ID, null);

        assertEquals(ENEMY_ID, map.getMapData().getTile(FIRST).getOwnerId());
        assertEquals(ENEMY_ID, map.getMapData().getTile(SECOND).getOwnerId());
        assertEquals(ROOM_TILE_HEALTH, map.getMapData().getTile(FIRST).getHealth());
    }

    private EntityId bed(Point tile) {
        EntityId bed = entityData.createEntity();
        entityData.setComponent(bed, new Position(0, WorldUtils.pointToVector3f(tile)));
        getLairControl(tile).addExistingItem(bed, tile);
        return bed;
    }

    private RoomLairControl getLairControl(Point tile) {
        return map.getRoomControllerByCoordinates(tile).getObjectControl(ObjectType.LAIR);
    }

    /**
     * A map of the keeper's path with a Lair of two tiles
     */
    private GameWorldController world() {
        GameMap gameMap = new GameMap(4, 4);
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                Point p = new Point(x, y);
                gameMap.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return p.equals(FIRST) || p.equals(SECOND) ? LAIR_TERRAIN_ID : PATH_ID;
                    }

                    @Override
                    public short getPlayerId() {
                        return KEEPER_ID;
                    }
                };
            }
        }
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                gameMap;
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            case "getTerrain" ->
                (short) args[0] == PATH_ID ? path : lairTerrain;
            case "getRoomByTerrain", "getRoomById" ->
                lair;
            case "getPlayer" ->
                new Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        Keeper keeper = new Keeper(false, KEEPER_ID);
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                Map.of(KEEPER_ID, keeper);
            default ->
                keeper;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());

        // A blow takes 1000 at 4 ticks a second
        Variable.MiscVariable.MiscType convertRoom = Variable.MiscVariable.MiscType.CONVERT_ROOM_HEALTH;
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(lair));
        entityData.setComponents(entityData.createEntity(), new KeeperComponent(KEEPER_ID), new Gold(0, 0));
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper, entityData);

        // The traps listen to the tiles and look the map up through the game world
        GameWorldController[] worldHolder = new GameWorldController[1];
        GameWorldController gameWorld = new GameWorldController(
                proxy(IGameController.class, (name, args) -> switch (name) {
                    case "getEntityLookupService" ->
                        lookup;
                    case "getGameWorldController" ->
                        worldHolder[0];
                    default ->
                        null;
                }),
                levelInfo, entityData, Map.of(convertRoom, VariableFixtures.miscVariable(convertRoom, 4000)),
                Map.of(KEEPER_ID, proxy(IPlayerController.class, (name, args) -> switch (name) {
                    case "getRoomControl" ->
                        roomControl;
                    case "getGoldControl" ->
                        goldControl;
                    default ->
                        null;
                })), null, proxy(GameEventService.class, (name, args) -> null));
        worldHolder[0] = gameWorld;
        gameWorld.setEntityPositionLookup(lookup);
        return gameWorld;
    }

    @FunctionalInterface
    private interface Handler {

        Object handle(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method.getName(), args)));
    }
}
