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
package toniarts.openkeeper.game.task.objective;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A hero told to steal spells or crates goes to a book in the keeper's Library
 * or a crate in his Workshop, takes it and carries it back to where he set out
 * from, where he is gone with it
 */
class StealObjectTest {

    private static final short KEEPER = Player.KEEPER1_ID;
    private static final short HERO = Player.GOOD_PLAYER_ID;
    private static final Point THIEF_TILE = new Point(2, 2);

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId thiefId = entityData.createEntity();
    private final EntityId roomId = entityData.createEntity();
    private final List<EntityId> takenFromRoom = new ArrayList<>();
    private final List<ObjectType> roomsAsked = new ArrayList<>();
    private final List<ICreatureController> removedThieves = new ArrayList<>();
    private final Task[] assigned = new Task[1];
    private Thing.HeroParty.Objective objective = Thing.HeroParty.Objective.STEAL_SPELLS;

    @Test
    void thiefGoesForABookInTheNearestLibrary() {
        EntityId farBook = stored(ObjectType.SPELL_BOOK);
        EntityId nearBook = stored(ObjectType.SPELL_BOOK);
        ICreatureController thief = thief();

        assertTrue(taskManager(Set.of(), room(20, new Point(21, 2), farBook), room(5, new Point(6, 2), nearBook))
                .assignObjectiveTask(thief, objective));

        assertEquals(List.of(ObjectType.SPELL_BOOK), roomsAsked);
        assertEquals(WorldUtils.pointToVector2f(new Point(6, 2)), assigned[0].getTarget(thief));
    }

    @Test
    void thiefGoesForACrateInTheWorkshop() {
        objective = Thing.HeroParty.Objective.STEAL_MAFUFACTURE_CRATES;
        ICreatureController thief = thief();

        assertTrue(taskManager(Set.of(), room(5, new Point(6, 2), stored(ObjectType.CRATE))).assignObjectiveTask(thief, objective));

        assertEquals(List.of(ObjectType.CRATE), roomsAsked);
        assertEquals(WorldUtils.pointToVector2f(new Point(6, 2)), assigned[0].getTarget(thief));
    }

    @Test
    void thiefWithNothingInReachHasNothingToSteal() {
        Point bookTile = new Point(6, 2);

        assertFalse(taskManager(Set.of(bookTile), room(5, bookTile, stored(ObjectType.SPELL_BOOK))).assignObjectiveTask(thief(), objective));
        assertFalse(taskManager(Set.of()).assignObjectiveTask(thief(), objective));
        assertNull(assigned[0]);
    }

    @Test
    void thiefTakesTheBookFromTheKeeperAndCarriesItBack() {
        EntityId book = stored(ObjectType.SPELL_BOOK);
        ICreatureController thief = thief();
        taskManager(Set.of(), room(5, new Point(6, 2), book)).assignObjectiveTask(thief, objective);

        assigned[0].executeTask(thief, 0);

        assertEquals(List.of(book), takenFromRoom);
        HauledBy hauledBy = entityData.getComponent(book, HauledBy.class);
        assertNotNull(hauledBy);
        assertEquals(thiefId, hauledBy.entityId);
        assertTrue(assigned[0].isValid(thief));
        assertEquals(WorldUtils.pointToVector2f(THIEF_TILE), assigned[0].getTarget(thief));
    }

    @Test
    void thiefBackWhereHeSetOutIsGoneWithTheBook() {
        EntityId book = stored(ObjectType.SPELL_BOOK);
        ICreatureController thief = thief();
        TaskManager taskManager = taskManager(Set.of(), room(5, new Point(6, 2), book));
        taskManager.assignObjectiveTask(thief, objective);

        assigned[0].executeTask(thief, 0);
        assigned[0].executeTask(thief, 1);
        taskManager.processTick(0.25f);

        assertNull(entityData.getComponent(book, HauledBy.class));
        assertFalse(assigned[0].isValid(thief));
        assertEquals(1, removedThieves.size());
        assertSame(thief, removedThieves.get(0));
    }

    @Test
    void thiefDropsTheTaskWhenTheBookIsGone() {
        EntityId book = stored(ObjectType.SPELL_BOOK);
        ICreatureController thief = thief();
        taskManager(Set.of(), room(5, new Point(6, 2), book)).assignObjectiveTask(thief, objective);
        assertTrue(assigned[0].isValid(thief));

        // The keeper picks the book up, or the thief puts it down in a fight
        entityData.removeComponent(book, Stored.class);

        assertFalse(assigned[0].isValid(thief));
    }

    private EntityId stored(ObjectType objectType) {
        EntityId object = entityData.createEntity();
        entityData.setComponent(object, new Stored(roomId, objectType));
        return object;
    }

    /**
     * A room of the keeper, three tiles in a row from the given column, with
     * something stored on one of them. Taking it from the room leaves it
     * lying there
     */
    private IRoomController room(int x, Point itemTile, EntityId item) {
        RoomInstance room = new RoomInstance(new Room());
        for (int i = 0; i < 3; i++) {
            room.addCoordinate(new Point(x + i, 2));
        }
        IRoomObjectControl<?> storage = stub(IRoomObjectControl.class, (name, args) -> switch (name) {
            case "getItems" -> itemTile.equals(args[0]) ? List.of(item) : null;
            case "removeItem" -> {
                takenFromRoom.add((EntityId) args[0]);
                entityData.removeComponent((EntityId) args[0], Stored.class);
                yield null;
            }
            default -> null;
        });
        return stub(IRoomController.class, (name, args) -> switch (name) {
            case "getRoomInstance" -> room;
            case "getObjectControl" -> storage;
            default -> null;
        });
    }

    /**
     * The task manager of a level where the keeper has the given rooms, and a
     * path leads to every tile except the walled in ones
     */
    private TaskManager taskManager(Set<Point> walledIn, IRoomController... rooms) {
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (name, args) -> 0);
        IMapController map = stub(IMapController.class, (name, args) -> {
            if ("getRoomsByFunction".equals(name) && (Short) args[1] == KEEPER) {
                roomsAsked.add((ObjectType) args[0]);
                return List.of(rooms);
            }
            return "getMapData".equals(name) ? mapData : null;
        });
        INavigationService navigation = stub(INavigationService.class, (name, args) -> {
            if ("isReachable".equals(name)) {
                return !walledIn.contains((Point) args[1]);
            }
            return null;
        });
        return new TaskManager(entityData, stub(IGameWorldController.class, (name, args) -> null), map, null, null, navigation,
                List.of(), stub(ILevelInfo.class, (name, args) -> null), null, Map.of());
    }

    private ICreatureController thief() {
        ICreatureController[] thief = new ICreatureController[1];
        thief[0] = stub(ICreatureController.class, (name, args) -> switch (name) {
            case "getEntityId" -> thiefId;
            case "getCreatureCoordinates" -> THIEF_TILE;
            case "getOwnerId" -> HERO;
            case "getObjective" -> objective;
            case "getObjectiveTargetPlayerId" -> KEEPER;
            case "setAssignedTask" -> assigned[0] = (Task) args[0];
            case "remove" -> {
                removedThieves.add(thief[0]);
                yield null;
            }
            default -> null;
        });
        return thief[0];
    }

    @FunctionalInterface
    private interface Answer {

        Object answer(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode" -> {
                    return System.identityHashCode(proxy);
                }
                case "equals" -> {
                    return proxy == args[0];
                }
                default -> {
                }
            }
            Object result = answer.answer(method.getName(), args);
            if (result == null && method.getReturnType() == boolean.class) {
                return false;
            }
            return result;
        });
    }

}
