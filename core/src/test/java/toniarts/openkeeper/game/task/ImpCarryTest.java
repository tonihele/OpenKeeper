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

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Placeable;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.ObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.worker.FetchObjectTask;
import toniarts.openkeeper.game.task.worker.RescueCreatureTask;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An Imp picks a thing or a creature up last, once it knows where to bring it
 * and has that job (DKII.EXE 0x46E480, 0x46E610)
 */
class ImpCarryTest {

    private static final short KEEPER = 3;
    private static final Point LIBRARY = new Point(4, 1);
    private static final Point OTHER_LIBRARY = new Point(1, 4);

    private final EntityData entityData = new DefaultEntityData();
    private final Set<Point> unreachable = new HashSet<>();
    private final List<Point> takenSpots = new ArrayList<>();
    private final List<IRoomController> rooms = new ArrayList<>(List.of(room(LIBRARY)));
    private final Map<EntityId, ICreatureController> creatures = new HashMap<>();
    private final EntityId special = entityData.createEntity();
    private final IMapController map = map();
    private final TaskManager taskManager = taskManager();
    private final ICreatureController imp = creature(new Point(1, 1));
    private final FetchObjectTask fetch;

    ImpCarryTest() {
        entityData.setComponents(special, new ObjectComponent((short) 117, ObjectType.SPECIAL), new Placeable(),
                new Position(0, new Vector3f(1, 1, 1)));
        fetch = new FetchObjectTask(taskManager, navigation(), map, objectController(special), KEEPER);
    }

    @Test
    void specialIsLeftWhenNoLibraryCanBeReached() {
        unreachable.add(LIBRARY);
        assertFalse(fetch.canAssign(imp));

        // The way is cut off while the Imp walks to the Special
        fetch.assign(imp, true);
        fetch.executeTask(imp, 0);

        assertNull(entityData.getComponent(special, HauledBy.class));
        assertNull(imp.getAssignedTask());
    }

    @Test
    void researcherDoesNotTakeThePlaceOfASpecial() {
        assertTrue(taskManager.assignClosestRoomTask(creature(LIBRARY), ObjectType.RESEARCHER, null));

        assertTrue(fetch.canAssign(imp));
        fetch.assign(imp, true);
        fetch.executeTask(imp, 0);

        assertNotNull(entityData.getComponent(special, HauledBy.class));
        assertEquals(TaskType.CARRY_OBJECT_TO_STORAGE, imp.getAssignedTask().getTaskType());
    }

    @Test
    void anotherImpsSpotIsTaken() {
        assertTrue(taskManager.assignClosestRoomTask(creature(LIBRARY), ObjectType.SPECIAL, special));

        assertFalse(fetch.canAssign(imp));
    }

    @Test
    void bothOfTwoEquallyNearLibrariesAreConsidered() {
        rooms.add(room(OTHER_LIBRARY));
        unreachable.add(LIBRARY);
        assertTrue(taskManager.assignClosestRoomTask(imp, ObjectType.SPECIAL, special));

        unreachable.clear();
        unreachable.add(OTHER_LIBRARY);
        assertTrue(taskManager.assignClosestRoomTask(imp, ObjectType.SPECIAL, special));
    }

    @Test
    void specialStaysInTheHandsOfAnImpSentToAnotherLibrary() {
        fetch.assign(imp, true);
        fetch.executeTask(imp, 0);
        taskManager.processTick(0.25f);

        // On arrival the spot is taken (DKII.EXE 0x466CB0)
        rooms.add(room(OTHER_LIBRARY));
        takenSpots.add(LIBRARY);
        imp.getAssignedTask().executeTask(imp, 0);
        assertEquals(OTHER_LIBRARY, imp.getAssignedTask().getTaskLocation());
        taskManager.processTick(0.25f);

        assertNotNull(entityData.getComponent(special, HauledBy.class));
    }

    @Test
    void creatureIsRescuedToTheSameLairAgain() {
        ICreatureController goblin = creature(new Point(1, 1));
        for (int i = 0; i < 2; i++) {
            RescueCreatureTask rescue = new RescueCreatureTask(taskManager, navigation(), map, goblin, KEEPER);
            rescue.assign(imp, true);
            rescue.executeTask(imp, 0);

            // Unknown to the task manager, the Imp would forget the creature and drag it along on its other work
            assertNotNull(imp.getAssignedTask());
            assertEquals(TaskType.CARRY_CREATURE_TO_LAIR, imp.getAssignedTask().getTaskType());
            imp.unassingCurrentTask();
        }
    }

    private TaskManager taskManager() {
        Keeper keeper = new Keeper(false, KEEPER);
        IPlayerController player = stub(IPlayerController.class, (name, args) -> "getKeeper".equals(name) ? keeper : null);
        ICreaturesController creaturesController = stub(ICreaturesController.class, (name, args) -> creatures.get((EntityId) args[0]));
        IObjectsController objectsController = stub(IObjectsController.class, (name, args) -> objectController((EntityId) args[0]));
        return new TaskManager(entityData, stub(IGameWorldController.class, (name, args) -> null), map, objectsController, creaturesController,
                navigation(), List.of(player), null, null, Map.of());
    }

    private ObjectController objectController(EntityId entityId) {
        return new ObjectController(entityId, entityData, new GameObject(), null, map, null, 4);
    }

    private IMapController map() {
        IMapTileController tile = stub(IMapTileController.class, (name, args) -> "getOwnerId".equals(name) ? KEEPER : null);
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (name, args) -> switch (name) {
            case "getWidth", "getHeight" -> 0;
            case "getTile" -> tile;
            default -> null;
        });
        return stub(IMapController.class, (name, args) -> switch (name) {
            case "getMapData" -> mapData;
            case "getRoomsByFunction" -> rooms;
            case "isWater" -> false;
            default -> null;
        });
    }

    private INavigationService navigation() {
        return stub(INavigationService.class, (name, args) -> switch (name) {
            case "isAccessible" -> true;
            case "isReachable" -> !unreachable.contains((Point) args[1]);
            case "findPath" -> new DefaultGraphPath<>();
            default -> null;
        });
    }

    /**
     * A Library with one bookcase
     */
    private IRoomController room(Point bookcase) {
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room((short) 7, 0));
        roomInstance.addCoordinate(bookcase);
        IRoomObjectControl<?> storage = stub(IRoomObjectControl.class, (name, args) -> switch (name) {
            case "getAvailableCoordinates" -> takenSpots.contains(bookcase) ? List.of() : List.of(bookcase);
            case "getMaxCapacity" -> 1;
            case "getCurrentCapacity" -> 0;
            case "isFullCapacity", "contains" -> false;
            default -> null;
        });
        return stub(IRoomController.class, (name, args) -> switch (name) {
            case "getRoomInstance" -> roomInstance;
            case "getObjectControl" -> storage;
            case "getOwnerId" -> KEEPER;
            case "isTileAccessible" -> true;
            case "isDestroyed", "isRemoved" -> false;
            default -> null;
        });
    }

    /**
     * A creature that takes and lets go of its tasks like the real one
     */
    private ICreatureController creature(Point location) {
        EntityId entityId = entityData.createEntity();
        entityData.setComponent(entityId, new CreatureComponent());
        ICreatureController[] creature = new ICreatureController[1];
        creature[0] = stub(ICreatureController.class, (name, args) -> switch (name) {
            case "getEntityId" -> entityId;
            case "getOwnerId" -> KEEPER;
            case "getCreatureCoordinates", "getLairLocation" -> location;
            case "getPosition" -> new Vector3f(location.x, 0, location.y);
            case "hasLair" -> true;
            case "isWorker" -> false;
            case "getAssignedTask" -> {
                TaskComponent task = entityData.getComponent(entityId, TaskComponent.class);
                yield task != null ? taskManager.getTaskById(task.taskId) : null;
            }
            case "setAssignedTask" -> {
                creature[0].unassingCurrentTask();
                Task task = (Task) args[0];
                entityData.setComponent(entityId, new TaskComponent(task.getId(), null, task.getTaskLocation(), task.getTaskType(), 0, false));
                yield null;
            }
            case "unassingCurrentTask" -> {
                if (creature[0].getAssignedTask() != null) {
                    creature[0].getAssignedTask().unassign(creature[0]);
                }
                entityData.removeComponent(entityId, TaskComponent.class);
                yield null;
            }
            default -> null;
        });
        creatures.put(entityId, creature[0]);
        return creature[0];
    }

    private interface Answer {

        Object answer(String methodName, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> switch (method.getName()) {
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> type.getSimpleName() + " stub";
            default -> answer.answer(method.getName(), args);
        });
    }

}
