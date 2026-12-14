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
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ManaGifted;
import toniarts.openkeeper.game.controller.player.PlayerManaControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A keeper gives mana to another keeper, never more than it has (DKII.EXE
 * 0x5141B0)
 */
class ManaGiftTest {

    private static final short GIVER_ID = 3;
    private static final short RECEIVER_ID = 4;

    private final Keeper giverKeeper = new Keeper(false, GIVER_ID);
    private final Keeper receiverKeeper = new Keeper(false, RECEIVER_ID);
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final GameWorldController world = world();

    @Test
    void askingForMoreThanTheKeeperHasGivesAllItsMana() {
        giverKeeper.setMana(1000);
        receiverKeeper.setMana(200);

        assertEquals(1000, world.giveMana(GIVER_ID, RECEIVER_ID, 5000));

        assertEquals(0, giverKeeper.getMana());
        assertEquals(1200, receiverKeeper.getMana());
        List<ManaGifted> gifts = entityData.findEntities(null, ManaGifted.class).stream()
                .map(id -> entityData.getComponent(id, ManaGifted.class)).toList();
        assertEquals(1, gifts.size());
        assertEquals(GIVER_ID, gifts.get(0).giverId);
        assertEquals(RECEIVER_ID, gifts.get(0).receiverId);
        assertEquals(1000, gifts.get(0).amount);
    }

    @Test
    void negativeRequestMovesNothing() {
        giverKeeper.setMana(1000);
        receiverKeeper.setMana(200);

        assertEquals(0, world.giveMana(GIVER_ID, RECEIVER_ID, -300));

        assertEquals(1000, giverKeeper.getMana());
        assertEquals(200, receiverKeeper.getMana());
    }

    private GameWorldController world() {
        GameMap map = new GameMap(1, 1);
        map.getTiles()[0][0] = new Tile();
        Terrain path = TerrainFixtures.terrain((short) 0, TerrainFixtures.flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, (short) 0);
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                path;
            case "getThings", "getPlayers" ->
                List.of();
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
        Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings = Map.of(
                Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD,
                VariableFixtures.miscVariable(Variable.MiscVariable.MiscType.MAXIMUM_MANA_THRESHOLD, 100000));
        PlayerManaControl giver = new PlayerManaControl(giverKeeper, settings);
        PlayerManaControl receiver = new PlayerManaControl(receiverKeeper, settings);
        GameWorldController gameWorld = new GameWorldController(
                proxy(IGameController.class, (name, args) -> name.equals("getEntityLookupService") ? lookup : null),
                levelInfo, entityData, settings,
                Map.of(GIVER_ID, proxy(IPlayerController.class, (name, args) -> giver),
                        RECEIVER_ID, proxy(IPlayerController.class, (name, args) -> receiver)),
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
