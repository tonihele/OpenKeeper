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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Rooms with furniture in them give their creatures something to do
 */
class TaskManagerFurnishedRoomsTest {

    private static final short KNIGHT = 22;
    private static final int DUMMY = 30;
    private static final int DEVICE = 31;
    private static final int TABLE = 87;

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;

    private void room(int roomId, String name, int terrainId, int x1, int y1, int x2, int y2, int... objects) {
        w.terrains.put((short) terrainId, WorldFixtures.terrain((short) terrainId, WorldHarness.CLAIMED, 0,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        w.addRoom(WorldFixtures.roomObjects(WorldFixtures.room((short) roomId, name, (short) terrainId, 100, 50, Room.TileConstruction.NORMAL,
                Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.SPECIAL_TILES), objects));
        w.fill(x1, y1, x2, y2, (short) terrainId, KEEPER);
    }

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        w.settings.put(toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.TRAINING_ROOM_MAX_EXPERIENCE_LEVEL,
                toniarts.openkeeper.tools.convert.map.VariableFixtures.miscVariable(
                        toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.TRAINING_ROOM_MAX_EXPERIENCE_LEVEL, 10));
        w.addObject(DUMMY);
        w.addObject(DEVICE);
        w.addObject(TABLE);
        w.addObject(95);
        room(5, "Training Room", 22, 1, 1, 3, 3, DUMMY);
        room(8, "Torture Chamber", 23, 5, 1, 7, 3, DEVICE);
        room(9, "Casino", 24, 1, 5, 5, 7, TABLE);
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

    @Test
    void traineesGoToATrainingDummy() {
        ICreatureController creature = knight();
        assertEquals(1, world.getMapController().getRoomControllerByCoordinates(new toniarts.openkeeper.utils.Point(2, 2)).getFloorFurnitureCount());

        assertTrue(taskManager.isTaskAvailable(creature, JobType.TRAIN));
        assertTrue(taskManager.assignTask(creature, JobType.TRAIN));

        TaskComponent task = w.entityData.getComponent(creature.getEntityId(), TaskComponent.class);
        assertNotNull(task);
        assertEquals(TaskType.TRAIN, task.taskType);
    }

    @Test
    void torturersGetOnAFreeDevice() {
        ICreatureController creature = knight();

        assertTrue(taskManager.assignTask(creature, JobType.TORTURE));

        TaskComponent task = w.entityData.getComponent(creature.getEntityId(), TaskComponent.class);
        assertEquals(TaskType.TORTURE, task.taskType);
        assertTrue(task.targetLocation.x >= 5 && task.targetLocation.y <= 3, "In the torture chamber " + task.targetLocation);
    }

    @Test
    void torturersWhipTheVictimOnADevice() {
        ICreatureController creature = knight();
        ICreatureController victim = knight();
        var chamber = world.getMapController().getRoomControllerByCoordinates(new toniarts.openkeeper.utils.Point(6, 2));
        var control = chamber.getObjectControl(toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType.TORTUREE);
        assertNotNull(control.addItem(victim.getEntityId(), new toniarts.openkeeper.utils.Point(6, 2)));

        assertTrue(taskManager.assignTask(creature, JobType.TORTURE));

        TaskComponent task = w.entityData.getComponent(creature.getEntityId(), TaskComponent.class);
        assertEquals(TaskType.TORTURE, task.taskType);
        assertEquals(6, (int) task.targetLocation.x);
        assertEquals(2, (int) task.targetLocation.y);
    }

    @Test
    void gamblersNeedGoldToSpendAtTheCasino() {
        ICreatureController creature = knight();
        assertFalse(taskManager.assignTask(creature, JobType.DRINK));

        creature.addGold(500);
        assertTrue(taskManager.assignTask(creature, JobType.DRINK));

        TaskComponent task = w.entityData.getComponent(creature.getEntityId(), TaskComponent.class);
        assertEquals(TaskType.GAMBLE, task.taskType);
    }
}
