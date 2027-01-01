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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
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

/**
 * The total cost of a room floats up from the tile where the drag began, once the last tile is laid (DKII.EXE
 * 0x4C7380)
 */
class RoomCostFigureTest {

    private static final short KEEPER = 3;
    private static final short ROOM_ID = 2;
    private static final Point START = new Point(4, 3);

    private final List<List<Object>> events = new ArrayList<>();
    private final GameWorldController world = world();

    @Test
    void theKeeperSeesWhatTheLaidTilesCost() {
        world.showRoomCost(START, KEEPER, ROOM_ID, 6);

        assertEquals(List.of(List.of(GameEventType.GOLD_COLLECTED, 600, START, KEEPER)), events);
    }

    @Test
    void aPlacementThatLaidNothingShowsNothing() {
        world.showRoomCost(START, KEEPER, ROOM_ID, 0);

        assertEquals(List.of(), events);
    }

    private GameWorldController world() {
        GameMap map = new GameMap(1, 1);
        map.getTiles()[0][0] = new Tile();
        Terrain path = TerrainFixtures.terrain((short) 0, TerrainFixtures.flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, (short) 0);
        Room room = RoomFixtures.room(ROOM_ID, 100);
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                path;
            case "getThings", "getPlayers" ->
                List.of();
            case "getRoomById" ->
                room;
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                Map.of();
            default ->
                null;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        return new GameWorldController(
                proxy(IGameController.class, (name, args) -> name.equals("getEntityLookupService") ? lookup : null),
                levelInfo, new DefaultEntityData(), Map.of(), Map.of(), null,
                proxy(GameEventService.class, (name, args) -> {
                    events.add(List.of(args));
                    return null;
                }));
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
