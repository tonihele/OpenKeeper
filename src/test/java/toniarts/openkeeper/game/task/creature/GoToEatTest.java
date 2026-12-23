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
package toniarts.openkeeper.game.task.creature;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Food;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A hungry creature walks to the food and eats it once
 */
class GoToEatTest {

    private final EntityData entityData = new DefaultEntityData();
    private final List<Object> eaten = new ArrayList<>();
    private final IEntityController foodController = proxy(IEntityController.class, (name, args) -> null);
    private boolean hungry = true;
    private boolean foodOnTheMap = true;

    @Test
    void foodThatIsStillThereFeedsAHungryCreatureOnce() {
        EntityId food = entityData.createEntity();
        entityData.setComponents(food, new Food(), new Position(0, new Vector3f(4, 0, 6)));
        GoToEat task = task(food);

        assertEquals(TaskType.GO_TO_EAT, task.getTaskType());
        assertEquals(new Point(4, 6), task.getTaskLocation());
        assertEquals(new Vector2f(4, 6), task.getTarget(null));
        assertTrue(task.isValid(null));

        task.executeTask(creature(), 0);

        assertEquals(List.of(foodController), eaten);
        assertFalse(task.isValid(null));
    }

    @Test
    void fullCreatureOrMissingFoodMakesTheTaskInvalid() {
        EntityId food = entityData.createEntity();
        entityData.setComponents(food, new Food(), new Position(0, new Vector3f(4, 0, 6)));
        GoToEat task = task(food);

        hungry = false;
        assertFalse(task.isValid(null));

        hungry = true;
        foodOnTheMap = false;
        assertNull(task.getTaskLocation());
        assertFalse(task.isValid(null));
    }

    @Test
    void foodWithoutAPositionHasNoTarget() {
        EntityId food = entityData.createEntity();
        entityData.setComponent(food, new Food());

        assertNull(task(food).getTarget(null));
    }

    private GoToEat task(EntityId food) {
        IMapTileInformation tile = proxy(IMapTileInformation.class, (name, args) -> "getLocation".equals(name) ? new Point(4, 6) : null);
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> switch (name) {
            case "getEntityLocation" -> foodOnTheMap ? tile : null;
            case "getEntityController" -> foodController;
            default -> null;
        });
        return new GoToEat(null, null, lookup, food, entityData, proxy(ICreatureController.class, (name, args) -> "isHungry".equals(name) ? hungry : null));
    }

    private ICreatureController creature() {
        return proxy(ICreatureController.class, (name, args) -> {
            if ("eat".equals(name)) {
                eaten.add(args[0]);
            }
            return null;
        });
    }

    private interface Answer {

        Object answer(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    break;
            }
            Object result = answer.answer(method.getName(), args);
            if (result == null && method.getReturnType() == boolean.class) {
                return false;
            }
            return result;
        });
    }
}
