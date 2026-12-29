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

import com.badlogic.gdx.ai.fsm.DefaultStateMachine;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ChickenAi;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.ReaperStamp;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.chicken.ChickenState;
import toniarts.openkeeper.game.controller.chicken.IChickenController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ChickenAiSystemTest {

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<EntityId> ticked = new ArrayList<>();
    private final List<EntityId> grown = new ArrayList<>();
    private boolean hatched;
    private final ChickenAiSystem system = new ChickenAiSystem(entityData,
            proxy(IObjectsController.class, (name, args) -> name.equals("createChickenController")
                    ? chicken((EntityId) args[0]) : null));

    @AfterEach
    void close() {
        system.stop();
        entityData.close();
    }

    @Test
    void chickenResumesWhenTheReaperDisappears() {
        EntityId chicken = egg();
        entityData.setComponent(chicken, new ChickenAi(0, ChickenState.PECKING));
        EntityId reaper = entityData.createEntity();
        entityData.setComponents(reaper, new ReaperStamp(chicken, new Point(1, 1), 0),
                new CreatureAi(0, CreatureState.WANDER, (short) 27), new Position(0, new Vector3f()));
        system.processTick(0.25f);
        assertEquals(List.of(), ticked);

        entityData.removeEntity(reaper);
        system.processTick(0.25f);
        assertEquals(List.of(chicken), ticked);
    }

    @Test
    void eggsTakenAwayWhileHatchingAreDroppedWithoutGrowing() {
        EntityId first = egg();
        EntityId second = egg();
        system.processTick(0.25f);

        entityData.removeEntity(first);
        entityData.removeEntity(second);
        assertDoesNotThrow(() -> system.processTick(0.25f));
        ticked.clear();
        system.processTick(0.25f);

        assertEquals(List.of(), grown);
        assertEquals(List.of(), ticked);
    }

    @Test
    void eggGrowsIntoAChickenWhenItHatches() {
        EntityId egg = egg();
        hatched = true;
        system.processTick(0.25f);

        assertEquals(List.of(egg), grown);
    }

    private EntityId egg() {
        EntityId egg = entityData.createEntity();
        entityData.setComponents(egg, new ChickenAi(0, ChickenState.HATCHING_END), new Owner((short) 3, (short) 3),
                new Position(0, new Vector3f(1, 0, 1)));
        return egg;
    }

    /**
     * A chicken with the real states, that grows up like ObjectsController
     * does: from its owner and position
     */
    private IChickenController chicken(EntityId entity) {
        IChickenController[] chicken = new IChickenController[1];
        DefaultStateMachine<IChickenController, ChickenState> stateMachine = new DefaultStateMachine<>();
        chicken[0] = proxy(IChickenController.class, (name, args) -> switch (name) {
            case "getEntityId" -> entity;
            case "getStateMachine" -> stateMachine;
            case "compareTo" -> entity.compareTo(((IEntityController) args[0]).getEntityId());
            case "isStateTimeExceeded" -> hatched;
            case "isStopped" -> false;
            case "processTick" -> {
                ticked.add(entity);
                stateMachine.update();
                yield null;
            }
            case "growIntoChicken" -> {
                if (entityData.getComponent(entity, Owner.class) == null) {
                    throw new NullPointerException("owner");
                }
                grown.add(entity);
                yield null;
            }
            default -> null;
        });
        stateMachine.setOwner(chicken[0]);
        stateMachine.setInitialState(entityData.getComponent(entity, ChickenAi.class).getChickenState());
        return chicken[0];
    }

    @FunctionalInterface
    private interface Call {

        Object invoke(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method.getName(), args)));
    }
}
