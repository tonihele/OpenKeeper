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

import com.simsilica.es.EntityId;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.trigger.AbstractThingTriggerControl;
import toniarts.openkeeper.game.trigger.TriggerActionData;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.PlayerBreachFixtures;
import toniarts.openkeeper.tools.convert.map.Trigger;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.tools.convert.map.TriggerGeneric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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

    @Test
    void treeStopsWithTheCreatureRemovedFromTheMap() throws Exception {
        List<String> calls = new ArrayList<>();
        CreatureTriggerControl control = convertedTree(proxy(ICreatureController.class, (method, args) -> {
            calls.add(method.getName());
            return null;
        }));

        control.doAction(new TriggerActionData(2, null, TriggerAction.ActionType.REMOVE_FROM_MAP));

        // Not armed, the tree isn't walked again and the creature isn't asked whether it is dead
        Method isArmed = AbstractThingTriggerControl.class.getDeclaredMethod("isArmed");
        isArmed.setAccessible(true);
        assertFalse((Boolean) isArmed.invoke(control));
        assertEquals(List.of("removeFromMap"), calls);
    }

    @Test
    void forceFirstPersonPossessesTheCreatureForItsOwnKeeper() throws Exception {
        assertEquals(List.of("2:true"), forceFirstPerson(null));
    }

    @Test
    void forceFirstPersonLeavesTheCreaturePossessedUntilNow() throws Exception {
        assertEquals(List.of("1:false", "2:true"), forceFirstPerson(new EntityId(1)));
    }

    /**
     * Forces first person on creature 2 of the other player. There is no player
     * service here, the local player isn't told to possess it.
     */
    private List<String> forceFirstPerson(EntityId possessed) throws Exception {
        List<String> calls = new ArrayList<>();
        ICreaturesController creatures = proxy(ICreaturesController.class, (method, args) -> switch (method.getName()) {
            case "getPossessedCreature" ->
                (short) args[0] == OTHER_PLAYER_ID ? possessed : fail(method);
            case "createController" ->
                possessable((EntityId) args[0], calls);
            default ->
                fail(method);
        });

        convertedTree(possessable(new EntityId(2), calls), creatures)
                .doAction(new TriggerActionData(2, null, TriggerAction.ActionType.FORCE_FIRST_PERSON));
        return calls;
    }

    private static ICreatureController possessable(EntityId entityId, List<String> calls) {
        return proxy(ICreatureController.class, (method, args) -> switch (method.getName()) {
            case "getEntityId" ->
                entityId;
            case "getOwnerId" ->
                OTHER_PLAYER_ID;
            case "setPossession" -> {
                calls.add(entityId.getId() + ":" + args[0]);
                yield null;
            }
            default ->
                fail(method);
        });
    }

    private CreatureTriggerControl convertedTree(ICreatureController creature) throws Exception {
        return convertedTree(creature, null);
    }

    /**
     * A tree of "when Converted, add 1 to flag 1", bound to the creature
     */
    private CreatureTriggerControl convertedTree(ICreatureController creature, ICreaturesController creatures) throws Exception {
        Map<Integer, Trigger> triggers = Map.of(
                1, PlayerBreachFixtures.condition(1, TriggerGeneric.TargetType.CREATURE_CONVERTED, -1, 0, 255),
                -1, PlayerBreachFixtures.action(-1, 1, 0));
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
        CreatureTriggerControl control = new CreatureTriggerControl(game, levelInfo, null, null, creatures, 1, TRIGGER_PLAYER_ID, null, false);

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
