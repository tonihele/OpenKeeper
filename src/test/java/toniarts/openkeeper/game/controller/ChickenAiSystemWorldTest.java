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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.ChickenAi;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.controller.chicken.ChickenState;
import toniarts.openkeeper.game.logic.ChickenAiSystem;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * The chicken AI system ticks the chickens and keeps their view animation in step with their state
 */
class ChickenAiSystemWorldTest {

    private WorldHarness w;
    private ObjectsController objects;
    private ChickenAiSystem system;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        GameObject egg = GameObjectFixtures.gameObject((short) ObjectsController.OBJECT_EGG_ID,
                GameObjectFixtures.animation(8, 4), GameObjectFixtures.animation(4, 4));
        GameObject chicken = GameObjectFixtures.gameObject((short) ObjectsController.OBJECT_CHICKEN_ID,
                GameObjectFixtures.animation(1, 1), GameObjectFixtures.animation(4, 4));
        w.objects.put((int) ObjectsController.OBJECT_EGG_ID, egg);
        w.objects.put((int) ObjectsController.OBJECT_CHICKEN_ID, chicken);
        objects = (ObjectsController) w.start().getObjectsController();
        system = new ChickenAiSystem(w.entityData, objects);
    }

    private ChickenState state(EntityId entity) {
        return w.entityData.getComponent(entity, ChickenAi.class).getChickenState();
    }

    private ObjectViewState.GameObjectAnimState anim(EntityId entity) {
        return w.entityData.getComponent(entity, ObjectViewState.class).animState;
    }

    @Test
    void chickenIsDrivenThroughItsStatesAndTheViewFollows() {
        EntityId entity = objects.spawnChicken(KEEPER, new Vector3f(4, 1, 4));

        system.processTick(0.1f);
        assertEquals(ChickenState.HATCHING_START, state(entity));
        system.processTick(0.1f);
        assertEquals(ObjectViewState.GameObjectAnimState.MESH_RESOURCE, anim(entity));

        w.time[0] = 2.0;
        system.processTick(0.1f);
        assertEquals(ChickenState.HATCHING_END, state(entity));
        system.processTick(0.1f);
        assertEquals(ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_1, anim(entity));

        w.time[0] = 3.0;
        system.processTick(0.1f);
        system.processTick(0.1f);
        assertEquals(ObjectsController.OBJECT_CHICKEN_ID, w.entityData.getComponent(entity, ObjectComponent.class).objectId);
        assertEquals(ChickenState.PECKING, state(entity));
    }

    @Test
    void removedChickensAreLetGo() {
        EntityId entity = objects.spawnChicken(KEEPER, new Vector3f(4, 1, 4));
        system.processTick(0.1f);
        var controller = objects.createChickenController(entity);
        assertEquals(ChickenState.HATCHING_START, controller.getStateMachine().getCurrentState());

        w.entityData.removeEntity(entity);
        system.processTick(0.1f);

        assertNull(controller.getStateMachine().getCurrentState());
        system.start();
        system.stop();
    }
}
