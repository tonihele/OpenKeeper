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
package toniarts.openkeeper.game.task.worker;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A creature putting gold in a Treasury makes the coins clink only when there was room for some of it, as in
 * DK II (0x466AC0). At a Dungeon Heart it hands over all its gold, and what the heart can't hold lands as loose gold
 * (0x4F3C60)
 */
class CarryGoldToTreasuryTaskTest {

    private static final short KEEPER = 3;
    private static final Point TILE = new Point(5, 6);

    private final List<String> calls = new ArrayList<>();

    @Test
    void storingGoldClinks() {
        task(200).executeTask(creature(300), 0);

        assertEquals(List.of("substractGold 100", "fireEvent CREATURE_STORE_GOLD " + TILE), calls);
    }

    @Test
    void fullTreasuryStaysQuiet() {
        task(300).executeTask(creature(300), 0);

        assertEquals(List.of("substractGold 0"), calls);
    }

    /**
     * The room is only looked at again once the creature is there, one that
     * fills up on the way doesn't turn it around (0x470C80)
     */
    @Test
    void walksOnWhenTheTreasuryFillsUp() {
        CarryGoldToTreasuryTask task = taskFor(300, room(KEEPER));

        assertTrue(task.isValid(creature(300)));

        task.executeTask(creature(300), 0);

        assertFalse(task.isValid(creature(300)), "The trip ends at the Treasury, full or not");
    }

    @Test
    void turnsAroundWhenTheTreasuryIsLost() {
        assertFalse(taskFor(0, room((short) (KEEPER + 1))).isValid(creature(300)));
    }

    /**
     * A Treasury with no space left
     */
    private IRoomController room(short ownerId) {
        IRoomObjectControl<?> full = (IRoomObjectControl<?>) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IRoomObjectControl.class},
                (proxy, method, args) -> method.getName().equals("isFullCapacity"));
        return (IRoomController) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IRoomController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getOwnerId" ->
                ownerId;
            case "getObjectControl" ->
                full;
            default ->
                false;
        });
    }

    @Test
    void fullDungeonHeartGetsTheRestAsLooseGold() {
        task(200, 16000).executeTask(creature(300), 0);

        assertEquals(List.of("addLooseGold 5 6 200 max 250", "substractGold 300", "fireEvent CREATURE_STORE_GOLD " + TILE), calls);
    }

    @Test
    void dungeonHeartWithRoomForAllDropsNothing() {
        task(0, 15000).executeTask(creature(300), 0);

        assertEquals(List.of("substractGold 300", "fireEvent CREATURE_STORE_GOLD " + TILE), calls);
    }

    private CarryGoldToTreasuryTask task(int goldLeft) {
        return task(goldLeft, null);
    }

    private CarryGoldToTreasuryTask taskFor(int goldLeft, IRoomController room) {
        IGameWorldController gameWorldController = (IGameWorldController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IGameWorldController.class},
                (proxy, method, args) -> method.getName().equals("addGold") ? goldLeft : null);
        return new CarryGoldToTreasuryTask(null, null, TILE, KEEPER, room, gameWorldController, null, Map.of());
    }

    /**
     * @param goldLeft the gold the room has no place for
     * @param heartGold the gold in the Dungeon Heart after the creature's visit, {@code null} for a Treasury
     */
    private CarryGoldToTreasuryTask task(int goldLeft, Integer heartGold) {
        IGameWorldController gameWorldController = (IGameWorldController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IGameWorldController.class},
                (proxy, method, args) -> method.getName().equals("addGold") ? goldLeft : null);
        IObjectsController objectsController = (IObjectsController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IObjectsController.class}, (proxy, method, args) -> {
                    if (method.getName().equals("addLooseGold")) {
                        calls.add("addLooseGold " + args[0] + " " + args[1] + " " + args[2] + " max " + args[3]);
                    }
                    return null;
                });
        IRoomObjectControl goldControl = (IRoomObjectControl) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IRoomObjectControl.class},
                (proxy, method, args) -> method.getName().equals("getCurrentCapacity") ? heartGold : null);
        IRoomController room = (IRoomController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IRoomController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "isDungeonHeart" ->
                heartGold != null;
            case "getObjectControl" ->
                goldControl;
            default ->
                null;
        });
        return new CarryGoldToTreasuryTask(null, null, TILE, KEEPER, room, gameWorldController, objectsController, Map.of(
                MiscType.MAX_GOLD_PER_TREASURY_TILE, VariableFixtures.miscVariable(MiscType.MAX_GOLD_PER_TREASURY_TILE, 3000),
                MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, VariableFixtures.miscVariable(MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 250)));
    }

    private ICreatureController creature(int gold) {
        return (ICreatureController) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ICreatureController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getGold" ->
                gold;
            case "substractGold" -> {
                calls.add("substractGold " + args[0]);
                yield null;
            }
            case "fireEvent" -> {
                calls.add("fireEvent " + args[0] + " " + args[1]);
                yield null;
            }
            default ->
                null;
        });
    }
}
