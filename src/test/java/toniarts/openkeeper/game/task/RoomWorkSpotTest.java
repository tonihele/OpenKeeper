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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.creature.Pray;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.TempleFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DK II researches for 7 to 13 rounds of the research animation at a bookcase,
 * then goes to the closest bookcase nobody is at. In the Temple it prays 2 or 3
 * times, then moves to another free tile 36 times out of 100. In the workshop it
 * is 6 to 12 rounds of the work animation
 */
class RoomWorkSpotTest {

    private static final short PLAYER_ID = 3;

    private final EntityData entityData = new DefaultEntityData();

    // One round of the work animation takes a second
    private static final Creature RESEARCHER = CreatureFixtures.creatureWithAnimation(Creature.AnimationType.RESEARCHING, 10, 10);
    private static final Creature MANUFACTURER = CreatureFixtures.creatureWithAnimation(Creature.AnimationType.MANUFACTURING, 10, 10);

    // One prayer takes a second
    private static final Creature WORSHIPPER = CreatureFixtures.creatureWithAnimation(Creature.AnimationType.PRAYING, 10, 10);
    private static final Map<MiscType, MiscVariable> GAME_SETTINGS = new EnumMap<>(Map.of(
            MiscType.MODIFY_CREATURE_ANGER_WHILE_PRAYING_PER_SECOND, TempleFixtures.miscVariable(MiscType.MODIFY_CREATURE_ANGER_WHILE_PRAYING_PER_SECOND, 0),
            MiscType.MODIFY_CREATURE_HEALTH_WHILE_PRAYING_PER_SECOND, TempleFixtures.miscVariable(MiscType.MODIFY_CREATURE_HEALTH_WHILE_PRAYING_PER_SECOND, 0)));

    @Test
    void researcherStaysForSevenRounds() {
        IRoomController library = room(new Point(1, 1), new Point(2, 1));
        TaskManager taskManager = taskManager(library);
        Worker researcher = new Worker(new Point(1, 1), RESEARCHER);
        assertTrue(taskManager.assignFreeRoomTask(researcher.creature, library, ObjectType.RESEARCHER));
        Task task = researcher.task;

        assertFalse(task.moveToOtherSpot(researcher.creature, 6.9f));
        assertSame(task, researcher.task);
    }

    @Test
    void researcherMovesToTheClosestFreeBookcaseAfterThirteenRounds() {
        IRoomController library = room(new Point(1, 1), new Point(6, 1), new Point(2, 1), new Point(3, 1));
        TaskManager taskManager = taskManager(library);
        Worker other = new Worker(new Point(2, 1), RESEARCHER);
        Worker researcher = new Worker(new Point(1, 1), RESEARCHER);
        assertTrue(taskManager.assignFreeRoomTask(other.creature, library, ObjectType.RESEARCHER));
        assertTrue(taskManager.assignFreeRoomTask(researcher.creature, library, ObjectType.RESEARCHER));
        assertEquals(new Point(1, 1), researcher.task.getTaskLocation());

        assertTrue(researcher.task.moveToOtherSpot(researcher.creature, 13));
        assertEquals(new Point(3, 1), researcher.task.getTaskLocation());
    }

    @Test
    void researcherStaysWhenNoOtherBookcaseIsFree() {
        IRoomController library = room(new Point(1, 1), new Point(2, 1));
        TaskManager taskManager = taskManager(library);
        Worker other = new Worker(new Point(2, 1), RESEARCHER);
        Worker researcher = new Worker(new Point(1, 1), RESEARCHER);
        assertTrue(taskManager.assignFreeRoomTask(other.creature, library, ObjectType.RESEARCHER));
        assertTrue(taskManager.assignFreeRoomTask(researcher.creature, library, ObjectType.RESEARCHER));
        Task task = researcher.task;

        assertFalse(task.moveToOtherSpot(researcher.creature, 13));
        assertSame(task, researcher.task);
    }

    @Test
    void researcherWithoutResearchAnimationStays() {
        IRoomController library = room(new Point(1, 1), new Point(2, 1));
        TaskManager taskManager = taskManager(library);
        Worker researcher = new Worker(new Point(1, 1), CreatureFixtures.creatureWithAnimation(Creature.AnimationType.WALK, 10, 10));
        assertTrue(taskManager.assignFreeRoomTask(researcher.creature, library, ObjectType.RESEARCHER));
        Task task = researcher.task;

        assertFalse(task.moveToOtherSpot(researcher.creature, 1000));
        assertSame(task, researcher.task);
    }

    @Test
    void worshipperPicksItsSpotAgainAfterTwoOrThreePrayers() {
        IRoomController temple = room(new Point(1, 1), new Point(2, 1));
        TaskManager taskManager = taskManager(temple);
        Worker worshipper = new Worker(new Point(1, 1), WORSHIPPER);
        assertTrue(taskManager.assignFreeRoomTask(worshipper.creature, temple, ObjectType.WORSHIPPER));
        Task task = worshipper.task;

        // The rolls: 3 prayers, 36 stays, 2 more prayers, 35 moves
        Pray pray = new Pray(null, null, new Point(1, 1), PLAYER_ID, temple, taskManager, null, GAME_SETTINGS, null, 4, rolls(1, 36, 0, 35));

        assertFalse(pray.moveToOtherSpot(worshipper.creature, 2.9f));
        assertFalse(pray.moveToOtherSpot(worshipper.creature, 3));
        assertFalse(pray.moveToOtherSpot(worshipper.creature, 4.9f));
        assertSame(task, worshipper.task);

        assertTrue(pray.moveToOtherSpot(worshipper.creature, 5));
        assertEquals(new Point(2, 1), worshipper.task.getTaskLocation());
    }

    private static RandomGenerator rolls(int... values) {
        Iterator<Integer> rolls = IntStream.of(values).iterator();
        return new RandomGenerator() {

            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public int nextInt(int bound) {
                return rolls.next();
            }
        };
    }

    @Test
    void manufacturerStaysForSixRounds() {
        IRoomController workshop = room(new Point(1, 1), new Point(2, 1));
        TaskManager taskManager = taskManager(workshop);
        Worker manufacturer = new Worker(new Point(1, 1), MANUFACTURER);
        assertTrue(taskManager.assignFreeRoomTask(manufacturer.creature, workshop, ObjectType.MANUFACTURER));
        Task task = manufacturer.task;

        assertFalse(task.moveToOtherSpot(manufacturer.creature, 5.9f));
        assertSame(task, manufacturer.task);
    }

    @Test
    void manufacturerMovesToTheClosestFreePieceAfterTwelveRounds() {
        IRoomController workshop = room(new Point(1, 1), new Point(6, 1), new Point(2, 1), new Point(3, 1));
        TaskManager taskManager = taskManager(workshop);
        Worker other = new Worker(new Point(2, 1), MANUFACTURER);
        Worker manufacturer = new Worker(new Point(1, 1), MANUFACTURER);
        assertTrue(taskManager.assignFreeRoomTask(other.creature, workshop, ObjectType.MANUFACTURER));
        assertTrue(taskManager.assignFreeRoomTask(manufacturer.creature, workshop, ObjectType.MANUFACTURER));
        assertEquals(new Point(1, 1), manufacturer.task.getTaskLocation());

        assertTrue(manufacturer.task.moveToOtherSpot(manufacturer.creature, 12));
        assertEquals(new Point(3, 1), manufacturer.task.getTaskLocation());
    }

    @Test
    void manufacturerStaysWhenNoOtherPieceIsFree() {
        IRoomController workshop = room(new Point(1, 1), new Point(2, 1));
        TaskManager taskManager = taskManager(workshop);
        Worker other = new Worker(new Point(2, 1), MANUFACTURER);
        Worker manufacturer = new Worker(new Point(1, 1), MANUFACTURER);
        assertTrue(taskManager.assignFreeRoomTask(other.creature, workshop, ObjectType.MANUFACTURER));
        assertTrue(taskManager.assignFreeRoomTask(manufacturer.creature, workshop, ObjectType.MANUFACTURER));
        Task task = manufacturer.task;

        assertFalse(task.moveToOtherSpot(manufacturer.creature, 12));
        assertSame(task, manufacturer.task);
    }

    /**
     * The second pass over the pieces is only for the one creature the Workshop
     * takes more than it has pieces (DKII.EXE 0x4E53B0, 0x4E3ED0)
     */
    @Test
    void workshopTakesOneMoreManufacturerThanItHasPieces() {
        Set<EntityId> pieces = Set.of(piece(1), piece(3), piece(5));
        TaskManager taskManager = taskManager(room(pieces, new Point(1, 1), new Point(3, 1), new Point(5, 1)));

        for (int i = 0; i < 4; i++) {
            Worker manufacturer = new Worker(new Point(1, 1), MANUFACTURER);
            assertTrue(taskManager.assignTask(manufacturer.creature, Creature.JobType.MANUFACTURE));
        }

        assertFalse(taskManager.assignTask(new Worker(new Point(1, 1), MANUFACTURER).creature, Creature.JobType.MANUFACTURE));
    }

    private EntityId piece(int x) {
        EntityId piece = entityData.createEntity();
        entityData.setComponent(piece, new Position(0, WorldUtils.pointToVector3f(new Point(x, 1))));
        return piece;
    }

    private TaskManager taskManager(IRoomController room) {
        IMapDataInformation<?> mapData = proxy(IMapDataInformation.class, (proxy, method, args) -> switch (method.getName()) {
            case "getWidth", "getHeight" ->
                0;
            default ->
                null;
        });
        IMapController mapController = proxy(IMapController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" ->
                mapData;
            case "getRoomsByFunction" ->
                List.of(room);
            default ->
                null;
        });
        INavigationService navigationService = proxy(INavigationService.class,
                (proxy, method, args) -> "isReachable".equals(method.getName()) ? true : new DefaultGraphPath<>());
        IGameWorldController gameWorldController = proxy(IGameWorldController.class, (proxy, method, args) -> null);
        Keeper keeper = new Keeper(false, PLAYER_ID);
        IPlayerController player = proxy(IPlayerController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getKeeper" ->
                keeper;
            default ->
                null;
        });

        ILevelInfo levelInfo = proxy(ILevelInfo.class, (proxy, method, args) -> switch (method.getName()) {
            case "getLevelData" ->
                proxy(IKwdFile.class, (p, m, a) -> "getGameLevel".equals(m.getName()) ? ShotFixtures.gameLevel(4) : null);
            default ->
                null;
        });

        return new TaskManager(entityData, gameWorldController, mapController, null, null, navigationService, List.of(player), levelInfo, null, GAME_SETTINGS);
    }

    /**
     * A room with a worker's place at each of the given points
     */
    private static IRoomController room(Point... points) {
        return room(Set.of(), points);
    }

    private static IRoomController room(Set<EntityId> furniture, Point... points) {
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room((short) 6, 0));
        for (Point point : points) {
            roomInstance.addCoordinate(point);
        }
        IRoomObjectControl control = proxy(IRoomObjectControl.class, (proxy, method, args) -> switch (method.getName()) {
            case "getAvailableCoordinates" ->
                List.of(points);
            case "getMaxCapacity" ->
                points.length + 1;
            case "getCurrentCapacity" ->
                0;
            default ->
                null;
        });
        return proxy(IRoomController.class, (proxy, method, args) -> switch (method.getName()) {
            case "getRoomInstance" ->
                roomInstance;
            case "getObjectControl" ->
                control;
            case "isTileAccessible" ->
                true;
            case "isFullCapacity" ->
                false;
            case "getFloorFurniture" ->
                furniture;
            case "getWallFurniture" ->
                Set.of();
            case "isDestroyed" ->
                false;
            case "hashCode" ->
                System.identityHashCode(proxy);
            case "equals" ->
                proxy == args[0];
            default ->
                null;
        });
    }

    /**
     * A creature that keeps the task it is given and leaves its previous one
     * like the creature controller does
     */
    private final class Worker {

        private final EntityId entityId = entityData.createEntity();
        private final ICreatureController creature;
        private Task task;

        private Worker(Point position, Creature creatureData) {
            creature = proxy(ICreatureController.class, (proxy, method, args) -> switch (method.getName()) {
                case "getEntityId" ->
                    entityId;
                case "getCreatureCoordinates" ->
                    position;
                case "getOwnerId" ->
                    PLAYER_ID;
                case "getCreature" ->
                    creatureData;
                case "setAssignedTask" -> {
                    if (task != null) {
                        task.unassign((ICreatureController) proxy);
                    }
                    task = (Task) args[0];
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
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
}
