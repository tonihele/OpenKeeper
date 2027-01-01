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
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * Gold given to a keeper is spread evenly over its Treasuries (DKII.EXE
 * 0x4BA420)
 */
class GoldGivenToKeeperTest {

    private static final short KEEPER_ID = 3;
    private static final short PATH_ID = 0;
    private static final short TREASURY_TERRAIN_ID = 20;
    private static final int GOLD_PER_TILE = 3000;
    private static final int TREASURY_COST = 50;
    private static final List<Point> TREASURY_TILES = List.of(new Point(1, 1), new Point(3, 1), new Point(5, 1));

    private final Terrain path = TerrainFixtures.terrain(PATH_ID,
            flags(Terrain.TerrainFlag.OWNABLE, Terrain.TerrainFlag.PLAYER_COLOURED_PATH), 0, 10, 10, PATH_ID);
    private final Terrain treasuryTerrain = TerrainFixtures.terrain(TREASURY_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, TREASURY_TERRAIN_ID);
    private final Room treasury = RoomFixtures.withCost(RoomFixtures.room("Treasury", (short) 5, TREASURY_TERRAIN_ID,
            Room.TileConstruction.NORMAL, Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE), TREASURY_COST);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final PlayerStatsControl stats = new PlayerStatsControl(keeper);
    private final GameWorldController world = world();

    @Test
    void goldIsSplitEvenlyOverTheTreasuries() {
        assertEquals(0, world.addGold(KEEPER_ID, 900));

        assertEquals(List.of(300, 300, 300), stored());
        assertEquals(900, keeper.getGold());
    }

    @Test
    void goldThatDoesNotFitInOneTreasuryGoesToTheOthers() {
        world.addGold(KEEPER_ID, TREASURY_TILES.get(0), 2900);

        assertEquals(0, world.addGold(KEEPER_ID, 3000));

        List<Integer> stored = stored();
        assertEquals(GOLD_PER_TILE, stored.get(0));
        assertEquals(5900, stored.stream().mapToInt(Integer::intValue).sum());
        assertEquals(stored.get(1), stored.get(2), 5);
        assertEquals(5900, keeper.getGold());
    }

    @Test
    void goldThatFitsNowhereIsReturned() {
        world.addGold(KEEPER_ID, 9000);

        assertEquals(500, world.addGold(KEEPER_ID, 500));

        assertEquals(List.of(GOLD_PER_TILE, GOLD_PER_TILE, GOLD_PER_TILE), stored());
        assertEquals(9000, keeper.getGold());
    }

    @Test
    void anAmountSmallerThanTheNumberOfTreasuriesGoesToTheFirstOne() {
        assertEquals(0, world.addGold(KEEPER_ID, 2));

        assertEquals(List.of(2, 0, 0), stored());
    }

    @Test
    void goldSpentOnBuildingIsCountedOnce() {
        world.addGold(KEEPER_ID, 900);

        world.build(new Vector2f(2, 1), new Vector2f(2, 1), KEEPER_ID, treasury.getRoomId());
        world.processRoomActions();

        assertEquals(TREASURY_COST, stats.getGoldSpentOnBuilding());
    }

    private List<Integer> stored() {
        return TREASURY_TILES.stream()
                .map(tile -> world.getMapController().getRoomControllerByCoordinates(tile))
                .map(room -> (Integer) room.getObjectControl(ObjectType.GOLD).getCurrentCapacity())
                .toList();
    }

    /**
     * A 7x3 map of path owned by player 3 with a one tile Treasury at each of
     * the TREASURY_TILES
     */
    private GameWorldController world() {
        GameMap map = new GameMap(7, 3);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                boolean inRoom = TREASURY_TILES.contains(new Point(x, y));
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return inRoom ? TREASURY_TERRAIN_ID : PATH_ID;
                    }

                    @Override
                    public short getPlayerId() {
                        return KEEPER_ID;
                    }
                };
            }
        }
        GameObject goldPile = GameObjectFixtures.goldPile();
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                (short) args[0] == PATH_ID ? path : treasuryTerrain;
            case "getRoomByTerrain", "getRoomById" ->
                treasury;
            case "getObject" ->
                goldPile;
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
                Map.of(KEEPER_ID, keeper);
            default ->
                keeper;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper);
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(treasury));
        roomControl.setTypeAvailable(treasury, true, true);
        GameWorldController gameWorld = new GameWorldController(
                proxy(IGameController.class, (name, args) -> name.equals("getEntityLookupService") ? lookup : null),
                levelInfo, new DefaultEntityData(),
                Map.of(Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE,
                        VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE, GOLD_PER_TILE)),
                Map.of(KEEPER_ID, proxy(IPlayerController.class, (name, args) -> switch (name) {
                    case "getRoomControl" ->
                        roomControl;
                    case "getGoldControl" ->
                        goldControl;
                    case "getStatsControl" ->
                        stats;
                    default ->
                        null;
                })), null, proxy(GameEventService.class, (name, args) -> null));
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
