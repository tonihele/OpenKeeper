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

import com.badlogic.gdx.ai.fsm.DefaultStateMachine;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DropArea;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Handing out tasks to idle workers (#671). Finding the spot to work from
 * means path finding, so it should only be done for the tasks the workers are
 * about to get, not for every task while picking the closest.
 */
class WorkerTaskAssignmentTest {

    private static final short PLAYER_ID = 3;
    private static final AtomicLong IDS = new AtomicLong();

    private final EntityData entityData = new DefaultEntityData();
    private final AtomicInteger targetLookups = new AtomicInteger();
    private final AtomicInteger reachabilityChecks = new AtomicInteger();
    private final Set<Point> land = new HashSet<>();

    @Test
    void choosingTasksDoesNotPathFindToEveryTask() {
        addLand(0, 20, 10);
        TaskManager taskManager = taskManager();
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Task task = task(new Point(10 + i, 10), creature -> true);
            tasks.add(task);
            taskManager.addTask(PLAYER_ID, task);
        }
        Map<ICreatureController, Task> assigned = new HashMap<>();
        for (int i = 0; i < 3; i++) {
            ICreatureController imp = imp(new Point(i, 10));
            taskManager.addToUnemployedWorkerQueue(imp, gotWork -> {
            });
            assigned.put(imp, null);
        }

        taskManager.processUnemployedWorkerQueue();

        assertEquals(0, targetLookups.get(), "Target lookups while scoring");
        assertEquals(3, assignedCount(tasks));
    }

    @Test
    void unreachableTaskIsSkippedForTheNextClosest() {
        addLand(0, 20, 10);
        TaskManager taskManager = taskManager();
        Task unreachable = task(new Point(2, 10), creature -> false);
        Task reachable = task(new Point(5, 10), creature -> true);
        taskManager.addTask(PLAYER_ID, unreachable);
        taskManager.addTask(PLAYER_ID, reachable);
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(imp(new Point(1, 10)), results::add);

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(Boolean.TRUE), results);
        assertEquals(0, ((TestTask) Proxy.getInvocationHandler(unreachable)).assignees.get());
        assertEquals(1, ((TestTask) Proxy.getInvocationHandler(reachable)).assignees.get());
    }

    @Test
    void onlyFourWorkersOfAPlayerLookForWorkOnATick() {

        // DK II's idle imps (0x463DF0) send the fifth imp of a player looking for work on a tick off to wander
        addLand(0, 20, 10);
        TaskManager taskManager = taskManager();
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Task task = task(new Point(10 + i, 10), creature -> true);
            tasks.add(task);
            taskManager.addTask(PLAYER_ID, task);
        }
        Boolean[] results = new Boolean[6];
        for (int i = 0; i < results.length; i++) {
            int worker = i;
            taskManager.addToUnemployedWorkerQueue(imp(new Point(i, 10)), gotWork -> results[worker] = gotWork);
        }

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(true, true, true, true, false, false), List.of(results));
        assertEquals(4, assignedCount(tasks));
    }

    @Test
    void droppedWorkerLooksForWorkPastTheFourOfATick() {

        // DK II's idle imp state (0x463DF0) lets a just dropped imp (+0x99) look without counting it. The dropped one
        // looks first, so the four after it still get work and only the sixth doesn't
        addLand(0, 20, 10);
        TaskManager taskManager = taskManager();
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Task task = task(new Point(10 + i, 10), creature -> true);
            tasks.add(task);
            taskManager.addTask(PLAYER_ID, task);
        }
        Boolean[] results = new Boolean[6];
        for (int i = 0; i < results.length; i++) {
            int worker = i;
            ICreatureController imp = imp(new Point(i, 10));
            if (i == 0) {
                entityData.setComponent(imp.getEntityId(), new DropArea(new Point(i, 10)));
            }
            taskManager.addToUnemployedWorkerQueue(imp, gotWork -> results[worker] = gotWork);
        }

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(true, true, true, true, true, false), List.of(results));
        assertEquals(5, assignedCount(tasks));
    }

    @Test
    void workerThatIsNoLongerIdleDoesNotGetWork() {
        TaskManager taskManager = taskManager();
        Task task = task(new Point(5, 10), creature -> true);
        taskManager.addTask(PLAYER_ID, task);
        ICreatureController imp = imp(new Point(1, 10));
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(imp, results::add);
        imp.getStateMachine().setInitialState(CreatureState.FIGHT);

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(), results);
        assertEquals(0, ((TestTask) Proxy.getInvocationHandler(task)).assignees.get());
    }

    @Test
    void tasksOutOfTheWorkersReachAreNotPathFoundTo() {

        // The imp's land and, past the rock at 8, an island of the keeper's land it can't walk to. The island's walls
        // are closer than the job on the imp's own land
        addLand(0, 7, 10);
        addLand(9, 12, 10);
        TaskManager taskManager = taskManager();
        List<Task> islandTasks = new ArrayList<>();
        for (int x = 9; x <= 13; x++) {
            Task task = task(new Point(x, 10), creature -> false);
            islandTasks.add(task);
            taskManager.addTask(PLAYER_ID, task);
        }
        Task reachable = task(new Point(0, 10), creature -> true);
        taskManager.addTask(PLAYER_ID, reachable);
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(imp(new Point(7, 10)), results::add);

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(Boolean.TRUE), results);
        assertEquals(1, ((TestTask) Proxy.getInvocationHandler(reachable)).assignees.get());
        assertEquals(1, reachabilityChecks.get(), "Reachability checks");
        assertEquals(0, assignedCount(islandTasks));
    }

    @Test
    void workerWithOnlyTasksOutOfReachStaysIdleWithoutPathFinding() {
        addLand(0, 7, 10);
        addLand(9, 12, 10);
        TaskManager taskManager = taskManager();
        for (int x = 10; x <= 13; x++) {
            taskManager.addTask(PLAYER_ID, task(new Point(x, 10), creature -> false));
        }
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(imp(new Point(7, 10)), results::add);

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(Boolean.FALSE), results);
        assertEquals(0, reachabilityChecks.get(), "Reachability checks");
    }

    @Test
    void taskNextToTheWorkersLandIsConsidered() {
        addLand(0, 7, 10);
        TaskManager taskManager = taskManager();
        Task wall = task(new Point(8, 10), creature -> true);
        taskManager.addTask(PLAYER_ID, wall);
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(imp(new Point(1, 10)), results::add);

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(Boolean.TRUE), results);
        assertEquals(1, ((TestTask) Proxy.getInvocationHandler(wall)).assignees.get());
    }

    @Test
    void rescueOfACreatureThatIsGoneIsNotHandedOut() {
        addLand(0, 7, 10);
        TaskManager taskManager = taskManager();
        EntityId knockedOut = entityData.createEntity();
        entityData.setComponents(knockedOut, new CreatureComponent(), new Health(0, 100), new Owner(PLAYER_ID, PLAYER_ID),
                new Unconscious(0), new Position(0, new Vector3f(5, 0, 10)));
        taskManager.processTick(0.25f);

        // Nobody came, it died and its body is gone. The rescue has no place to go to anymore
        entityData.removeEntity(knockedOut);
        taskManager.processTick(0.25f);
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(imp(new Point(1, 10)), results::add);

        taskManager.processUnemployedWorkerQueue();

        assertEquals(List.of(Boolean.FALSE), results);
    }

    private void addLand(int fromX, int toX, int y) {
        for (int x = fromX; x <= toX; x++) {
            land.add(new Point(x, y));
        }
    }

    /**
     * The land is a row, walking goes along it tile by tile
     */
    private boolean isOnLand(Point start, Point end) {
        for (int x = Math.min(start.x, end.x); x <= Math.max(start.x, end.x); x++) {
            if (start.y != end.y || !land.contains(new Point(x, start.y))) {
                return false;
            }
        }
        return true;
    }

    private static int assignedCount(List<Task> tasks) {
        int count = 0;
        for (Task task : tasks) {
            count += ((TestTask) Proxy.getInvocationHandler(task)).assignees.get();
        }
        return count;
    }

    private TaskManager taskManager() {
        // No tiles to scan for tasks at the start, but every tile can be looked up
        IMapDataInformation<?> map = stub(IMapDataInformation.class, (name, args) -> switch (name) {
            case "getWidth", "getHeight" -> 0;
            case "getTile" -> args.length == 1 ? tile((Point) args[0]) : tile(new Point((int) args[0], (int) args[1]));
            default -> null;
        });
        IMapController mapController = stub(IMapController.class, (name, args) -> switch (name) {
            case "getMapData" -> map;
            default -> null;
        });
        INavigationService navigationService = stub(INavigationService.class, (name, args) -> switch (name) {
            case "isReachable" -> isOnLand((Point) args[0], (Point) args[1]);
            default -> null;
        });
        Keeper keeper = new Keeper(false, PLAYER_ID);
        IPlayerController player = stub(IPlayerController.class, (name, args) -> switch (name) {
            case "getKeeper" -> keeper;
            default -> null;
        });
        IGameWorldController gameWorldController = stub(IGameWorldController.class, (name, args) -> null);
        ILevelInfo levelInfo = stub(ILevelInfo.class, (name, args) -> null);
        ICreaturesController creaturesController = stub(ICreaturesController.class, (name, args) -> switch (name) {
            case "createController" -> knockedOutCreature((EntityId) args[0]);
            default -> null;
        });
        return new TaskManager(entityData, gameWorldController, mapController, null, creaturesController, navigationService, List.of(player), levelInfo, null, Map.of());
    }

    private static IMapTileInformation tile(Point location) {
        if (location.x < 0 || location.y < 0) {
            return null;
        }
        return stub(IMapTileInformation.class, (name, args) -> switch (name) {
            case "getLocation" -> location;
            case "getX" -> location.x;
            case "getY" -> location.y;
            default -> null;
        });
    }

    private ICreatureController imp(Point location) {
        var entityId = entityData.createEntity();
        var stateMachine = new DefaultStateMachine<ICreatureController, CreatureState>(null, CreatureState.IDLE);
        return stub(ICreatureController.class, (name, args) -> switch (name) {
            case "getCreatureCoordinates" -> location;
            case "getOwnerId" -> PLAYER_ID;
            case "getEntityId" -> entityId;
            case "getStateMachine" -> stateMachine;
            default -> null;
        });
    }

    private ICreatureController knockedOutCreature(EntityId entityId) {
        return stub(ICreatureController.class, (name, args) -> switch (name) {
            case "getPosition" -> EntityController.getPosition(entityData, entityId);
            case "isUnconscious" -> entityData.getComponent(entityId, Unconscious.class) != null;
            case "getEntityId" -> entityId;
            default -> null;
        });
    }

    private Task task(Point location, Predicate<ICreatureController> reachable) {
        TestTask handler = new TestTask(location, reachable);
        Task task = (Task) Proxy.newProxyInstance(Task.class.getClassLoader(), new Class<?>[]{Task.class}, handler);
        return task;
    }

    /**
     * A task that counts how often it is asked for its target and its
     * assignees
     */
    private final class TestTask implements java.lang.reflect.InvocationHandler {

        private final Point location;
        private final Predicate<ICreatureController> reachable;
        private final long id = IDS.incrementAndGet();
        private final Instant created = Instant.now();
        private final AtomicInteger assignees = new AtomicInteger();

        private TestTask(Point location, Predicate<ICreatureController> reachable) {
            this.location = location;
            this.reachable = reachable;
        }

        @Override
        public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
            return switch (method.getName()) {
                case "getTarget" -> {
                    targetLookups.incrementAndGet();
                    yield reachable.test((ICreatureController) args[0]) ? new Vector2f(location.x, location.y) : null;
                }
                case "getTaskLocation" -> location;
                case "getPriority" -> 100;
                case "getId" -> id;
                case "getTaskCreated" -> created;
                case "getAssigneeCount" -> assignees.get();
                case "isFull" -> assignees.get() >= 3;
                case "canAssign" -> {
                    reachabilityChecks.incrementAndGet();
                    yield assignees.get() < 3 && reachable.test((ICreatureController) args[0]);
                }
                case "assign" -> {
                    assignees.incrementAndGet();
                    yield null;
                }
                case "getTaskType" -> TaskType.DIG_TILE;
                case "equals" -> proxy == args[0];
                case "hashCode" -> Long.hashCode(id);
                case "toString" -> "Test task at " + location;
                default -> null;
            };
        }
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
