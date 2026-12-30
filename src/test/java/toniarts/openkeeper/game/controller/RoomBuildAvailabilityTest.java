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
import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The server only builds the rooms the player has
 */
class RoomBuildAvailabilityTest {

    private static final short KEEPER_ID = Player.KEEPER1_ID;
    private static final short PATH_ID = 8;
    private static final short ROOM_TERRAIN_ID = 20;
    private static final Point TILE = new Point(1, 1);

    private final Terrain path = TerrainFixtures.terrain(PATH_ID,
            flags(Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.PLAYER_COLOURED_PATH), 0, 10, 10, PATH_ID);
    private final Terrain roomTerrain = TerrainFixtures.terrain(ROOM_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Room library = RoomFixtures.room("Library", (short) 6, ROOM_TERRAIN_ID, Room.TileConstruction.NORMAL,
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(library));
    private final GameWorldController world = world();

    @Test
    void aRoomIsOnlyBuiltOnceItIsDiscovered() {
        build();
        assertNull(world.getMapController().getRoomControllerByCoordinates(TILE), "The level doesn't have the room");

        roomControl.setTypeAvailable(library, true, false);
        build();
        assertNull(world.getMapController().getRoomControllerByCoordinates(TILE), "The room is still to be researched");

        roomControl.onResearchResultsAdded(library);
        build();
        assertNotNull(world.getMapController().getRoomControllerByCoordinates(TILE));
    }

    private void build() {
        Vector2f tile = new Vector2f(TILE.x, TILE.y);
        world.build(tile, tile, KEEPER_ID, library.getRoomId());
        for (int i = 0; i < 5; i++) {
            world.processRoomActions();
        }
    }

    private GameWorldController world() {
        short[][] terrains = new short[3][3];
        short[][] owners = new short[3][3];
        for (int i = 0; i < 9; i++) {
            terrains[i / 3][i % 3] = PATH_ID;
            owners[i / 3][i % 3] = KEEPER_ID;
        }
        var map = TerrainFixtures.map(terrains, owners);
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                (short) args[0] == PATH_ID ? path : roomTerrain;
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
        EntityData entityData = new DefaultEntityData();
        entityData.setComponents(entityData.createEntity(), new KeeperComponent(KEEPER_ID), new Gold(0, 0));
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper, entityData);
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
                levelInfo, entityData, Map.of(), Map.of(KEEPER_ID, playerController),
                null, proxy(GameEventService.class, (name, args) -> null));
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
