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
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The money of a sold Treasury goes to the Treasuries that are left, not to
 * the tiles that are about to be sold too
 */
class SellTreasuryTest {

    private static final short KEEPER_ID = 3;
    private static final short PATH_ID = 0;
    private static final short TREASURY_TERRAIN_ID = 20;
    private static final int TILE_COST = 1000;
    private static final int GOLD_PER_TILE = 3000;
    /** A three tile Treasury that is sold and a one tile Treasury that stays */
    private static final List<Point> SOLD = List.of(new Point(1, 1), new Point(2, 1), new Point(3, 1));
    private static final Point KEPT = new Point(5, 1);

    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final DefaultEntityData entityData = new DefaultEntityData();

    @Test
    void theWholeRefundReachesTheKeeper() throws Exception {
        GameWorldController world = world();

        world.sell(new Vector2f(1, 1), new Vector2f(3, 1), KEEPER_ID);
        for (int tick = 0; tick < 10; tick++) {
            world.processRoomActions();
        }

        int refund = SOLD.size() * TILE_COST / 2;
        assertEquals(refund, keeper.getGold());
        assertEquals(refund, world.getMapController().getRoomControllerByCoordinates(KEPT)
                .<toniarts.openkeeper.game.controller.room.storage.RoomGoldControl>getObjectControl(ObjectType.GOLD)
                .getCurrentCapacity());
    }

    /**
     * A 7x3 map of the keeper's path with the two Treasuries
     */
    private GameWorldController world() throws Exception {
        Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
        Terrain treasuryTerrain = TerrainFixtures.terrain(TREASURY_TERRAIN_ID,
                flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
        Room treasury = RoomFixtures.room("Treasury", (short) 5, TREASURY_TERRAIN_ID, Room.TileConstruction.NORMAL,
                Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
        Field cost = Room.class.getDeclaredField("cost");
        cost.setAccessible(true);
        cost.set(treasury, TILE_COST);

        GameMap map = new GameMap(7, 3);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 3; y++) {
                Point tile = new Point(x, y);
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return SOLD.contains(tile) || tile.equals(KEPT) ? TREASURY_TERRAIN_ID : PATH_ID;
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
        Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings = Map.of(
                Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE, GOLD_PER_TILE),
                Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 9999),
                Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, 50));
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper);
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(treasury));
        IPlayerController playerController = proxy(IPlayerController.class, (name, args) -> switch (name) {
            case "getRoomControl" ->
                roomControl;
            case "getGoldControl" ->
                goldControl;
            default ->
                null;
        });
        GameWorldController[] worldHolder = new GameWorldController[1];
        GameWorldController world = new GameWorldController(
                proxy(IGameController.class, (name, args) -> switch (name) {
                    case "getEntityLookupService" ->
                        lookup;
                    case "getGameWorldController" ->
                        worldHolder[0];
                    default ->
                        null;
                }),
                levelInfo, entityData, settings, Map.of(KEEPER_ID, playerController),
                null, proxy(GameEventService.class, (name, args) -> null));
        worldHolder[0] = world;
        world.setEntityPositionLookup(lookup);
        return world;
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
