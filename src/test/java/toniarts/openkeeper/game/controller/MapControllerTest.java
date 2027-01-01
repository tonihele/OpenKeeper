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

import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MapControllerTest {

    private static final short ROCK = 2;
    private static final short CLAIMED_PATH = 8;
    private static final short REINFORCED_WALL = 9;
    private static final short LIBRARY = 15;
    private static final short KEEPER = Player.KEEPER1_ID;
    private static final short NEUTRAL = Player.NEUTRAL_PLAYER_ID;

    @Test
    void finishingAWallFinishesTheOuterCornerItClosesWithItsDiagonalWall() {

        // The claimed path in the middle has reinforced walls left and right, rock above. The rock corners touch the
        // path only diagonally
        List<Object[]> events = new ArrayList<>();
        MapController mapController = mapController(TerrainFixtures.map(new short[][]{
            {ROCK, ROCK, ROCK},
            {REINFORCED_WALL, CLAIMED_PATH, REINFORCED_WALL},
            {ROCK, ROCK, ROCK}
        }, new short[][]{
            {NEUTRAL, NEUTRAL, NEUTRAL},
            {KEEPER, KEEPER, KEEPER},
            {NEUTRAL, NEUTRAL, NEUTRAL}
        }), events, 4000);

        mapController.healTile(new Point(1, 0), KEEPER, null);

        assertWall(mapController, 1, 0, REINFORCED_WALL, KEEPER);
        assertWall(mapController, 0, 0, REINFORCED_WALL, KEEPER);
        assertWall(mapController, 2, 0, REINFORCED_WALL, KEEPER);
        assertWall(mapController, 0, 2, ROCK, NEUTRAL);
        assertWall(mapController, 2, 2, ROCK, NEUTRAL);
        assertEquals(1, events.size(), "Automatic corner conversions must not duplicate the worked tile cue");
        assertEquals(new Point(1, 0), events.getFirst()[3]);
    }

    @Test
    void completionReportsTheOldTerrainOnlyWhenTheWorkedTileConverts() {
        List<Object[]> events = new ArrayList<>();
        MapController controller = mapController(TerrainFixtures.map(new short[][]{
            {ROCK, ROCK, ROCK}, {ROCK, ROCK, ROCK}, {ROCK, ROCK, ROCK}
        }, new short[][]{
            {NEUTRAL, NEUTRAL, NEUTRAL}, {NEUTRAL, NEUTRAL, NEUTRAL}, {NEUTRAL, NEUTRAL, NEUTRAL}
        }), events, 1000);
        Point location = new Point(1, 1);
        controller.healTile(location, KEEPER, null);
        assertEquals(0, events.size(), "Partial reinforcement is silent");
        assertEquals(ROCK, controller.getMapData().getTile(location).getTerrainId());

        controller.healTile(location, KEEPER, null);
        assertWall(controller, 1, 1, REINFORCED_WALL, KEEPER);
        assertEquals(1, events.size());
        Object[] event = events.getFirst();
        assertEquals(GameEventType.TERRAIN_CONVERTED, event[0]);
        assertEquals(GameEvent.ThingFlag.TERRAIN, event[1]);
        assertEquals((int) ROCK, event[2], "Resolve the original bank, not the completed wall's bank");
        assertEquals(location, event[3]);

        controller.getMapData().getTile(location).setHealth(899);
        controller.healTile(location, KEEPER, null);
        controller.healTile(location, KEEPER, null);
        assertEquals(1, events.size(), "Repair and further work on the finished wall do not repeat completion");
    }

    @Test
    void roomHasTheHealthOfItsTilesTogetherAsTilesAndRoomsJoinIt() {
        MapController controller = mapController(TerrainFixtures.map(new short[][]{
            {ROCK, ROCK, ROCK, ROCK, ROCK, ROCK},
            {ROCK, LIBRARY, CLAIMED_PATH, LIBRARY, LIBRARY, ROCK},
            {ROCK, ROCK, ROCK, ROCK, ROCK, ROCK}
        }, new short[][]{
            {NEUTRAL, NEUTRAL, NEUTRAL, NEUTRAL, NEUTRAL, NEUTRAL},
            {NEUTRAL, KEEPER, KEEPER, KEEPER, KEEPER, NEUTRAL},
            {NEUTRAL, NEUTRAL, NEUTRAL, NEUTRAL, NEUTRAL, NEUTRAL}
        }));
        IRoomController room = controller.getRoomControllerByCoordinates(new Point(1, 1));
        IRoomController joiningRoom = controller.getRoomControllerByCoordinates(new Point(3, 1));
        controller.getMapData().getTile(1, 1).setHealth(3000);

        controller.addRoomCoordinate(room.getEntityId(), List.of(new Point(2, 1)));

        assertEquals(3660, room.getHealth());
        assertEquals(10660, room.getMaxHealth());

        controller.addRoomCoordinate(room.getEntityId(), joiningRoom.getRoomInstance().getCoordinates());

        assertEquals(23660, room.getHealth());
        assertEquals(30660, room.getMaxHealth());
    }

    private static void assertWall(MapController mapController, int x, int y, short terrainId, short ownerId) {
        IMapTileController tile = mapController.getMapData().getTile(x, y);
        assertEquals(terrainId, tile.getTerrainId(), "terrain at " + x + "," + y);
        assertEquals(ownerId, tile.getOwnerId(), "owner at " + x + "," + y);
    }

    private static MapController mapController(GameMap map) {
        return mapController(map, new ArrayList<>(), 4000);
    }

    private static MapController mapController(GameMap map, List<Object[]> events, int reinforcementRate) {
        Map<Short, Terrain> terrains = Map.of(
                ROCK, TerrainFixtures.terrain(ROCK, TerrainFixtures.flags(Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.TAGGABLE),
                        0, 165, 660, REINFORCED_WALL),
                CLAIMED_PATH, TerrainFixtures.terrain(CLAIMED_PATH, TerrainFixtures.flags(Terrain.TerrainFlag.OWNABLE),
                        0, 660, 660, ROCK),
                REINFORCED_WALL, TerrainFixtures.terrain(REINFORCED_WALL, TerrainFixtures.flags(Terrain.TerrainFlag.SOLID,
                        Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.TAGGABLE), 0, 900, 900, REINFORCED_WALL),
                LIBRARY, TerrainFixtures.terrain(LIBRARY, TerrainFixtures.flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE),
                        0, 10000, 10000, LIBRARY));
        Room library = RoomFixtures.room("", LIBRARY, LIBRARY, Room.TileConstruction.NORMAL);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getMap" -> map;
            case "getTerrain" -> terrains.get((Short) args[0]);
            case "getThings" -> List.of();
            case "getRoomByTerrain" -> library;
            case "getDungeonHeart" -> null;
            case "getGameLevel" -> CreatureSleepFixtures.level(4);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        Map<Short, Keeper> players = Map.of(NEUTRAL, new Keeper(false, NEUTRAL), KEEPER, new Keeper(false, KEEPER));
        ILevelInfo levelInfo = (ILevelInfo) Proxy.newProxyInstance(ILevelInfo.class.getClassLoader(), new Class<?>[]{ILevelInfo.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getPlayers" -> players;
            case "getPlayer" -> players.get((Short) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        GameEventService eventService = (GameEventService) Proxy.newProxyInstance(
                GameEventService.class.getClassLoader(), new Class<?>[]{GameEventService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("emit")) events.add(args);
                    return null;
                });
        return new MapController(kwdFile, null, Map.of(
                MiscType.REINFORCE_WALL_HEALTH, CreatureSleepFixtures.variable(MiscType.REINFORCE_WALL_HEALTH, reinforcementRate),
                MiscType.REPAIR_WALL_HEALTH, CreatureSleepFixtures.variable(MiscType.REPAIR_WALL_HEALTH, 4000)),
                null, new DefaultEntityData(), levelInfo, eventService);
    }

}
