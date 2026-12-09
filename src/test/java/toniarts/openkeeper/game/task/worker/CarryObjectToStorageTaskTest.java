package toniarts.openkeeper.game.task.worker;

import com.simsilica.es.EntityId;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.event.GameEventType;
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

    @SuppressWarnings("unchecked")
    private CarryObjectToStorageTask task() {
        IRoomObjectControl<EntityId> storage = proxy(IRoomObjectControl.class, (method, args) -> switch (method) {
            case "isFullCapacity" -> full;
            case "contains" -> alreadyStored && item.equals(args[0]);
            case "getAvailableCoordinates" -> List.of(STORAGE);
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
        IObjectController object = proxy(IObjectController.class, (method, args) -> switch (method) {
            case "getType" -> type;
            case "getEntityId" -> item;
            case "setHaulable" -> {
                assertNull(args[0]);
                actions.add("end haul");
                yield null;
            }
            default -> throw new UnsupportedOperationException(method);
        });
        return new CarryObjectToStorageTask(null, null, STORAGE, (short) 3, room, null, object);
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
