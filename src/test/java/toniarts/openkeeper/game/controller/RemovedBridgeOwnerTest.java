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
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.BridgeRoomFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The water under a removed bridge belongs to nobody, like all terrain that
 * can't be owned
 */
class RemovedBridgeOwnerTest {

    private static final short KEEPER_ID = 3;
    private static final short PATH_ID = 1;
    private static final short WATER_ID = 4;
    private static final Point SOLD = new Point(1, 1);
    private static final Point DESTROYED = new Point(3, 1);

    private final EntityData entityData = new DefaultEntityData();
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private List<Point> bridges = List.of(SOLD, DESTROYED);
    private Set<Point> water = Set.of();
    private int width = 5;
    private int height = 3;

    @Test
    void soldAndDestroyedBridgeTilesBecomeNeutral() throws ReflectiveOperationException {
        GameWorldController world = world();

        world.sell(new Vector2f(SOLD.x, SOLD.y), new Vector2f(SOLD.x, SOLD.y), KEEPER_ID);
        world.processRoomActions();
        world.processRoomActions();
        world.destroyRoomTiles(List.of(DESTROYED));

        for (Point point : List.of(SOLD, DESTROYED)) {
            assertEquals(WATER_ID, world.getMapController().getMapData().getTile(point).getTerrainId());
            assertEquals(Player.NEUTRAL_PLAYER_ID, world.getMapController().getMapData().getTile(point).getOwnerId());
        }
    }

    @Test
    void saleMoneyThatFitsInNoTreasuryIsLeftOnTheKeepersFloor() throws ReflectiveOperationException {
        GameWorldController world = world();

        // There is no Treasury, the money of the sold bridge tile has to lie loose
        world.sell(new Vector2f(SOLD.x, SOLD.y), new Vector2f(SOLD.x, SOLD.y), KEEPER_ID);
        world.processRoomActions();
        world.processRoomActions();

        int money = 0;
        for (EntityId pile : entityData.findEntities(null, Gold.class, Position.class)) {
            Point point = WorldUtils.vectorToPoint(entityData.getComponent(pile, Position.class).position);
            assertEquals(KEEPER_ID, world.getMapController().getMapData().getTile(point).getOwnerId());
            money += entityData.getComponent(pile, Gold.class).gold;
        }
        assertEquals(BridgeRoomFixtures.woodenBridge().getCost() / 2, money);
    }

    @Test
    void moneyOfNeighbouringSoldBridgeTilesIsLeftOnTheKeepersFloorInFull() throws ReflectiveOperationException {
        bridges = List.of(SOLD, new Point(2, 1), DESTROYED);
        GameWorldController world = world();

        // The sale sweeps one tile of the row per tick
        world.sell(new Vector2f(SOLD.x, SOLD.y), new Vector2f(DESTROYED.x, DESTROYED.y), KEEPER_ID);
        for (int tick = 0; tick < 4; tick++) {
            world.processRoomActions();
        }

        int money = 0;
        for (EntityId pile : entityData.findEntities(null, Gold.class, Position.class)) {
            Point point = WorldUtils.vectorToPoint(entityData.getComponent(pile, Position.class).position);
            assertEquals(KEEPER_ID, world.getMapController().getMapData().getTile(point).getOwnerId());
            money += entityData.getComponent(pile, Gold.class).gold;
        }
        assertEquals(bridges.size() * (BridgeRoomFixtures.woodenBridge().getCost() / 2), money);
    }

    /**
     * A sale goes over the tiles wave by wave, the floor can lie next to a tile
     * of any of the waves
     */
    @ParameterizedTest
    @CsvSource({"1, 2", "1, 3", "4, 2", "4, 3", "2, 1", "3, 1", "2, 4", "3, 4"})
    void moneyOfASoldBridgeIsNeverLeftOnATileSoldWithIt(int floorX, int floorY) throws ReflectiveOperationException {
        Point floor = new Point(floorX, floorY);
        bridges = List.of(new Point(2, 2), new Point(3, 2), new Point(2, 3), new Point(3, 3));
        width = 6;
        height = 6;
        water = new HashSet<>();
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                Point tile = new Point(x, y);
                if (!bridges.contains(tile) && !tile.equals(floor)) {
                    water.add(tile);
                }
            }
        }
        GameWorldController world = world();

        world.sell(new Vector2f(2, 2), new Vector2f(3, 3), KEEPER_ID);
        for (int tick = 0; tick < 4; tick++) {
            world.processRoomActions();
        }

        int money = 0;
        for (EntityId pile : entityData.findEntities(null, Gold.class, Position.class)) {
            assertEquals(floor, WorldUtils.vectorToPoint(entityData.getComponent(pile, Position.class).position));
            money += entityData.getComponent(pile, Gold.class).gold;
        }
        assertEquals(bridges.size() * (BridgeRoomFixtures.woodenBridge().getCost() / 2), money);
    }

    /**
     * A 5x3 map of the keeper's path with bridge tiles, by default two separate
     * one tile bridges
     */
    private GameWorldController world() throws ReflectiveOperationException {
        Room bridge = BridgeRoomFixtures.woodenBridge();
        Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
        Terrain waterTerrain = TerrainFixtures.terrain(WATER_ID, flags(Terrain.TerrainFlag.WATER), 0, 10, 10, WATER_ID);
        Terrain bridgeTerrain = TerrainFixtures.terrain(BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID,
                flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10,
                BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID);
        GameMap map = new GameMap(width, height);
        setWater(map, waterTerrain);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                Point tile = new Point(x, y);
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        if (water.contains(tile)) {
                            return WATER_ID;
                        }
                        return bridges.contains(tile)
                                ? BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID : PATH_ID;
                    }

                    @Override
                    public short getPlayerId() {
                        return water.contains(tile) ? Player.NEUTRAL_PLAYER_ID : KEEPER_ID;
                    }
                };
            }
        }
        GameObject goldPile = GameObjectFixtures.goldPile();
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                (short) args[0] == PATH_ID ? path : (short) args[0] == WATER_ID ? waterTerrain : bridgeTerrain;
            case "getRoomByTerrain", "getRoomById" ->
                bridge;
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
                Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, 50),
                Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 9999));
        entityData.setComponents(entityData.createEntity(), new KeeperComponent(KEEPER_ID), new Gold(0, 0));
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper, entityData);
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(bridge));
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

    private static void setWater(GameMap map, Terrain water) throws ReflectiveOperationException {
        Field field = GameMap.class.getDeclaredField("water");
        field.setAccessible(true);
        field.set(map, water);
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
