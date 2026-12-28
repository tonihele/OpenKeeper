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
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.utils.Point;

/**
 * The flashing tiles of level_status, on a map of fakes: no game and no Dungeon Keeper II files needed.
 */
class FlashedTilesTest {

    private static final short RIVAL = LevelWorld.KEEPER + 1;

    /** A world of 40 x 20 tiles, with the tiles that flash for each player */
    private static WorldSource world(Map<Short, Set<Point>> flashing) {
        IMapTileController[][] tiles = new IMapTileController[40][20];
        IMapDataInformation data = (IMapDataInformation) Proxy.newProxyInstance(FlashedTilesTest.class.getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getTile")) {
                        return null;
                    }
                    Point p = (Point) args[0];
                    if (tiles[p.x][p.y] == null) {
                        tiles[p.x][p.y] = (IMapTileController) Proxy.newProxyInstance(FlashedTilesTest.class.getClassLoader(),
                                new Class<?>[]{IMapTileController.class}, (tileProxy, tileMethod, tileArgs) ->
                                tileMethod.getName().equals("isFlashed") && flashing.getOrDefault((Short) tileArgs[0], Set.of()).contains(p));
                    }
                    return tiles[p.x][p.y];
                });
        IMapController map = (IMapController) Proxy.newProxyInstance(FlashedTilesTest.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> method.getName().equals("getMapData") ? data : null);
        return (WorldSource) Proxy.newProxyInstance(FlashedTilesTest.class.getClassLoader(), new Class<?>[]{WorldSource.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "width" -> 40;
                    case "height" -> 20;
                    case "map" -> map;
                    default -> null;
                });
    }

    @Test
    void nothingFlashingIsAnEmptyListAndACountOfZero() {
        Map<String, Object> result = LevelReadTools.flashedTiles(world(new HashMap<>()));
        assertEquals(List.of(), result.get("flashedTiles"));
        assertEquals(0, result.get("flashedCount"));
    }

    @Test
    void theTilesOfTheKeeperAreListedRowByRowAndThoseOfOthersAreNot() {
        Map<Short, Set<Point>> flashing = new HashMap<>();
        flashing.put(LevelWorld.KEEPER, new HashSet<>(List.of(new Point(14, 24 - 10), new Point(15, 14), new Point(2, 15), new Point(30, 3))));
        flashing.put(RIVAL, new HashSet<>(List.of(new Point(5, 5))));
        Map<String, Object> result = LevelReadTools.flashedTiles(world(flashing));
        assertEquals(List.of(List.of(30, 3), List.of(14, 14), List.of(15, 14), List.of(2, 15)), result.get("flashedTiles"));
        assertEquals(4, result.get("flashedCount"));
    }

    @Test
    void moreThanTheLimitAreCutOffButAllAreCounted() {
        Set<Point> all = new HashSet<>();
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 15; x++) {
                all.add(new Point(x, y));
            }
        }
        Map<String, Object> result = LevelReadTools.flashedTiles(world(Map.of(LevelWorld.KEEPER, all)));
        assertEquals(LevelReadTools.MAX_FLASHED, ((List<?>) result.get("flashedTiles")).size());
        assertEquals(300, result.get("flashedCount"));
        // The first rows are the ones that stay: 13 full rows and 5 tiles of the next one
        assertEquals(List.of(4, 13), ((List<?>) result.get("flashedTiles")).get(199));
    }
}
