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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature.JobType;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Creatures are sent to the rooms their jobs need
 */
class TaskManagerRoomJobsTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;

    private void room(int roomId, String name, int terrainId, int x1, int y1, int x2, int y2) {
        w.terrains.put((short) terrainId, WorldFixtures.terrain((short) terrainId, WorldHarness.CLAIMED, 0,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        w.addRoom(WorldFixtures.room((short) roomId, name, (short) terrainId, 100, 50, Room.TileConstruction.NORMAL,
                Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND));
        w.fill(x1, y1, x2, y2, (short) terrainId, KEEPER);
    }

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        room(2, "Lair", 20, 1, 1, 3, 3);
        room(3, "Library", 21, 5, 1, 7, 3);
        room(5, "Training Room", 22, 1, 5, 3, 7);
        room(7, "Guard Room", 23, 5, 5, 7, 7);
        w.start();
        world = w.world;
        INavigationService navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation, w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
    }

    private ICreatureController knight() {
        EntityId knight = world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 1, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);
        return world.getCreaturesController().createController(knight);
    }

    private TaskType taskOf(ICreatureController creature) {
        TaskComponent task = w.entityData.getComponent(creature.getEntityId(), TaskComponent.class);
        return task != null ? task.taskType : null;
    }

    @Test
    void guardsGoToTheGuardRoom() {
        ICreatureController creature = knight();

        assertTrue(taskManager.assignTask(creature, JobType.GUARD));

        TaskComponent task = w.entityData.getComponent(creature.getEntityId(), TaskComponent.class);
        assertEquals(TaskType.GUARD, task.taskType);
        assertTrue(task.targetLocation.x >= 5 && task.targetLocation.y >= 5, "In the guard room " + task.targetLocation);
        assertNotNull(taskManager.getTaskById(task.taskId));
    }

    @Test
    void jobsWithoutTheirRoomOrSpotsGiveNothing() {
        ICreatureController creature = knight();

        // The synthetic rooms have no furniture, so nothing to train on or research at
        assertFalse(taskManager.assignTask(creature, JobType.TRAIN));
        assertFalse(taskManager.assignTask(creature, JobType.RESEARCH));
        assertFalse(taskManager.assignTask(creature, JobType.PRAY));
        assertFalse(taskManager.assignTask(creature, JobType.MANUFACTURE));
        assertFalse(taskManager.assignTask(creature, JobType.TORTURE));
        assertFalse(taskManager.assignTask(creature, JobType.DRINK));
        assertFalse(taskManager.isTaskAvailable(creature, JobType.TRAIN));
        assertNull(taskOf(creature));
    }

    @Test
    void nobodyLeavesWithoutAPortalAndRebelsTurnOnTheirKeeper() {
        ICreatureController creature = knight();

        assertFalse(taskManager.assignTask(creature, JobType.LEAVE));
        assertTrue(taskManager.assignTask(creature, JobType.REBEL));

        assertEquals(TaskType.REBEL, taskOf(creature));
    }

    @Test
    void creaturesExploreTheLandNobodyClaimed() {
        ICreatureController creature = knight();
        // Open neutral floor to walk to
        for (int x = 1; x <= 7; x++) {
            w.tile(x, 4).setOwnerId(WorldHarness.NEUTRAL);
        }

        boolean explored = false;
        for (int i = 0; i < 40 && !explored; i++) {
            explored = taskManager.assignTask(creature, JobType.EXPLORE);
        }

        assertTrue(explored);
        assertEquals(TaskType.EXPLORE, taskOf(creature));
    }

    @Test
    void creatureWithoutALairHasNowhereToSleep() {
        ICreatureController creature = knight();

        assertFalse(taskManager.assignTask(creature, JobType.SULK));
    }
}
