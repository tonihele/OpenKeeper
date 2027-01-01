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
package toniarts.openkeeper.game.task;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.TrainingRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.task.worker.ClaimTileTask;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The creatures of a loaded game get the work back they had when it was saved
 */
class TaskManagerRestoreTest {

    private static final short KEEPER = 3;
    private static final Point TILE = new Point(1, 1);

    private final EntityData entityData = new DefaultEntityData();
    private final Map<MiscType, MiscVariable> gameSettings = Map.of(
            MiscType.TRAINING_ROOM_MAX_EXPERIENCE_LEVEL, CreatureSleepFixtures.variable(MiscType.TRAINING_ROOM_MAX_EXPERIENCE_LEVEL, 10),
            MiscType.MODIFY_PLAYER_GOLD_WHILE_TRAINING_PER_SECOND, CreatureSleepFixtures.variable(MiscType.MODIFY_PLAYER_GOLD_WHILE_TRAINING_PER_SECOND, -1));
    private final TrainingRoomController room = trainingRoom();
    private final TaskManager taskManager = taskManager();

    @Test
    void traineeGoesOnTrainingAndIsInTheRoom() {
        EntityId trainee = creature();

        taskManager.restoreTasks(Map.of(trainee, new TaskComponent(77, null, TILE, TaskType.TRAIN, 12, true)));

        TaskComponent task = entityData.getComponent(trainee, TaskComponent.class);
        assertEquals(TaskType.TRAIN, task.taskType);
        assertTrue(task.taskStarted);
        assertEquals(0, task.taskDuration, "What the task counts starts over, so does its timer");
        assertEquals(TILE, taskManager.getTaskById(task.taskId).getTaskLocation());
        assertEquals(ObjectType.TRAINEE, entityData.getComponent(trainee, Stored.class).objectType);
        assertEquals(1, room.getUsedCapacity(ObjectType.TRAINEE));
    }

    @Test
    void workerGetsTheTaskOfTheQueueBack() {
        EntityId worker = creature();
        Task otherTile = new ClaimTileTask(null, null, new Point(3, 1), KEEPER);
        Task claim = new ClaimTileTask(null, null, new Point(2, 1), KEEPER);
        taskManager.addTask(KEEPER, otherTile);
        taskManager.addTask(KEEPER, claim);

        taskManager.restoreTasks(Map.of(worker, new TaskComponent(77, null, new Point(2, 1), TaskType.CLAIM_TILE, 0, false)));

        assertSame(claim, taskManager.getTaskById(entityData.getComponent(worker, TaskComponent.class).taskId));
        assertEquals(1, claim.getAssigneeCount());
    }

    @Test
    void creatureWhoseTaskIsNoMoreChoosesAnew() {
        EntityId worker = creature();
        EntityId trainee = creature();

        taskManager.restoreTasks(Map.of(worker, new TaskComponent(77, null, new Point(2, 1), TaskType.CLAIM_TILE, 0, true),
                trainee, new TaskComponent(78, null, new Point(9, 9), TaskType.TRAIN, 0, true)));

        assertNull(entityData.getComponent(worker, TaskComponent.class));
        assertNull(entityData.getComponent(trainee, TaskComponent.class));
    }

    private EntityId creature() {
        EntityId creature = entityData.createEntity();
        entityData.setComponent(creature, new CreatureComponent());
        return creature;
    }

    private ICreatureController controller(EntityId entityId) {
        return proxy(ICreatureController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getEntityId" ->
                entityId;
            case "getOwnerId" ->
                KEEPER;
            case "setAssignedTask" -> {
                Task task = (Task) args[0];
                entityData.setComponent(entityId, new TaskComponent(task.getId(), null, task.getTaskLocation(), task.getTaskType(), 0, false));
                yield null;
            }
            case "hashCode" ->
                System.identityHashCode(proxy);
            case "equals" ->
                proxy == args[0];
            default ->
                null;
        });
    }

    private TrainingRoomController trainingRoom() {
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.roomWithObjects((short) 7, (short) 14, (short) 0, (short) 0, (short) 0, (short) 0, (short) 0));
        roomInstance.setOwnerId(KEEPER);
        roomInstance.addCoordinate(TILE);
        TrainingRoomController trainingRoom = new TrainingRoomController(entityData.createEntity(), entityData, null, roomInstance,
                proxy(IObjectsController.class, (proxy, method, args) -> method.getName().equals("loadObject") ? entityData.createEntity() : null), null);
        trainingRoom.construct();
        return trainingRoom;
    }

    private TaskManager taskManager() {
        IMapDataInformation<?> mapData = proxy(IMapDataInformation.class, (proxy, method, args) -> switch (method.getName()) {
            case "getWidth", "getHeight" ->
                0;
            default ->
                null;
        });
        IMapController mapController = proxy(IMapController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" ->
                mapData;
            case "getRoomControllerByCoordinates" ->
                TILE.equals(args[0]) ? room : null;
            default ->
                null;
        });
        ICreaturesController creaturesController = proxy(ICreaturesController.class,
                (proxy, method, args) -> method.getName().equals("createController") ? controller((EntityId) args[0]) : null);
        Keeper keeper = new Keeper(false, KEEPER);
        IPlayerController playerController = proxy(IPlayerController.class, (proxy, method, args) -> method.getName().equals("getKeeper") ? keeper : null);
        IKwdFile level = proxy(IKwdFile.class, (proxy, method, args) -> null);
        return new TaskManager(entityData, proxy(IGameWorldController.class, (proxy, method, args) -> null), mapController, null, creaturesController,
                null, List.of(playerController), proxy(ILevelInfo.class, (proxy, method, args) -> level), null, gameSettings);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

}
