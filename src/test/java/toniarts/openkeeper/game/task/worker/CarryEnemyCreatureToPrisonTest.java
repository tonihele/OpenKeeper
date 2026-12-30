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

import com.simsilica.es.EntityId;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A captured enemy is carried to the prison cell and locked up there
 */
class CarryEnemyCreatureToPrisonTest {

    private static final Point CELL = new Point(5, 7);
    private static final short KEEPER = 3;

    private final EntityId prisonId = new EntityId(10);
    private final EntityId prisonerId = new EntityId(11);
    private final List<String> actions = new ArrayList<>();

    @Test
    void prisonerIsLockedUpAndStoredOnArrival() {
        CarryEnemyCreatureToPrison task = task();

        assertEquals(TaskType.CARRY_CREATURE_TO_JAIL, task.getTaskType());
        assertEquals("Carrying enemy creature to prison at " + CELL, task.toString());
        assertEquals(WorldUtils.pointToVector2f(CELL), task.getTarget(null));
        assertTrue(task.isValid(null));

        task.executeTask(null, 0);

        assertEquals(List.of("imprison " + KEEPER + " " + prisonId, "store " + prisonerId + " " + CELL, "end haul"), actions);
        assertFalse(task.isValid(null));
    }

    @Test
    void aFullPrisonTakesNobodyMore() {
        CarryEnemyCreatureToPrison task = task(true);

        assertFalse(task.isValid(null));
    }

    private CarryEnemyCreatureToPrison task() {
        return task(false);
    }

    @SuppressWarnings("unchecked")
    private CarryEnemyCreatureToPrison task(boolean full) {
        IRoomObjectControl<EntityId> storage = proxy(IRoomObjectControl.class, (name, args) -> switch (name) {
            case "isFullCapacity" -> full;
            case "addItem" -> {
                actions.add("store " + args[0] + " " + args[1]);
                yield null;
            }
            default -> null;
        });
        IRoomController room = proxy(IRoomController.class, (name, args) -> switch (name) {
            case "isRemoved", "isDestroyed" -> false;
            case "getOwnerId" -> KEEPER;
            case "getEntityId" -> prisonId;
            case "getObjectControl" -> storage;
            default -> null;
        });
        ICreatureController prisoner = proxy(ICreatureController.class, (name, args) -> switch (name) {
            case "getEntityId" -> prisonerId;
            case "imprison" -> {
                actions.add("imprison " + args[0] + " " + args[1]);
                yield null;
            }
            case "setHaulable" -> {
                actions.add("end haul");
                yield null;
            }
            default -> null;
        });
        return new CarryEnemyCreatureToPrison(null, null, CELL, KEEPER, room, null, prisoner);
    }

    private interface Call {

        Object invoke(String method, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    break;
            }
            Object result = call.invoke(method.getName(), args);
            if (result == null && method.getReturnType() == boolean.class) {
                return false;
            }
            return result;
        }));
    }
}
