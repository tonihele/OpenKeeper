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

import com.badlogic.gdx.ai.pfa.GraphPath;
import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.game.task.TaskType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * The real task manager over the synthetic level
 */
class TaskManagerWorldTest {

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;
    private boolean reachable = true;

    @BeforeEach
    void setUp() {
        init(false);
    }

    private void init(boolean treasury) {
        w = new WorldHarness();
        if (treasury) {
            w.fill(1, 1, 2, 1, WorldHarness.TREASURY_TERRAIN, KEEPER);
        }
        w.start();
        world = w.world;
        INavigationService navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> reachable;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation, w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
    }

    @Test
    void taggedTilesBecomeDiggingWorkForTheIdleWorkers() {
        world.getMapController().selectTiles(new Vector2f(0, 4), new Vector2f(0, 4), true, KEEPER);
        EntityId imp = world.getCreaturesController().spawnCreature((short) 1, KEEPER, 1, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);
        ICreatureController worker = world.getCreaturesController().createController(imp);
        List<Boolean> results = new ArrayList<>();

        taskManager.addToUnemployedWorkerQueue(worker, results::add);
        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(true), results);
        TaskComponent task = w.entityData.getComponent(imp, TaskComponent.class);
        assertNotNull(task);
        assertEquals(TaskType.DIG_TILE, task.taskType);
        assertEquals(new toniarts.openkeeper.utils.Point(0, 4), task.targetLocation);
        assertNotNull(taskManager.getTaskById(task.taskId));
    }

    private ICreatureController imp() {
        EntityId imp = world.getCreaturesController().spawnCreature((short) 1, KEEPER, 1, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);
        return world.getCreaturesController().createController(imp);
    }

    private TaskComponent assign(ICreatureController worker) {
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(worker, results::add);
        taskManager.processUnemployedWorkerQueue();
        assertEquals(1, results.size());
        return results.get(0) ? w.entityData.getComponent(worker.getEntityId(), TaskComponent.class) : null;
    }

    @Test
    void untaggedWallNextToOurLandIsClaimedByWorkers() {
        TaskComponent task = assign(imp());

        assertNotNull(task);
        assertEquals(TaskType.CLAIM_WALL, task.taskType);
    }

    @Test
    void workersGetNoWorkWhenNothingIsReachable() {
        ICreatureController worker = imp();
        reachable = false;
        List<Boolean> results = new ArrayList<>();

        taskManager.addToUnemployedWorkerQueue(worker, results::add);
        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(false), results);
        assertNull(w.entityData.getComponent(worker.getEntityId(), TaskComponent.class));
        // The queue is empty now, nothing happens
        taskManager.processUnemployedWorkerQueue();
        assertEquals(1, results.size());
    }

    @Test
    void tickTracksTheTasksOfCreaturesAndLetsGoWhenTheyEnd() {
        ICreatureController worker = imp();
        TaskComponent task = assign(worker);
        assertNotNull(task);

        taskManager.processTick(0.1f);
        assertNotNull(taskManager.getTaskById(task.taskId));

        w.entityData.removeComponent(worker.getEntityId(), TaskComponent.class);
        taskManager.processTick(0.1f);
        taskManager.processTick(0.1f);
        taskManager.start();
        taskManager.stop();
    }

    @Test
    void taskCanBeAddedOnlyOnceForAKeeper() {
        toniarts.openkeeper.game.task.Task task = new toniarts.openkeeper.game.task.worker.ClaimTileTask(
                WorldHarness.proxy(INavigationService.class, (m, a) -> WorldHarness.NOTHING), world.getMapController(),
                new toniarts.openkeeper.utils.Point(4, 4), KEEPER);

        taskManager.addTask(KEEPER, task);
        taskManager.addTask(KEEPER, task);

        assertEquals(task, taskManager.getTaskById(task.getId()));
    }

    @Test
    void goldIsCarriedToATreasuryWithRoomLeft() {
        init(true);
        ICreatureController worker = imp();

        assertTrue(taskManager.assignGoldToTreasuryTask(worker));

        TaskComponent task = w.entityData.getComponent(worker.getEntityId(), TaskComponent.class);
        assertNotNull(task);
        assertEquals(TaskType.CARRY_GOLD_TO_TREASURY, task.taskType);
        assertTrue(toniarts.openkeeper.game.task.worker.CarryGoldToTreasuryTask.class.isInstance(taskManager.getTaskById(task.taskId)));
    }

    @Test
    void noGoldTaskWithoutATreasuryOrWhenItIsFull() {
        ICreatureController worker = imp();
        assertFalse(taskManager.assignGoldToTreasuryTask(worker), "No treasury at all");

        init(true);
        w.playerControllers.get(KEEPER).getGoldControl().setGoldMax(100);
        w.keepers.get(KEEPER).setGold(100);

        assertFalse(taskManager.assignGoldToTreasuryTask(worker), "The player has no room for gold");
    }

    @Test
    void sleepingNeedsALairAndUnknownJobsGiveNothing() {
        ICreatureController worker = imp();

        assertFalse(taskManager.assignTask(worker, toniarts.openkeeper.tools.convert.map.Creature.JobType.SULK));
        assertFalse(taskManager.assignTask(worker, toniarts.openkeeper.tools.convert.map.Creature.JobType.TRAIN));
        assertFalse(taskManager.assignTask(worker, toniarts.openkeeper.tools.convert.map.Creature.JobType.PRAY));
        assertFalse(taskManager.isTaskAvailable(worker, toniarts.openkeeper.tools.convert.map.Creature.JobType.RESEARCH));
    }

    @Test
    void workerCarriesItsGoldToTheTreasuryAndIsDoneAfterwards() {
        init(true);
        ICreatureController worker = imp();
        w.entityData.setComponent(worker.getEntityId(), new toniarts.openkeeper.game.component.Gold(300, 1000));
        assertTrue(taskManager.assignGoldToTreasuryTask(worker));
        TaskComponent component = w.entityData.getComponent(worker.getEntityId(), TaskComponent.class);
        toniarts.openkeeper.game.task.Task task = taskManager.getTaskById(component.taskId);
        assertTrue(task.isValid(worker));

        task.executeTask(worker, 0f);

        assertEquals(0, w.entityData.getComponent(worker.getEntityId(), toniarts.openkeeper.game.component.Gold.class).gold);
        assertEquals(300, w.keepers.get(KEEPER).getGold());
        assertFalse(task.isValid(worker), "A one timer");
    }

    @Test
    void looseGoldOnOurLandIsFetchedByAWorker() {
        // No wall is worth claiming, the only work is the gold
        w = new WorldHarness();
        w.terrains.put(WorldHarness.ROCK, toniarts.openkeeper.tools.convert.map.WorldFixtures.terrain(WorldHarness.ROCK, WorldHarness.ROCK, 1000,
                toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.SOLID, toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.TAGGABLE));
        world = w.start();
        EntityId gold = world.getObjectsController().addLooseGold(5, 5, 250, 500);
        w.positioned.add(gold);
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation(), w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
        ICreatureController worker = imp();

        TaskComponent task = assign(worker);

        assertNotNull(task);
        assertEquals(TaskType.FETCH_OBJECT, task.taskType);
        assertEquals(new toniarts.openkeeper.utils.Point(5, 5), task.targetLocation);
        int carried = w.entityData.getComponent(worker.getEntityId(), toniarts.openkeeper.game.component.Gold.class).gold;

        taskManager.getTaskById(task.taskId).executeTask(worker, 0f);

        assertEquals(carried + 250, w.entityData.getComponent(worker.getEntityId(), toniarts.openkeeper.game.component.Gold.class).gold);
    }

    private INavigationService navigation() {
        return WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> reachable;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
    }
}
