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
package toniarts.openkeeper.game.controller.creature;

import com.badlogic.gdx.ai.fsm.StateMachine;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An idle creature that the keeper dropped into a room does the room's job
 * before looking for other work
 */
@SuppressWarnings("unchecked")
class DroppedJobStateTest {

    @Test
    void idleCreatureDoesItsDroppedJob() {
        List<String> calls = new ArrayList<>();
        AtomicReference<CreatureState> currentState = new AtomicReference<>();

        CreatureState.IDLE.enter(creature(needsFirst -> true, false, calls, currentState));

        assertEquals(CreatureState.WORK, currentState.get());
        assertTrue(calls.contains("doDroppedJob"));
        assertFalse(calls.contains("findWork"));
    }

    @Test
    void idleCreatureWithoutDroppedJobLooksForWork() {
        List<String> calls = new ArrayList<>();
        AtomicReference<CreatureState> currentState = new AtomicReference<>();

        CreatureState.IDLE.enter(creature(needsFirst -> false, false, calls, currentState));

        assertTrue(calls.contains("findWork"));
    }

    @Test
    void hungryCreatureThatCantEatDoesItsDroppedJob() {
        List<String> calls = new ArrayList<>();
        AtomicReference<CreatureState> currentState = new AtomicReference<>();

        // The job waits for the need, but there is no food to be had
        CreatureState.IDLE.enter(creature(needsFirst -> !needsFirst, true, calls, currentState));

        assertEquals(CreatureState.WORK, currentState.get());
        assertTrue(calls.contains("goToEat"));
        assertFalse(calls.contains("findWork"));
    }

    @Test
    void creatureThatHasJustLandedDoesTheJobBeforeItsObjective() {
        List<String> calls = new ArrayList<>();
        AtomicReference<CreatureState> currentState = new AtomicReference<>();
        ICreatureController hero = creature(needsFirst -> false, false, calls, currentState);

        CreatureState.IDLE.enter((ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "startDroppedJob" -> true;
                    case "hasObjective" -> throw new AssertionError("The hero looks at its objective");
                    default -> method.invoke(hero, args);
                }));

        assertEquals(CreatureState.WORK, currentState.get());
    }

    private static ICreatureController creature(Predicate<Boolean> droppedJob, boolean hungry, List<String> calls,
            AtomicReference<CreatureState> currentState) {
        StateMachine<ICreatureController, CreatureState> stateMachine = (StateMachine<ICreatureController, CreatureState>) Proxy.newProxyInstance(
                StateMachine.class.getClassLoader(), new Class<?>[]{StateMachine.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "changeState" -> {
                        currentState.set((CreatureState) args[0]);
                        yield true;
                    }
                    case "getCurrentState" -> currentState.get();
                    default -> defaultValue(method.getReturnType());
                });
        return (ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> {
                    calls.add(method.getName());
                    return switch (method.getName()) {
                        case "doDroppedJob" -> droppedJob.test((Boolean) args[0]);
                        case "isHungry" -> hungry;
                        case "getStateMachine" -> stateMachine;
                        default -> defaultValue(method.getReturnType());
                    };
                });
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) {
            return null;
        }
        if (type == boolean.class) {
            return false;
        }
        if (type == char.class) {
            return '\0';
        }
        return 0;
    }
}
