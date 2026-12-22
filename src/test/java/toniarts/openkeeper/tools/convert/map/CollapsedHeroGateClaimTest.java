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
package toniarts.openkeeper.tools.convert.map;

import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.MapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A keeper can take a Hero Gate over once it has collapsed. The keeper's claimed
 * path is on the left of the 2x2 gate and the heroes' on the right
 */
class CollapsedHeroGateClaimTest {

    private static final short PATH = 1;
    private static final short GATE = 33;
    private static final Point GATE_BY_KEEPER = new Point(1, 1);
    private static final Point GATE_BY_HEROES = new Point(2, 1);
    private static final Set<Point> GATE_TILES = Set.of(GATE_BY_KEEPER, GATE_BY_HEROES, new Point(1, 2), new Point(2, 2));

    private DefaultEntityData entityData;
    private MapController mapController;
    private IRoomController gate;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        Terrain path = TerrainFixtures.terrain(PATH, EnumSet.of(TerrainFlag.OWNABLE, TerrainFlag.ATTACKABLE), 0, 100, 100, PATH);
        Terrain gateTerrain = TerrainFixtures.terrain(GATE, EnumSet.of(TerrainFlag.OWNABLE, TerrainFlag.ROOM), 0, 100, 100, GATE);
        Room gateRoom = HeroGateFixtures.heroGateRoom((short) 20, "Hero Gate [ 2x2 ]", Room.TileConstruction.HERO_GATE_2_BY_2);
        gateRoom.setFlags(EnumSet.of(Room.RoomFlag.PLACEABLE_ON_LAND));
        GameMap map = new GameMap(4, 4);
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                Tile tile = new Tile();
                tile.setTerrainId(GATE_TILES.contains(new Point(x, y)) ? GATE : PATH);
                tile.setPlayerId(x == 0 ? Player.KEEPER1_ID : Player.GOOD_PLAYER_ID);
                map.getTiles()[x][y] = tile;
            }
        }
        IKwdFile kwdFile = proxy(IKwdFile.class, Map.of("getMap", map, "getThings", List.of(),
                "getGameLevel", CreatureSleepFixtures.level(1), "getRoomByTerrain", gateRoom, "getDungeonHeart", new Room()),
                Map.of(PATH, path, GATE, gateTerrain));
        Map<Short, Keeper> players = Map.of(Player.KEEPER1_ID, new Keeper(false, Player.KEEPER1_ID),
                Player.GOOD_PLAYER_ID, new Keeper(true, Player.GOOD_PLAYER_ID));
        mapController = new MapController(kwdFile, null,
                Map.of(MiscType.CONVERT_ROOM_HEALTH, CreatureSleepFixtures.variable(MiscType.CONVERT_ROOM_HEALTH, 200)),
                null, entityData, proxy(ILevelInfo.class, Map.of("getPlayers", players), players), proxy(GameEventService.class, Map.of(), Map.of()));
        gate = mapController.getRoomControllerByCoordinates(GATE_BY_KEEPER);
    }

    @AfterEach
    void tearDown() {
        entityData.close();
    }

    @Test
    void onlyACollapsedGateCanBeClaimed() {
        List<Point> changed = new ArrayList<>();
        mapController.addListener(proxyListener(changed));
        assertFalse(mapController.isClaimableRoom(GATE_BY_KEEPER, Player.KEEPER1_ID));

        mapController.destroyRoom(gate);

        // The change of the tiles is what makes it a job for the Imps
        assertEquals(GATE_TILES, Set.copyOf(changed));
        assertTrue(mapController.isClaimableRoom(GATE_BY_KEEPER, Player.KEEPER1_ID));
    }

    @Test
    void theWholeGateIsClaimedAndStaysARuin() {
        mapController.destroyRoom(gate);

        mapController.applyClaimTile(GATE_BY_KEEPER, Player.KEEPER1_ID, null);
        assertEquals(Player.GOOD_PLAYER_ID, gate.getOwnerId());
        mapController.applyClaimTile(GATE_BY_KEEPER, Player.KEEPER1_ID, null);

        assertEquals(Player.KEEPER1_ID, gate.getOwnerId());
        for (Point p : GATE_TILES) {
            assertEquals(Player.KEEPER1_ID, mapController.getMapData().getTile(p).getOwnerId());
            assertEquals(GATE, mapController.getMapData().getTile(p).getTerrainId());
        }
        assertTrue(gate.isDestroyed());
        assertFalse(mapController.isClaimableRoom(GATE_BY_KEEPER, Player.KEEPER1_ID));
        assertTrue(mapController.isClaimableRoom(GATE_BY_HEROES, Player.GOOD_PLAYER_ID));
    }

    private static MapListener proxyListener(List<Point> changed) {
        return (MapListener) Proxy.newProxyInstance(MapListener.class.getClassLoader(), new Class<?>[]{MapListener.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("onTilesChange")) {
                        ((List<?>) args[0]).forEach(p -> changed.add((Point) p));
                    }
                    return null;
                });
    }

    /**
     * Answers with the value of the method, or with what the ID given to it
     * stands for
     */
    private static <T> T proxy(Class<T> type, Map<String, Object> values, Map<Short, ?> byId) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    Object value = values.get(method.getName());
                    return value == null && args != null && args.length == 1 && args[0] instanceof Short id
                            && method.getReturnType() != void.class ? byId.get(id) : value;
                }));
    }

}
