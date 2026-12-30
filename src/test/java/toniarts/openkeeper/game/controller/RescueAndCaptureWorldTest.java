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

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.game.task.worker.CaptureEnemyCreatureTask;
import toniarts.openkeeper.game.task.worker.RescueCreatureTask;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;

/**
 * Workers rescue knocked out creatures of their keeper and capture the enemy ones
 */
class RescueAndCaptureWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;
    private INavigationService navigation;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        world = w.start();
        navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation, w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
    }

    private ICreatureController creature(short type, short owner, Vector2f at) {
        EntityId entity = world.getCreaturesController().spawnCreature(type, owner, 1, at, ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(entity);
        return world.getCreaturesController().createController(entity);
    }

    private void knockOut(ICreatureController creature) {
        w.entityData.setComponent(creature.getEntityId(), new Unconscious(0));
    }

    @Test
    void knockedOutWorkerWakesUpWhenRescuedAndOthersAreHauled() {
        ICreatureController victim = creature((short) 1, KEEPER, new Vector2f(5, 5));
        ICreatureController rescuer = creature((short) 1, KEEPER, new Vector2f(4, 4));
        RescueCreatureTask task = new RescueCreatureTask(taskManager, navigation, world.getMapController(), victim, KEEPER);
        assertEquals(new Point(5, 5), task.getTaskLocation());
        assertEquals(TaskType.RESCUE_CREATURE, task.getTaskType());
        assertEquals(victim.getEntityId(), task.getTaskTarget());
        assertTrue(task.isRemovable(), "Not knocked out yet");
        assertFalse(task.isValid(rescuer));

        knockOut(victim);
        assertFalse(task.isRemovable());
        assertFalse(task.isValid(rescuer), "Without a lair the creature can't be carried anywhere");
        assertTrue(task.toString().contains("(5,5)"));

        task.executeTask(rescuer, 0f);

        assertNull(w.entityData.getComponent(victim.getEntityId(), Unconscious.class), "A worker wakes up at once");
        assertEquals(new RescueCreatureTask(taskManager, navigation, world.getMapController(), victim, KEEPER), task);
        assertEquals(task.hashCode(), new RescueCreatureTask(taskManager, navigation, world.getMapController(), victim, KEEPER).hashCode());
        assertFalse(task.equals(null));
        assertFalse(task.equals("task"));
    }

    @Test
    void knockedOutFighterIsRescuedToItsLairAndHauledThere() {
        ICreatureController victim = creature(KNIGHT, KEEPER, new Vector2f(5, 5));
        ICreatureController rescuer = creature((short) 1, KEEPER, new Vector2f(4, 4));
        EntityId lair = w.entityData.createEntity();
        w.entityData.setComponent(lair, new Position(0, new Vector3f(2, 1, 2)));
        w.entityData.setComponent(victim.getEntityId(), new toniarts.openkeeper.game.component.CreatureSleep(null, 0, 0, 0));
        victim.setCreatureLair(lair);
        knockOut(victim);
        RescueCreatureTask task = new RescueCreatureTask(taskManager, navigation, world.getMapController(), victim, KEEPER);

        assertTrue(task.isValid(rescuer));

        task.executeTask(rescuer, 0f);

        assertNotNull(w.entityData.getComponent(victim.getEntityId(), HauledBy.class));
    }

    @Test
    void enemyWithoutAPrisonCanBeCapturedOnlyOnOurLand() {
        ICreatureController victim = creature(KNIGHT, RIVAL, new Vector2f(5, 5));
        ICreatureController capturer = creature((short) 1, KEEPER, new Vector2f(4, 4));
        CaptureEnemyCreatureTask task = new CaptureEnemyCreatureTask(navigation, world.getMapController(), victim, KEEPER, taskManager);
        assertEquals(TaskType.CAPTURE_ENEMY_CREATURE, task.getTaskType());
        assertEquals(victim.getEntityId(), task.getTaskTarget());
        assertTrue(task.isRemovable());
        assertFalse(task.isValid(capturer));

        knockOut(victim);

        assertFalse(task.isRemovable());
        // Without a prison there is no capacity to take prisoners
        assertFalse(task.isValid(capturer));
        assertTrue(task.toString().contains("(5,5)"));

        // On foreign land it is nobody's business
        world.getMapController().getMapData().getTile(5, 5).setOwnerId(RIVAL);
        assertFalse(task.isValid(capturer));

        task.executeTask(capturer, 0f);
        assertNull(w.entityData.getComponent(victim.getEntityId(), HauledBy.class), "Nowhere to carry the prisoner");
        assertEquals(task, new CaptureEnemyCreatureTask(navigation, world.getMapController(), victim, KEEPER, taskManager));
        assertFalse(task.equals(null));
        assertFalse(task.equals("x"));
        assertEquals(task.hashCode(), new CaptureEnemyCreatureTask(navigation, world.getMapController(), victim, KEEPER, taskManager).hashCode());
    }

    @Test
    void taskManagerOffersTheKnockedOutCreaturesToTheRightKeepers() {
        ICreatureController own = creature(KNIGHT, KEEPER, new Vector2f(5, 5));
        ICreatureController enemy = creature(KNIGHT, RIVAL, new Vector2f(6, 6));
        knockOut(own);
        knockOut(enemy);

        taskManager.processTick(0.1f);

        // The knocked out creatures give the keepers work, getting up takes the work away again
        w.entityData.removeComponent(own.getEntityId(), Unconscious.class);
        w.entityData.removeComponent(enemy.getEntityId(), Unconscious.class);
        taskManager.processTick(0.1f);
    }
}
