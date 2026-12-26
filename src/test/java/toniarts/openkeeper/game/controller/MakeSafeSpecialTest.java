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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The Make Safe special reinforces the walls around every open tile of its
 * keeper, diagonals included, and restores the keeper's own damaged walls to
 * full health. Enemy and impenetrable walls are left alone (DKII.EXE 0x4A43E0)
 */
class MakeSafeSpecialTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;
    private static final short ROCK_ID = 1;
    private static final short WALL_ID = 2;
    private static final short IMPENETRABLE_ID = 3;
    private static final short SOLID_WALL_ID = 4;
    private static final int MAX_HEALTH = 100;

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain rock = TerrainFixtures.terrain(ROCK_ID, flags(Terrain.TerrainFlag.SOLID), 0, 10, 10, WALL_ID);
    private final Terrain wall = TerrainFixtures.terrain(WALL_ID, flags(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.OWNABLE,
            Terrain.TerrainFlag.ATTACKABLE), 0, 10, MAX_HEALTH, WALL_ID);
    private final Terrain impenetrable = TerrainFixtures.terrain(IMPENETRABLE_ID, flags(Terrain.TerrainFlag.SOLID,
            Terrain.TerrainFlag.IMPENETRABLE), 0, 10, 10, IMPENETRABLE_ID);
    private final Terrain fullWall = TerrainFixtures.terrain(SOLID_WALL_ID, flags(Terrain.TerrainFlag.SOLID,
            Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.ATTACKABLE), 0, MAX_HEALTH, MAX_HEALTH, SOLID_WALL_ID);
    private final GameObject special = GameObjectFixtures.gameObject("Special [ Make Safe ]",
            ObjectsController.OBJECT_SPECIAL_MAKE_SAFE_ID, 0, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final EntityData entityData = new DefaultEntityData();
    private GameWorldController world;

    @Test
    void reinforcesDiagonalAndOwnDamagedWalls() {
        world = world();
        EntityId make = entityData.createEntity();
        entityData.setComponents(make, new ObjectComponent(special.getObjectId(), ObjectType.SPECIAL),
                new Owner(KEEPER_ID, KEEPER_ID), new Position(0, new Vector3f(2, 0, 2)));

        world.pickUp(make, KEEPER_ID);

        var mapData = world.getMapController().getMapData();
        // Neutral rock on the diagonals is reinforced for the keeper
        for (int[] c : new int[][]{{1, 1}, {3, 1}, {1, 3}, {3, 3}}) {
            IMapTileController tile = mapData.getTile(c[0], c[1]);
            assertEquals(WALL_ID, tile.getTerrainId());
            assertEquals(KEEPER_ID, tile.getOwnerId());
        }
        // The damaged own wall is restored
        assertEquals(MAX_HEALTH, mapData.getTile(2, 1).getHealth());
        // The enemy wall, the impenetrable wall and rock two tiles away stay as they were
        assertEquals(ENEMY_ID, mapData.getTile(3, 2).getOwnerId());
        assertEquals(IMPENETRABLE_ID, mapData.getTile(1, 2).getTerrainId());
        assertEquals(ROCK_ID, mapData.getTile(0, 0).getTerrainId());
        assertEquals(ROCK_ID, mapData.getTile(2, 0).getTerrainId());
    }

    private short terrainAt(int x, int y) {
        if (x == 2 && y == 2) {
            return PATH_ID;
        }
        if (x == 2 && y == 1) {
            return WALL_ID; // Own, damaged
        }
        if (x == 3 && y == 2) {
            return WALL_ID; // Enemy
        }
        if (x == 1 && y == 2) {
            return IMPENETRABLE_ID;
        }
        if (x == 2 && y == 3) {
            return SOLID_WALL_ID; // Own, full health
        }
        return ROCK_ID;
    }

    private short ownerAt(int x, int y) {
        if ((x == 2 && y == 2) || (x == 2 && y == 1) || (x == 2 && y == 3)) {
            return KEEPER_ID;
        }
        return (x == 3 && y == 2) ? ENEMY_ID : 0;
    }

    /**
     * A 5x5 map with one open tile of the keeper in the middle
     */
    private GameWorldController world() {
        GameMap map = new GameMap(5, 5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                map.getTiles()[x][y] = TerrainFixtures.tile(terrainAt(x, y), ownerAt(x, y));
            }
        }
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                switch ((Short) args[0]) {
                    case PATH_ID -> path;
                    case ROCK_ID -> rock;
                    case WALL_ID -> wall;
                    case IMPENETRABLE_ID -> impenetrable;
                    default -> fullWall;
                };
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            case "getObject" ->
                special;
            case "getPlayer" ->
                new toniarts.openkeeper.tools.convert.map.Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                Map.of(KEEPER_ID, keeper, ENEMY_ID, new Keeper(false, ENEMY_ID));
            default ->
                keeper;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        IGameController gameController = proxy(IGameController.class, (name, args) -> switch (name) {
            case "getEntityLookupService" ->
                lookup;
            case "getGameWorldController" ->
                world;
            default ->
                null;
        });
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper);
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of());
        IPlayerController playerController = proxy(IPlayerController.class, (name, args) -> switch (name) {
            case "getRoomControl" ->
                roomControl;
            case "getGoldControl" ->
                goldControl;
            case "getStatsControl" ->
                new PlayerStatsControl(keeper);
            default ->
                null;
        });
        GameWorldController gameWorld = new GameWorldController(gameController, levelInfo, entityData, Map.of(),
                Map.of(KEEPER_ID, playerController, ENEMY_ID, playerController), null, proxy(GameEventService.class, (name, args) -> null));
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
