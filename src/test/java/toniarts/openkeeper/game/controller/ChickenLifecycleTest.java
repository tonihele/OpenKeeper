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
import toniarts.openkeeper.game.component.Decay;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.chicken.ChickenState;
import toniarts.openkeeper.game.controller.chicken.IChickenController;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * A chicken hatches from the egg and wanders about
 */
class ChickenLifecycleTest {

    private WorldHarness w;
    private ObjectsController objects;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        // The egg hatches for 2 seconds and breaks for 1, the chicken pecks for 1 second
        GameObject egg = GameObjectFixtures.gameObject((short) ObjectsController.OBJECT_EGG_ID,
                GameObjectFixtures.animation(8, 4), GameObjectFixtures.animation(4, 4));
        GameObject chicken = GameObjectFixtures.gameObject((short) ObjectsController.OBJECT_CHICKEN_ID,
                GameObjectFixtures.animation(1, 1), GameObjectFixtures.animation(4, 4));
        w.objects.put((int) ObjectsController.OBJECT_EGG_ID, egg);
        w.objects.put((int) ObjectsController.OBJECT_CHICKEN_ID, chicken);
        objects = (ObjectsController) w.start().getObjectsController();
    }

    private ObjectComponent object(EntityId id) {
        return w.entityData.getComponent(id, ObjectComponent.class);
    }

    @Test
    void spawnedChickenStartsAsAnEggOfItsOwner() {
        EntityId egg = objects.spawnChicken(KEEPER, new Vector3f(4, 1, 4));

        assertEquals(ObjectsController.OBJECT_EGG_ID, object(egg).objectId);
        assertEquals(KEEPER, w.entityData.getComponent(egg, Owner.class).ownerId);
        assertEquals(ChickenState.HATCHING_START, w.entityData.getComponent(egg, ChickenAi.class).getChickenState());
        assertNull(w.entityData.getComponent(egg, Decay.class));
    }

    @Test
    void freerangeChickensDieAfterAWhile() {
        EntityId egg = objects.spawnFreerangeChicken(KEEPER, new Vector3f(4, 1, 4), 10.0);

        Decay decay = w.entityData.getComponent(egg, Decay.class);
        assertEquals(10.0, decay.startTime);
        assertEquals(ObjectsController.OBJECT_TIME_TO_LIVE, decay.duration);
    }

    @Test
    void eggHatchesIntoAChickenThatWanders() {
        EntityId entity = objects.spawnChicken(KEEPER, new Vector3f(4, 1, 4));
        IChickenController controller = objects.createChickenController(entity);
        assertSame(controller, objects.createChickenController(entity));

        controller.processTick(0.1f);
        assertEquals(ChickenState.HATCHING_START, controller.getStateMachine().getCurrentState());
        assertTrue(controller.isStopped());
        assertFalse(controller.isTimeToReEvaluate());

        w.time[0] = 1.9;
        controller.processTick(0.1f);
        assertEquals(ChickenState.HATCHING_START, controller.getStateMachine().getCurrentState());

        w.time[0] = 2.0;
        controller.processTick(0.1f);
        assertEquals(ChickenState.HATCHING_END, controller.getStateMachine().getCurrentState());
        assertEquals(ChickenState.HATCHING_END, w.entityData.getComponent(entity, ChickenAi.class).getChickenState());

        w.time[0] = 3.0;
        controller.processTick(0.1f);
        assertEquals(ChickenState.WANDERING, controller.getStateMachine().getCurrentState());
        assertEquals(ObjectsController.OBJECT_CHICKEN_ID, object(entity).objectId, "The egg grew into a chicken");

        // Nowhere to go and standing still, it starts pecking and wanders again after the pecking time
        controller.processTick(0.1f);
        assertEquals(ChickenState.PECKING, controller.getStateMachine().getCurrentState());
        w.time[0] = 4.9;
        controller.processTick(0.1f);
        assertEquals(ChickenState.PECKING, controller.getStateMachine().getCurrentState());
        w.time[0] = 5.1;
        controller.processTick(0.1f);
        assertEquals(ChickenState.WANDERING, controller.getStateMachine().getCurrentState());
    }

    @Test
    void standingStillLongEnoughMeansTimeToReEvaluate() {
        EntityId entity = objects.spawnChicken(KEEPER, new Vector3f(4, 1, 4));
        IChickenController controller = objects.createChickenController(entity);

        for (int i = 0; i < 6; i++) {
            controller.processTick(1f);
        }
        assertTrue(controller.isTimeToReEvaluate());

        controller.resetReEvaluationTimer();
        assertFalse(controller.isTimeToReEvaluate());
        controller.start();
        controller.stop();
        assertTrue(controller.canMoveDiagonally());
    }

    @Test
    void onlyChickensGetChickenControllers() {
        EntityId notAChicken = w.entityData.createEntity();

        assertThrows(RuntimeException.class, () -> objects.createChickenController(notAChicken));
        assertNotNull(objects.spawnChicken(KEEPER, new Vector3f(4, 1, 4)));
    }
}
