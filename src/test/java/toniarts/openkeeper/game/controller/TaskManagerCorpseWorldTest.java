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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Workers collect the bodies of the dead to the graveyard
 */
class TaskManagerCorpseWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT).getFlags().add(Creature.CreatureFlag.GENERATE_DEAD_BODY);
        w.terrains.put((short) 22, WorldFixtures.terrain((short) 22, WorldHarness.CLAIMED, 0,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        w.addRoom(WorldFixtures.room((short) 6, "Graveyard", (short) 22, 100, 50, Room.TileConstruction.NORMAL,
                Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND));
        w.fill(5, 5, 7, 7, (short) 22, KEEPER);
        world = w.start();
        INavigationService navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation, w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
    }

    private ICreatureController spawn(short type, Vector2f at) {
        EntityId entity = world.getCreaturesController().spawnCreature(type, KEEPER, 1, at, ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(entity);
        return world.getCreaturesController().createController(entity);
    }

    @Test
    void aBodyOnOurLandIsFetchedToTheGraveyard() {
        ICreatureController dead = spawn(KNIGHT, new Vector2f(2, 2));
        ICreatureController worker = spawn((short) 1, new Vector2f(4, 4));
        w.entityData.setComponent(dead.getEntityId(), new Death(0));
        taskManager.processTick(0.1f);

        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(worker, results::add);
        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(true), results);
        TaskComponent task = w.entityData.getComponent(worker.getEntityId(), TaskComponent.class);
        assertNotNull(task);
        assertEquals(TaskType.FETCH_CORPSE, task.taskType);
    }

    @Test
    void creaturesWithoutBodiesLeaveNothingToFetch() {
        ICreatureController dead = spawn((short) 1, new Vector2f(2, 2));
        ICreatureController worker = spawn((short) 1, new Vector2f(4, 4));
        w.entityData.setComponent(dead.getEntityId(), new Death(0));
        taskManager.processTick(0.1f);

        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(worker, results::add);
        taskManager.processUnemployedWorkerQueue();

        TaskComponent task = w.entityData.getComponent(worker.getEntityId(), TaskComponent.class);
        assertTrue(task == null || task.taskType != TaskType.FETCH_CORPSE);
    }
}
