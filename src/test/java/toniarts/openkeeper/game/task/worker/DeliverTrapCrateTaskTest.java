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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.ITrapsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeliverTrapCrateTaskTest {

    private static final short SENTRY = 1;

    private final EntityData entityData = new DefaultEntityData();
    private final List<EntityId> armed = new ArrayList<>();
    private final List<String> crateCalls = new ArrayList<>();
    private EntityId blueprint;
    private EntityId crate;
    private ICreatureController worker;
    private DeliverTrapCrateTask task;

    @BeforeEach
    void setUp() {
        blueprint = entityData.createEntity();
        entityData.setComponent(blueprint, new TrapViewState(SENTRY, true));
        EntityId workerId = entityData.createEntity();
        crate = entityData.createEntity();
        entityData.setComponent(crate, new HauledBy(workerId));
        worker = (ICreatureController) Proxy.newProxyInstance(ICreatureController.class.getClassLoader(),
                new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getEntityId" -> workerId;
            case "fireEvent" -> null;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> throw new UnsupportedOperationException(method.getName());
        });
        task = new DeliverTrapCrateTask(stub(INavigationService.class), stub(IMapController.class), entityData, trapsController(),
                objectsController(), blueprint, new Point(12, 8), crate);
    }

    @Test
    void soldBlueprintLeavesTheCrateOnTheTile() {
        entityData.removeComponent(blueprint, TrapViewState.class);

        assertTrue(task.isValid(worker));
        task.executeTask(worker, 0);

        assertEquals(List.of("setHaulable"), crateCalls);
        assertTrue(armed.isEmpty());
        assertFalse(task.isValid(worker));
    }

    @Test
    void intactBlueprintIsArmedAndTheCrateUsedUp() {
        assertTrue(task.isValid(worker));
        task.executeTask(worker, 0);

        assertEquals(List.of(blueprint), armed);
        assertEquals(List.of("setHaulable", "remove"), crateCalls);
    }

    @Test
    void crateNoLongerCarriedIsNotValidAndLeftAlone() {
        entityData.removeComponent(crate, HauledBy.class);

        assertFalse(task.isValid(worker));
        task.unassign(worker);

        assertTrue(crateCalls.isEmpty());
    }

    private static <T> T stub(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            throw new UnsupportedOperationException(method.getName());
        }));
    }

    private ITrapsController trapsController() {
        return (ITrapsController) Proxy.newProxyInstance(ITrapsController.class.getClassLoader(), new Class<?>[]{ITrapsController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "armTrap" -> {
                armed.add((EntityId) args[0]);
                yield null;
            }
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private IObjectsController objectsController() {
        IObjectController controller = (IObjectController) Proxy.newProxyInstance(IObjectController.class.getClassLoader(),
                new Class<?>[]{IObjectController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "setHaulable", "remove" -> {
                crateCalls.add(method.getName());
                yield null;
            }
            default -> throw new UnsupportedOperationException(method.getName());
        });
        return (IObjectsController) Proxy.newProxyInstance(IObjectsController.class.getClassLoader(), new Class<?>[]{IObjectsController.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "createController" -> controller;
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

}
