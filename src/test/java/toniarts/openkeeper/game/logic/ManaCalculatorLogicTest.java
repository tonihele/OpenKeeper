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
package toniarts.openkeeper.game.logic;

import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerManaControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.OptionLevel;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ManaCalculatorLogicTest {

    private static final short KEEPER = Player.KEEPER1_ID;

    @Test
    void manaRegenerationOptionScalesTheChangeOfTheSecond() {
        assertEquals(1003, manaAfterASecond(OptionLevel.NORMAL, 3));
        assertEquals(997, manaAfterASecond(OptionLevel.NORMAL, -3));

        // Half, rounded towards zero
        assertEquals(1001, manaAfterASecond(OptionLevel.LOW, 3));
        assertEquals(999, manaAfterASecond(OptionLevel.LOW, -3));

        assertEquals(1006, manaAfterASecond(OptionLevel.HIGH, 3));
        assertEquals(994, manaAfterASecond(OptionLevel.HIGH, -3));
    }

    @Test
    void manaRegenerationOptionScalesGainsLessLosses() {

        // 4 - 1 = 3 halves to 1, halving the gain and the loss apart would give 2
        assertEquals(1001, manaAfterASecond(OptionLevel.LOW, 4, -1));
        assertEquals(1006, manaAfterASecond(OptionLevel.HIGH, 4, -1));
    }

    private static int manaAfterASecond(OptionLevel manaRegeneration, int... manaGenerations) {
        Keeper keeper = new Keeper(false, KEEPER);
        EntityData entityData = new DefaultEntityData();
        entityData.setComponent(entityData.createEntity(), new KeeperComponent(KEEPER));
        PlayerManaControl manaControl = new PlayerManaControl(keeper, entityData, Map.of(MiscType.MAXIMUM_MANA_THRESHOLD,
                CreatureSleepFixtures.variable(MiscType.MAXIMUM_MANA_THRESHOLD, 200000)));
        manaControl.addMana(1000);
        IPlayerController playerController = (IPlayerController) Proxy.newProxyInstance(IPlayerController.class.getClassLoader(),
                new Class<?>[]{IPlayerController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getKeeper" ->
                keeper;
            case "getManaControl" ->
                manaControl;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        for (int manaGeneration : manaGenerations) {
            entityData.setComponents(entityData.createEntity(), new Mana(manaGeneration), new Owner(KEEPER, KEEPER));
        }

        new ManaCalculatorLogic(List.of(playerController), entityData, manaRegeneration).processTick(1);

        return manaControl.getMana();
    }

}
