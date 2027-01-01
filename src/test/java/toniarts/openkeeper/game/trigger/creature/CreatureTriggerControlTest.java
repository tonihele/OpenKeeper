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
package toniarts.openkeeper.game.trigger.creature;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.trigger.AbstractThingTriggerControl;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PlayerBreachFixtures;
import toniarts.openkeeper.tools.convert.map.Trigger;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Converted event of a creature tree. It fires when the creature's owner
 * changes, and a creature that has died or been removed (no owner left to ask)
 * must not break the level script
 */
class CreatureTriggerControlTest {

    private static final short TRIGGER_PLAYER_ID = 5;
    private static final short OTHER_PLAYER_ID = 3;

    private final int[] flags = new int[2];
    private boolean dead = false;
    private boolean pickedUp = false;
    private short ownerId = TRIGGER_PLAYER_ID;

    @Test
    void convertedFiresWhenTheCreatureGetsAnotherOwner() throws Exception {
        CreatureTriggerControl control = convertedTree(creature());
        control.update(1);
        ownerId = OTHER_PLAYER_ID;
        control.update(1);
        assertEquals(1, flags[1]);
    }

    @Test
    void convertedIgnoresCreatureThatIsGone() throws Exception {
        CreatureTriggerControl control = convertedTree(creature());
        control.update(1);

        // A dead or removed creature has no Owner component, asking for its owner would throw
        dead = true;
        ownerId = -1;
        control.update(1);
        control.update(1);
        assertEquals(0, flags[1]);
    }

    @Test
    void convertedIgnoresMissingCreature() throws Exception {
        CreatureTriggerControl control = convertedTree(null);
        control.update(1);
        assertEquals(0, flags[1]);
    }

    /**
     * Level 6b: Lord Ironhelm escapes, he is removed from the map and the next
     * action sets the flag that loses the level
     */
    @ParameterizedTest
    @EnumSource(value = TriggerGeneric.TargetType.class, names = {"CREATURE_CREATED", "CREATURE_PICKED_UP"})
    void actionsAfterRemoveFromMapStillRun(TriggerGeneric.TargetType event) throws Exception {
        CreatureTriggerControl control = tree(creature(), Map.of(
                1, PlayerBreachFixtures.condition(1, event, -1, 2, 255),
                -1, PlayerBreachFixtures.removeFromMap(-1, -2),
                -2, PlayerBreachFixtures.action(-2, 1, 0),
                2, PlayerBreachFixtures.condition(2, TriggerGeneric.TargetType.CREATURE_KILLED, -3, 0, 255),
                -3, PlayerBreachFixtures.action(-3, 0, 0)));
        control.update(1);
        pickedUp = true;
        control.update(1);
        control.update(1);

        assertTrue(dead);
        assertEquals(1, flags[1]);
        assertEquals(0, flags[0], "Removed isn't killed");
    }

    /**
     * A tree of "when Converted, add 1 to flag 1", bound to the creature
     */
    private CreatureTriggerControl convertedTree(ICreatureController creature) throws Exception {
        return tree(creature, Map.of(
                1, PlayerBreachFixtures.condition(1, TriggerGeneric.TargetType.CREATURE_CONVERTED, -1, 0, 255),
                -1, PlayerBreachFixtures.action(-1, 1, 0)));
    }

    private CreatureTriggerControl tree(ICreatureController creature, Map<Integer, Trigger> triggers) throws Exception {
        IKwdFile kwdFile = proxy(IKwdFile.class, (method, args) -> method.getName().equals("getTriggers") ? triggers : fail(method));
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (method, args) -> switch (method.getName()) {
            case "getLevelData" ->
                kwdFile;
            case "getFlag" ->
                flags[((Number) args[0]).intValue()];
            case "setFlag" -> {
                flags[((Number) args[0]).intValue()] = (int) args[1];
                yield null;
            }
            default ->
                fail(method);
        });
        IGameController game = proxy(IGameController.class, (method, args) -> null); // No player controllers
        CreatureTriggerControl control = new CreatureTriggerControl(game, levelInfo, null, null, null, 1, TRIGGER_PLAYER_ID, null, null, false);

        Method setThing = AbstractThingTriggerControl.class.getDeclaredMethod("setThing", Object.class);
        setThing.setAccessible(true);
        setThing.invoke(control, creature);
        return control;
    }

    private ICreatureController creature() {
        return proxy(ICreatureController.class, (method, args) -> switch (method.getName()) {
            case "isDead" ->
                dead;
            case "getOwnerId" ->
                dead ? failOwner() : ownerId;
            case "isPickedUp" ->
                pickedUp;
            case "removeFromMap" -> {
                dead = true;
                yield null;
            }
            default ->
                fail(method);
        });
    }

    private static short failOwner() {
        throw new NullPointerException("owner is null");
    }

    private static Object fail(Method method) {
        throw new UnsupportedOperationException(method.getName());
    }

    private interface Handler {

        Object handle(Method method, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method, args));
    }
}
