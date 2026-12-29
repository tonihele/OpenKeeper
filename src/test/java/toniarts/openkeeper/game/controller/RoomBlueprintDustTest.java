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

import com.jme3.math.Vector2f;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * Dust goes up from all the tiles a new room will take as the drag ends, before the tiles are laid one after the other
 * (DKII.EXE 0x442960)
 */
class RoomBlueprintDustTest {

    private static final short KEEPER_ID = Player.KEEPER1_ID;
    private static final short ROCK_ID = 1;
    private static final short PATH_ID = 8;
    private static final short ROOM_TERRAIN_ID = 20;

    private final Terrain rock = TerrainFixtures.terrain(ROCK_ID, flags(Terrain.TerrainFlag.SOLID), 0, 10, 10, ROCK_ID);
    private final Terrain path = TerrainFixtures.terrain(PATH_ID,
            flags(Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.PLAYER_COLOURED_PATH), 0, 10, 10, PATH_ID);
    private final Terrain roomTerrain = TerrainFixtures.terrain(ROOM_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Room library = RoomFixtures.room("Library", (short) 6, ROOM_TERRAIN_ID, Room.TileConstruction.NORMAL,
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final List<Point> dust = new ArrayList<>();
    private final GameWorldController world = world();

    @Test
    void allTilesThatWillBeLaidAreDustyAtOnce() {
        Point first = new Point(1, 1);
        Point last = new Point(3, 2);

        // One of the six tiles is rock
        Set<Point> laid = Set.of(first, new Point(2, 1), new Point(1, 2), new Point(2, 2), last);

        world.build(new Vector2f(first.x, first.y), new Vector2f(last.x, last.y), KEEPER_ID, library.getRoomId());
        world.processRoomActions();
        assertEquals(laid, new HashSet<>(dust));
        assertNull(world.getMapController().getRoomControllerByCoordinates(first), "The drag's first tile is laid last");

        for (int i = 0; i < 5; i++) {
            world.processRoomActions();
        }
        for (Point tile : laid) {
            assertNotNull(world.getMapController().getRoomControllerByCoordinates(tile));
        }
        assertEquals(laid.size(), dust.size());
    }

    @Test
    void anAreaWithoutATileToLayMakesNoDust() {
        world.build(new Vector2f(3, 1), new Vector2f(3, 1), KEEPER_ID, library.getRoomId());
        world.processRoomActions();

        assertEquals(List.of(), dust);
    }

    private GameWorldController world() {
        short none = Player.NEUTRAL_PLAYER_ID;
        GameMap map = TerrainFixtures.map(new short[][]{
            {ROCK_ID, ROCK_ID, ROCK_ID, ROCK_ID, ROCK_ID},
            {ROCK_ID, PATH_ID, PATH_ID, ROCK_ID, ROCK_ID},
            {ROCK_ID, PATH_ID, PATH_ID, PATH_ID, ROCK_ID},
            {ROCK_ID, ROCK_ID, ROCK_ID, ROCK_ID, ROCK_ID}
        }, new short[][]{
            {none, none, none, none, none},
            {none, KEEPER_ID, KEEPER_ID, none, none},
            {none, KEEPER_ID, KEEPER_ID, KEEPER_ID, none},
            {none, none, none, none, none}
        });
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                switch ((short) args[0]) {
                    case ROCK_ID ->
                        rock;
                    case PATH_ID ->
                        path;
                    default ->
                        roomTerrain;
                };
            case "getRoomByTerrain" ->
                (short) args[0] == ROOM_TERRAIN_ID ? library : null;
            case "getRoomById" ->
                library;
            case "getPlayer" ->
                new Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                Map.of(KEEPER_ID, keeper);
            case "getPlayer" ->
                keeper;
            default ->
                null;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(library));
        roomControl.setTypeAvailable(library, true, true);
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper);
        PlayerStatsControl statsControl = new PlayerStatsControl();
        IPlayerController playerController = proxy(IPlayerController.class, (name, args) -> switch (name) {
            case "getRoomControl" ->
                roomControl;
            case "getGoldControl" ->
                goldControl;
            case "getStatsControl" ->
                statsControl;
            default ->
                null;
        });
        GameWorldController gameWorld = new GameWorldController(
                proxy(IGameController.class, (name, args) -> name.equals("getEntityLookupService") ? lookup : null),
                levelInfo, new DefaultEntityData(), Map.of(), Map.of(KEEPER_ID, playerController), null,
                proxy(GameEventService.class, (name, args) -> {
                    if (args[0] == GameEventType.ROOM_TILE_MARKED) {
                        dust.add((Point) args[1]);
                    }
                    return null;
                }));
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
