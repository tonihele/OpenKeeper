package toniarts.openkeeper.game.task.worker;

import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class CarryObjectToStorageTaskTest {
    private static final Point STORAGE = new Point(5, 7);
    private static final Point WORKER = new Point(4, 7);
    private final EntityId item = new EntityId(1);
    private final List<String> actions = new ArrayList<>();
    private ObjectType type = ObjectType.SPELL_BOOK;
    private boolean accepted = true;
    private boolean full;
    private boolean spotTaken;
    private TaskManager manager;
    private IObjectController object;
    private boolean alreadyStored;
    private short owner = 3;

    @Test
    void acceptedSpellbookAcknowledgesOnceAfterStorageAndHaulingCleanup() {
        CarryObjectToStorageTask task = task();
        task.executeTask(worker(), 0);
        task.executeTask(worker(), 1);
        assertEquals(List.of("store", "end haul", "sound"), actions);
        assertFalse(task.isValid(worker()));
    }

    @Test
    void acceptedCrateUsesTheSameWorkerCue() {
        type = ObjectType.CRATE;
        task().executeTask(worker(), 0);
        assertEquals(List.of("store", "end haul", "sound"), actions);
    }

    @Test
    void rejectedItemDoesNotAcknowledge() {
        accepted = false;
        task().executeTask(worker(), 0);
        assertEquals(List.of("store", "end haul"), actions);
    }

    @Test
    void fullOrCapturedRoomDoesNotStoreOrAcknowledge() {
        full = true;
        task().executeTask(worker(), 0);
        assertTrue(actions.isEmpty());
        full = false;
        owner = 4;
        task().executeTask(worker(), 0);
        assertTrue(actions.isEmpty());
    }

    @Test
    void alreadyStoredBookDoesNotGiveAnotherAcknowledgement() {
        alreadyStored = true;
        task().executeTask(worker(), 0);
        assertEquals(List.of("store", "end haul"), actions);
    }

    @Test
    void otherStoredObjectsDoNotUseTheSpellbookAndCrateCue() {
        type = ObjectType.SPECIAL;
        task().executeTask(worker(), 0);
        assertEquals(List.of("store", "end haul"), actions);
    }

    @Test
    void describesItselfAndAimsAtTheStorageSpot() {
        CarryObjectToStorageTask task = task();
        assertEquals("Carrying object to storage at " + STORAGE, task.toString());
        assertEquals(toniarts.openkeeper.game.task.TaskType.CARRY_OBJECT_TO_STORAGE, task.getTaskType());
        assertEquals(toniarts.openkeeper.utils.WorldUtils.pointToVector2f(STORAGE), task.getTarget(worker()));
    }

    @Test
    void tasksForTheSameObjectAreEqual() {
        CarryObjectToStorageTask a = task();
        assertEquals(a, a); // skipcq: JAVA-E1012 equals must be reflexive
        assertFalse(a.equals(null));
        assertFalse(a.equals("other"));
        assertFalse(a.equals(task()));
        assertEquals(a.hashCode(), a.hashCode());
    }

    /**
     * DK II sends an Imp whose spot is gone on arrival to the next Library with room, still carrying the book
     * (0x466CB0)
     */
    @Test
    void reroutesToOtherLibraryWhenSpotIsTaken() {
        Point other = new Point(9, 7);
        List<Task> assigned = new ArrayList<>();
        RoomInstance instance = new RoomInstance(new Room());
        instance.addCoordinate(other);
        IRoomObjectControl<?> otherStorage = proxy(IRoomObjectControl.class, (method, args) -> switch (method) {
            case "isFullCapacity" -> false;
            case "getAvailableCoordinates" -> List.of(other);
            default -> throw new UnsupportedOperationException(method);
        });
        IRoomController otherRoom = proxy(IRoomController.class, (method, args) -> switch (method) {
            case "isDestroyed" -> false;
            case "getObjectControl" -> otherStorage;
            case "getRoomInstance" -> instance;
            case "isTileAccessible" -> true;
            default -> throw new UnsupportedOperationException(method);
        });
        IMapController map = proxy(IMapController.class, (method, args) -> switch (method) {
            case "addListener" -> null;
            case "getRoomsByFunction" -> List.of(otherRoom);
            case "getMapData" -> proxy(IMapDataInformation.class, (m, a) -> switch (m) {
                case "getWidth", "getHeight" -> 0;
                default -> throw new UnsupportedOperationException(m);
            });
            default -> throw new UnsupportedOperationException(method);
        });
        INavigationService navigation = proxy(INavigationService.class, (method, args) -> switch (method) {
            case "isReachable" -> true;
            default -> throw new UnsupportedOperationException(method);
        });
        IObjectsController objects = proxy(IObjectsController.class, (method, args) -> object);
        manager = new TaskManager(new DefaultEntityData(), proxy(IGameWorldController.class, (m, a) -> null), map, objects, null, navigation,
                List.of(), null, null, Map.of());
        ICreatureController creature = proxy(ICreatureController.class, (method, args) -> switch (method) {
            case "getCreatureCoordinates" -> WORKER;
            case "getOwnerId" -> (short) 3;
            case "getEntityId" -> new EntityId(2);
            case "setAssignedTask" -> {
                assigned.add((Task) args[0]);
                yield null;
            }
            default -> throw new UnsupportedOperationException(method);
        });
        spotTaken = true;
        task().executeTask(creature, 0);

        assertEquals(1, assigned.size());
        assertEquals(other, assigned.get(0).getTaskLocation());
        assertFalse(actions.contains("store"));
        assertEquals("haul", actions.get(actions.size() - 1));
    }

    @SuppressWarnings("unchecked")
    private CarryObjectToStorageTask task() {
        IRoomObjectControl<EntityId> storage = proxy(IRoomObjectControl.class, (method, args) -> switch (method) {
            case "isFullCapacity" -> full;
            case "contains" -> alreadyStored && item.equals(args[0]);
            case "getAvailableCoordinates" -> spotTaken ? List.<Point>of() : List.of(STORAGE);
            case "addItem" -> {
                assertEquals(item, args[0]);
                assertEquals(STORAGE, args[1]);
                actions.add("store");
                yield accepted ? null : item;
            }
            default -> throw new UnsupportedOperationException(method);
        });
        IRoomController room = proxy(IRoomController.class, (method, args) -> switch (method) {
            case "isRemoved", "isDestroyed" -> false;
            case "getOwnerId" -> owner;
            case "getObjectControl" -> storage;
            default -> throw new UnsupportedOperationException(method);
        });
        object = proxy(IObjectController.class, (method, args) -> switch (method) {
            case "getType" -> type;
            case "getEntityId" -> item;
            case "setHaulable" -> {
                actions.add(args[0] == null ? "end haul" : "haul");
                yield null;
            }
            default -> throw new UnsupportedOperationException(method);
        });
        return new CarryObjectToStorageTask(null, null, STORAGE, (short) 3, room, manager, object);
    }

    private ICreatureController worker() {
        return proxy(ICreatureController.class, (method, args) -> switch (method) {
            case "getCreatureCoordinates" -> WORKER;
            case "getEntityId" -> new EntityId(2);
            case "fireEvent" -> {
                assertEquals(GameEventType.CREATURE_STORED_ITEM, args[0]);
                assertEquals(WORKER, args[1]);
                actions.add("sound");
                yield null;
            }
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private interface Call { Object invoke(String method, Object[] args); }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> call.invoke(method.getName(), args);
                }));
    }
}
