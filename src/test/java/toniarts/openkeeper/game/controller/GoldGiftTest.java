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
import com.simsilica.es.filter.FieldFilter;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.state.session.GameSessionListener;
import toniarts.openkeeper.game.state.session.GameSessionServiceListener;
import toniarts.openkeeper.game.state.session.LocalGameSession;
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
 * A keeper gives gold to another keeper, never more than it has, and it goes
 * to the receiver's Treasury (DKII.EXE 0x514100)
 */
class GoldGiftTest {

    private static final short GIVER_ID = 3;
    private static final short RECEIVER_ID = 4;
    private static final short PATH_ID = 0;
    private static final short TREASURY_TERRAIN_ID = 20;
    private static final int GOLD_PER_TILE = 3000;
    private static final Point GIVER_TREASURY = new Point(1, 1);
    private static final Point RECEIVER_TREASURY = new Point(4, 1);
    private static final Point RECEIVER_HEART = new Point(5, 2);

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain treasuryTerrain = TerrainFixtures.terrain(TREASURY_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, TREASURY_TERRAIN_ID);
    private final Room treasury = RoomFixtures.room("Treasury", (short) 5, TREASURY_TERRAIN_ID, Room.TileConstruction.NORMAL,
            Room.RoomFlag.PLACEABLE_ON_LAND);
    private final Map<Short, Keeper> keepers = Map.of(GIVER_ID, new Keeper(false, GIVER_ID), RECEIVER_ID, new Keeper(false, RECEIVER_ID));
    private final DefaultEntityData entityData = entityData();
    private final Map<Short, PlayerGoldControl> goldControls = Map.of(GIVER_ID, new PlayerGoldControl(keepers.get(GIVER_ID), entityData),
            RECEIVER_ID, new PlayerGoldControl(keepers.get(RECEIVER_ID), entityData));
    private final GameWorldController world = world();

    @Test
    void askingForMoreThanTheKeeperHasGivesAllItsGold() {
        world.addGold(GIVER_ID, 1000);
        world.addGold(RECEIVER_ID, 200);

        assertEquals(1000, world.giveGold(GIVER_ID, RECEIVER_ID, 5000));

        assertEquals(0, goldControls.get(GIVER_ID).getGold());
        assertEquals(0, stored(GIVER_TREASURY));
        assertEquals(1200, goldControls.get(RECEIVER_ID).getGold());
        assertEquals(1200, stored(RECEIVER_TREASURY));
    }

    @Test
    void negativeRequestMovesNothing() {
        world.addGold(GIVER_ID, 1000);
        world.addGold(RECEIVER_ID, 200);

        assertEquals(0, world.giveGold(GIVER_ID, RECEIVER_ID, -300));

        assertEquals(1000, goldControls.get(GIVER_ID).getGold());
        assertEquals(200, goldControls.get(RECEIVER_ID).getGold());
    }

    @Test
    void givingToItselfOrToNoKeeperMovesNothing() {
        world.addGold(GIVER_ID, 1000);

        assertEquals(0, world.giveGold(GIVER_ID, GIVER_ID, 300));
        assertEquals(0, world.giveGold(GIVER_ID, (short) 5, 300));

        assertEquals(1000, goldControls.get(GIVER_ID).getGold());
    }

    @Test
    void theClientsRequestReachesTheServerAsItsOwnAction() {
        LocalGameSession session = new LocalGameSession();
        List<String> requests = new ArrayList<>();
        session.addGameSessionServiceListener(proxy(GameSessionServiceListener.class, (name, args) -> requests.add(name + Arrays.toString(args))));

        session.giveGold(RECEIVER_ID, 500);

        assertEquals(List.of("onGiveGold[4, 500, 3]"), requests);
    }

    /**
     * The local player is keeper 3
     */
    @Test
    void onlyTheGiverAndTheReceiverAreTold() {
        LocalGameSession session = new LocalGameSession();
        List<String> callbacks = new ArrayList<>();
        session.addGameSessionListener(proxy(GameSessionListener.class, (name, args) -> callbacks.add(name + Arrays.toString(args))));

        session.goldGiven(GIVER_ID, RECEIVER_ID, 500);
        session.goldGiven(RECEIVER_ID, GIVER_ID, 200);
        session.goldGiven(RECEIVER_ID, (short) 5, 100);

        assertEquals(List.of("onGoldGiven[3, 4, 500]", "onGoldGiven[4, 3, 200]"), callbacks);
    }

    @Test
    void goldThatDoesNotFitInTheTreasuryLandsAtTheReceiversHeart() {
        world.addGold(GIVER_ID, 1000);
        world.addGold(RECEIVER_ID, 2600);

        assertEquals(1000, world.giveGold(GIVER_ID, RECEIVER_ID, 1000));

        assertEquals(0, goldControls.get(GIVER_ID).getGold());
        assertEquals(GOLD_PER_TILE, goldControls.get(RECEIVER_ID).getGold());
        List<Integer> looseGold = entityData.findEntities(new FieldFilter<>(Owner.class, "ownerId", Player.NEUTRAL_PLAYER_ID), Owner.class, Gold.class).stream()
                .map(id -> entityData.getComponent(id, Gold.class).gold).toList();
        assertEquals(List.of(600), looseGold);
    }

    private static DefaultEntityData entityData() {
        DefaultEntityData data = new DefaultEntityData();
        data.setComponents(data.createEntity(), new KeeperComponent(GIVER_ID), new Gold(0, 0));
        data.setComponents(data.createEntity(), new KeeperComponent(RECEIVER_ID), new Gold(0, 0));
        return data;
    }

    private int stored(Point tile) {
        return world.getMapController().getRoomControllerByCoordinates(tile).getObjectControl(ObjectType.GOLD).getCurrentCapacity();
    }

    /**
     * A 6x3 map of path, the left half owned by the giver and the right half
     * by the receiver, each with a one tile Treasury
     */
    private GameWorldController world() {
        keepers.get(RECEIVER_ID).setDungeonHeartLocation(RECEIVER_HEART);
        GameMap map = new GameMap(6, 3);
        for (int x = 0; x < 6; x++) {
            for (int y = 0; y < 3; y++) {
                Point tile = new Point(x, y);
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return tile.equals(GIVER_TREASURY) || tile.equals(RECEIVER_TREASURY) ? TREASURY_TERRAIN_ID : PATH_ID;
                    }

                    @Override
                    public short getPlayerId() {
                        return tile.x < 3 ? GIVER_ID : RECEIVER_ID;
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
                keepers;
            case "getPlayer" ->
                keepers.get((Short) args[0]);
            default ->
                null;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings = Map.of(
                Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE, GOLD_PER_TILE),
                Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 9999));
        GameWorldController gameWorld = new GameWorldController(
                proxy(IGameController.class, (name, args) -> name.equals("getEntityLookupService") ? lookup : null),
                levelInfo, entityData, settings,
                Map.of(GIVER_ID, playerController(keepers.get(GIVER_ID)), RECEIVER_ID, playerController(keepers.get(RECEIVER_ID))),
                null, proxy(GameEventService.class, (name, args) -> null));
        gameWorld.setEntityPositionLookup(lookup);
        return gameWorld;
    }

    private IPlayerController playerController(Keeper keeper) {
        PlayerGoldControl goldControl = goldControls.get(keeper.getId());
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(treasury));
        return proxy(IPlayerController.class, (name, args) -> switch (name) {
            case "getRoomControl" ->
                roomControl;
            case "getGoldControl" ->
                goldControl;
            default ->
                null;
        });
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
