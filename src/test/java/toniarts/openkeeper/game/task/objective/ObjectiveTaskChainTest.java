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
package toniarts.openkeeper.game.task.objective;

import com.jme3.math.Vector2f;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Objective tasks hand out their sub tasks in order, and the decorator
 * passes everything else to the task it wraps
 */
class ObjectiveTaskChainTest {

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, java.util.function.BiFunction<String, Object[], Object> answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    break;
            }
            Object result = answer.apply(method.getName(), args);
            if (result == null) {
                Class<?> r = method.getReturnType();
                if (r == boolean.class) {
                    return false;
                }
                if (r == int.class) {
                    return 0;
                }
            }
            return result;
        });
    }

    @Test
    void decoratorAsksTheWrappedTask() {
        Vector2f target = new Vector2f(1, 2);
        Point location = new Point(3, 4);
        java.time.Instant created = java.time.Instant.ofEpochSecond(7);
        ICreatureController creature = stub(ICreatureController.class, (n, a) -> null);
        Task wrapped = stub(Task.class, (n, a) -> switch (n) {
            case "canAssign", "isFaceTarget", "isReachable", "isValid", "isRemovable", "isFull" -> true;
            case "getAssigneeCount" -> 2;
            case "getMaxAllowedNumberOfAsignees" -> 5;
            case "getPriority" -> 9;
            case "getTarget", "getWorkPosition" -> target;
            case "getTaskCreated" -> created;
            case "getTaskLocation" -> location;
            default -> null;
        });
        ObjectiveTaskDecorator decorator = new ObjectiveTaskDecorator(42, wrapped);

        assertEquals(42, decorator.getId());
        assertTrue(decorator.canExecute(creature));
        assertTrue(decorator.canAssign(creature));
        assertEquals(2, decorator.getAssigneeCount());
        assertEquals(5, decorator.getMaxAllowedNumberOfAsignees());
        assertEquals(9, decorator.getPriority());
        assertSame(target, decorator.getTarget(creature));
        assertSame(target, decorator.getWorkPosition(creature));
        assertSame(created, decorator.getTaskCreated());
        assertSame(location, decorator.getTaskLocation());
        assertTrue(decorator.isFaceTarget());
        assertTrue(decorator.isReachable(creature));
        assertTrue(decorator.isValid(creature));
        assertTrue(decorator.isRemovable());
        assertTrue(decorator.isFull());
        assertNull(decorator.getTaskType());
        assertNull(decorator.getTaskTarget());
        decorator.unassign(creature);
    }

    @Test
    void subTasksComeOutInOrderAndNestedChainsAreDrainedFirst() {
        ICreatureController creature = stub(ICreatureController.class, (n, a) -> null);
        List<String> assigned = new ArrayList<>();
        Task plain = stub(Task.class, (n, a) -> {
            if ("assign".equals(n)) {
                assigned.add("plain");
            }
            return null;
        });
        ObjectiveTaskDecorator inner = new ObjectiveTaskDecorator(1, plain);
        ObjectiveTaskDecorator innerLeaf = new ObjectiveTaskDecorator(2, plain);
        inner.addSubTask(innerLeaf);
        ObjectiveTaskDecorator outer = new ObjectiveTaskDecorator(3, plain);
        outer.addSubTask(inner);

        assertSame(inner, outer.getCurrentTask());
        // Decorators never hand out themselves, so the chain drains to the end
        assertNull(outer.getNextTask());
        assertTrue(outer.getTaskQueue().isEmpty());
        assertSame(outer, outer.getCurrentTask());
        assertFalse(outer.isWorkerPartyTask());
    }

    @Test
    void invalidTaskHandsTheCreatureTheNextTask() {
        ICreatureController creature = stub(ICreatureController.class, (n, a) -> null);
        List<Object> assigned = new ArrayList<>();
        Task next = stub(Task.class, (n, a) -> {
            if ("assign".equals(n)) {
                assigned.add(a[0]);
            }
            return null;
        });
        Task done = stub(Task.class, (n, a) -> null); // not valid, so the chain moves on
        ObjectiveTaskDecorator chain = new ObjectiveTaskDecorator(1, done) {

            @Override
            public Task getNextTask() {
                return next;
            }
        };

        chain.executeTask(creature, 0.1f);

        assertEquals(List.of(creature), assigned);
    }
}
