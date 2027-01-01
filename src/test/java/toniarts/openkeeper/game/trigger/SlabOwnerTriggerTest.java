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
package toniarts.openkeeper.game.trigger;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.map.IMapData;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.TriggerAction.ActionType;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric;

/**
 * The Display Slab Owner action names the owner that the tile has when the
 * action runs as the crown holder, Off takes the crown holder away
 * (DKII.EXE 0x518AD0, case 0x2E)
 */
class SlabOwnerTriggerTest {

    @Test
    void onTakesTheOwnerOfTheTileAndOffClearsIt() {
        IKwdFile kwd = proxy(IKwdFile.class, (p, m, a) -> Map.of(1, new TriggerGeneric(null)));
        ILevelInfo level = proxy(ILevelInfo.class, (p, m, a) -> kwd);
        List<Object> holders = new ArrayList<>();
        IGameController game = proxy(IGameController.class, (p, m, a) -> {
            assertEquals("setCrownHolder", m.getName());
            holders.add(a[0]);
            return null;
        });

        // A map of one tile, at 3, 8, that Keeper 2 owns
        IMapTileController tile = proxy(IMapTileController.class, (p, m, a) -> Player.KEEPER2_ID);
        IMapData mapData = proxy(IMapData.class, (p, m, a) -> (int) a[0] == 3 && (int) a[1] == 8 ? tile : null);
        IMapController map = proxy(IMapController.class, (p, m, a) -> mapData);
        TriggerControl control = new TriggerControl(game, level, null, map, null, null, 1);

        control.doAction(slabOwnerAction(1, 4, 9));
        assertEquals(List.of(Player.KEEPER2_ID), holders, "The coordinates of the action are 1-based");

        control.doAction(slabOwnerAction(1, 40, 90));
        assertEquals(List.of(Player.KEEPER2_ID), holders, "A tile outside the map changes nothing");

        control.doAction(slabOwnerAction(0, 0, 0));
        assertEquals(List.of(Player.KEEPER2_ID, (short) 0), holders);
    }

    private static TriggerActionData slabOwnerAction(int available, int x, int y) {
        TriggerActionData action = new TriggerActionData(2, null, ActionType.DISPLAY_SLAB_OWNER);
        action.setUserData("available", (short) available);
        action.setUserData("posX", x);
        action.setUserData("posY", y);
        return action;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
