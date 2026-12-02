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
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The level script's Alter Terrain Type action (DKII.EXE 0x518AD0)
 */
class AlterTerrainActionTest {

    private static final short KEEPER_ID = 3;
    private static final short PATH_ID = 0;
    private static final short ROOM_TERRAIN_ID = 20;
    private static final int EFFECT_ID = 326;

    private final EntityData entityData = new DefaultEntityData();
    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain roomTerrain = TerrainFixtures.terrain(ROOM_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, ROOM_TERRAIN_ID);
    private final Room room = room();
    private final List<Vector3f> effects = new ArrayList<>();
    private final List<Integer> effectIds = new ArrayList<>();

    @Test
    void tileThatAlreadyHasTheTerrainIsLeftAlone() {
        GameWorldController world = world();

        world.alterTerrain(new Point(1, 1), ROOM_TERRAIN_ID, KEEPER_ID);

        assertEquals(1, world.getMapController().getRoomControllers().size());
        assertEquals(List.of(), effectIds);
    }

    @Test
    void roomTerrainBuildsARoomTileOnTheTileAndPlaysTheEffect() {
        GameWorldController world = world();

        // The script counts from 1
        world.alterTerrain(new Point(2, 2), ROOM_TERRAIN_ID, KEEPER_ID);

        IMapController map = world.getMapController();
        assertEquals(PATH_ID, map.getMapData().getTile(3, 3).getTerrainId());
        assertEquals(ROOM_TERRAIN_ID, map.getMapData().getTile(2, 2).getTerrainId());
        assertEquals(KEEPER_ID, map.getMapData().getTile(2, 2).getOwnerId());
        assertNotNull(map.getRoomControllerByCoordinates(new Point(2, 2)));
        assertNull(map.getRoomControllerByCoordinates(new Point(3, 3)));
        assertEquals(2, map.getRoomControllers().size());
        assertEquals(List.of(EFFECT_ID), effectIds);
        assertEquals(2.5f, effects.get(0).x);
        assertEquals(2.5f, effects.get(0).z);
    }

    @Test
    void plainTerrainTakesTheTileOutOfItsRoom() {
        GameWorldController world = world();

        world.alterTerrain(new Point(1, 1), PATH_ID, KEEPER_ID);

        IMapController map = world.getMapController();
        assertEquals(PATH_ID, map.getMapData().getTile(1, 1).getTerrainId());
        assertNull(map.getRoomControllerByCoordinates(new Point(1, 1)));
        assertEquals(List.of(EFFECT_ID), effectIds);
    }

    /**
     * A 5x5 map of path owned by player 3, with a one tile room at (1, 1)
     */
    private GameWorldController world() {
        GameMap map = new GameMap(5, 5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                boolean inRoom = x == 1 && y == 1;
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return inRoom ? ROOM_TERRAIN_ID : PATH_ID;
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
                map;
            case "getTerrain" ->
                (short) args[0] == PATH_ID ? path : roomTerrain;
            case "getRoomByTerrain", "getRoomById" ->
                room;
            case "getPlayer" ->
                new toniarts.openkeeper.tools.convert.map.Player();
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
        GameEventService events = proxy(GameEventService.class, (name, args) -> {
            if (name.equals("emitEffect")) {
                effectIds.add((int) args[0]);
                effects.add((Vector3f) args[1]);
            }
            return null;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        GameWorldController world = new GameWorldController(
                proxy(IGameController.class, (name, args) -> name.equals("getEntityLookupService") ? lookup : null),
                levelInfo, entityData,
                Map.of(), Map.of(KEEPER_ID, proxy(IPlayerController.class, (name, args) -> switch (name) {
                    case "getRoomControl" ->
                        new PlayerRoomControl(keeper, List.of(room));
                    case "getGoldControl" ->
                        new PlayerGoldControl(keeper);
                    default ->
                        null;
                })), null, events);
        world.setEntityPositionLookup(lookup);
        return world;
    }

    private static Room room() {
        Room room = RoomFixtures.room((short) 12, 0, Room.RoomFlag.PLACEABLE_ON_LAND);
        try {
            java.lang.reflect.Field field = Room.class.getDeclaredField("tileConstruction");
            field.setAccessible(true);
            field.set(room, Room.TileConstruction.NORMAL);
            field = Room.class.getDeclaredField("objects");
            field.setAccessible(true);
            field.set(room, List.of((short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0));
            field = Room.class.getDeclaredField("terrainId");
            field.setAccessible(true);
            field.set(room, ROOM_TERRAIN_ID);
            field = Room.class.getDeclaredField("name");
            field.setAccessible(true);
            field.set(room, "Test Room");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return room;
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
