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
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.ROCK;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * A trap blueprint gets its crate fetched and delivered by workers, and the trap stands afterwards
 */
class TrapDeliveryWorldTest {

    private static final short TRAP_ID = 5;
    private static final short CRATE_OBJECT = 60;
    private static final Point TRAP_TILE = new Point(4, 4);

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addObject(CRATE_OBJECT, GameObject.ObjectFlag.OBJECT_TYPE_CRATE, GameObject.ObjectFlag.PLACEABLE,
                GameObject.ObjectFlag.CAN_BE_PICKED_UP);
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.fill(1, 3, 1, 3, WorldHarness.WORKSHOP_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 1000));
        w.traps.put((int) TRAP_ID, WorldFixtures.trap(TRAP_ID, 200));
        world = w.start();
        w.playerControllers.get(KEEPER).getTrapControl().setTypeAvailable(w.traps.get((int) TRAP_ID), true, true);
        INavigationService navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation, w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
    }

    private EntityId blueprint() {
        EntitySet set = w.entityData.getEntities(TrapComponent.class);
        try {
            return set.getEntityIds().iterator().next();
        } finally {
            set.release();
        }
    }

    private ICreatureController imp() {
        EntityId imp = world.getCreaturesController().spawnCreature((short) 1, KEEPER, 1, new Vector2f(4, 5),
                ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(imp);
        return world.getCreaturesController().createController(imp);
    }

    private TaskComponent giveWork(ICreatureController worker) {
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(worker, results::add);
        taskManager.processUnemployedWorkerQueue();
        return results.get(0) ? w.entityData.getComponent(worker.getEntityId(), TaskComponent.class) : null;
    }

    @Test
    void crateIsFetchedAndDeliveredToTheBlueprintWhichTurnsIntoADoor() {
        world.placeTrap(TRAP_ID, TRAP_TILE, KEEPER);
        EntityId blueprint = blueprint();
        w.positioned.add(blueprint);
        assertTrue(w.entityData.getComponent(blueprint, TrapViewState.class).blueprint);
        EntityId crate = world.getObjectsController().addRoomCrate(CRATE_OBJECT, KEEPER, 6, 6, ResearchableType.TRAP, TRAP_ID);

        // The scan finds the blueprint and the crate for it and makes the fetch work
        taskManager.processTick(0.1f);
        TaskComponent fetch = null;
        ICreatureController fetcher = null;
        for (int i = 0; i < 10 && fetch == null; i++) {
            ICreatureController candidate = imp();
            TaskComponent task = giveWork(candidate);
            if (task != null && task.taskType == TaskType.FETCH_TRAP_CRATE) {
                fetch = task;
                fetcher = candidate;
            }
        }
        assertNotNull(fetch, "A worker takes the crate fetching");
        Task fetchTask = taskManager.getTaskById(fetch.taskId);
        assertTrue(fetchTask.isValid(fetcher));
        assertEquals(crate, fetchTask.getTaskTarget());
        assertEquals(new Point(6, 6), fetchTask.getTaskLocation());
        assertTrue(fetchTask.toString().contains("(4,4)"));

        fetchTask.executeTask(fetcher, 0f);

        assertNotNull(w.entityData.getComponent(crate, HauledBy.class));
        assertFalse(fetchTask.isValid(fetcher), "Somebody carries the crate");
        TaskComponent deliver = w.entityData.getComponent(fetcher.getEntityId(), TaskComponent.class);
        assertEquals(TaskType.DELIVER_TRAP_CRATE, deliver.taskType);

        taskManager.getTaskById(deliver.taskId).executeTask(fetcher, 0f);

        assertFalse(w.entityData.getComponent(blueprint, TrapViewState.class).blueprint, "The trap is armed");
        assertTrue(fetchTask.isRemovable());
    }
}
