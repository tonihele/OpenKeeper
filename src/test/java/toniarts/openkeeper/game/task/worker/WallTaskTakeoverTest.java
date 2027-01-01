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
package toniarts.openkeeper.game.task.worker;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reinforcing and repairing a wall takes one worker for each open side on the
 * keeper's land, and a worker nearer to the wall takes a side over from one
 * still on its way (0x46AEA0)
 */
class WallTaskTakeoverTest {

    private static final short PLAYER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final Point WALL = new Point(10, 10);
    private static final Point NORTH = new Point(10, 9);
    private static final Point SOUTH = new Point(10, 11);
    private static final Point WEST = new Point(9, 10);

    private final Set<Point> openSides = new HashSet<>(List.of(SOUTH));
    private final Set<Point> enemyLand = new HashSet<>();

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void workerDroppedAtTheWallTakesItFromOneFarAway(boolean repair) {
        DigTileTask task = task(repair);
        Imp far = new Imp(10, 18, false);
        assertTrue(assign(task, far));

        Imp dropped = new Imp(10, 11, false);

        assertTrue(assign(task, dropped));
        assertEquals(1, task.getAssigneeCount());
        assertEquals(task, dropped.task.get());
        assertNull(far.task.get(), "The one that lost the wall looks for work again");
        assertTrue(far.stopped.get(), "It doesn't walk on to the wall");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void workerKeepsTheWallFromOneFartherAwayOrAsFar(boolean repair) {
        DigTileTask task = task(repair);
        Imp near = new Imp(10, 13, false);
        assertTrue(assign(task, near));

        assertFalse(assign(task, new Imp(10, 18, false)));
        assertFalse(assign(task, new Imp(10, 13, false)));
        assertEquals(task, near.task.get());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void workerAtTheWallKeepsIt(boolean repair) {
        DigTileTask task = task(repair);
        Imp working = new Imp(10, 11, true);
        assertTrue(assign(task, working));

        assertFalse(assign(task, new Imp(10, 10.7f, false)));
        assertEquals(task, working.task.get());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void eachOpenSideOnTheKeepersLandTakesOneWorker(boolean repair) {
        openSides.addAll(List.of(NORTH, WEST));
        enemyLand.add(WEST);
        DigTileTask task = task(repair);
        Imp first = new Imp(10, 12, false);
        Imp second = new Imp(10, 13, false);

        assertTrue(assign(task, first));
        assertTrue(assign(task, second));
        assertEquals(target(SOUTH), task.getTarget(first.creature));
        assertEquals(target(NORTH), task.getTarget(second.creature), "The other side");
        assertFalse(assign(task, new Imp(10, 14, false)), "Nobody works from the enemy's land");
        assertEquals(2, task.getAssigneeCount());

        // A side that is let go is free again
        task.unassign(first.creature);

        Imp third = new Imp(10, 14, false);
        assertTrue(assign(task, third));
        assertEquals(target(SOUTH), task.getTarget(third.creature));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void nearerWorkerTakesTheSideItFacesEvenWithAnotherOneFree(boolean repair) {
        openSides.add(NORTH);
        DigTileTask task = task(repair);
        Imp far = new Imp(10, 18, false);
        assertTrue(assign(task, far));

        Imp dropped = new Imp(10, 11, false);

        assertTrue(assign(task, dropped));
        assertEquals(target(SOUTH), task.getTarget(dropped.creature), "Not the long way round to the other side");
        assertNull(far.task.get());
        assertEquals(1, task.getAssigneeCount());
    }

    /**
     * Hands the task out as the task manager does
     */
    private static boolean assign(Task task, Imp imp) {
        if (task.isFull() && !task.makeRoomFor(imp.creature) || !task.canAssign(imp.creature)) {
            return false;
        }
        task.assign(imp.creature, true);
        return true;
    }

    private static Vector2f target(Point p) {
        return new Vector2f(p.x, p.y);
    }

    private DigTileTask task(boolean repair) {
        return repair ? new RepairWallTileTask(navigationService(), mapController(), WALL, PLAYER_ID)
                : new ClaimWallTileTask(navigationService(), mapController(), WALL, PLAYER_ID);
    }

    /**
     * A worker that remembers the task it is given
     */
    private static final class Imp {

        private final AtomicReference<Task> task = new AtomicReference<>();
        private final AtomicBoolean stopped = new AtomicBoolean();
        private final ICreatureController creature;

        private Imp(float x, float y, boolean working) {
            creature = stub(ICreatureController.class, (proxy, name, args) -> switch (name) {
                case "getPosition" -> new Vector3f(x, 0, y);
                case "isAtAssignedTaskTarget" -> working;
                case "setAssignedTask" -> {
                    task.set((Task) args[0]);
                    yield null;
                }
                case "getAssignedTask" -> task.get();
                case "unassingCurrentTask" -> {
                    task.set(null);
                    yield null;
                }
                case "stopCreature" -> {
                    stopped.set(true);
                    yield null;
                }
                case "equals" -> proxy == args[0];
                case "hashCode" -> System.identityHashCode(proxy);
                default -> null;
            });
        }
    }

    private IMapController mapController() {
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (proxy, name, args) -> switch (name) {
            case "getTile" -> tile(args.length == 1 ? (Point) args[0] : new Point((int) args[0], (int) args[1]));
            default -> null;
        });
        return stub(IMapController.class, (proxy, name, args) -> switch (name) {
            case "getMapData" -> mapData;
            case "isClaimableWall", "isRepairableWall" -> true;
            case "isSolid" -> !openSides.contains((Point) args[0]);
            default -> null;
        });
    }

    private INavigationService navigationService() {
        return stub(INavigationService.class, (proxy, name, args) -> switch (name) {
            case "isAccessible" -> !((IMapTileInformation) args[0]).getLocation().equals(WALL)
                    && !((IMapTileInformation) args[1]).getLocation().equals(WALL);
            case "isReachable" -> openSides.contains((Point) args[1]);
            default -> null;
        });
    }

    private IMapTileInformation tile(Point location) {
        return stub(IMapTileInformation.class, (proxy, name, args) -> switch (name) {
            case "getLocation" -> location;
            case "isSelected" -> false;
            case "getOwnerId" -> enemyLand.contains(location) ? ENEMY_ID : PLAYER_ID;
            default -> null;
        });
    }

    private interface Answer {

        Object answer(Object proxy, String methodName, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.answer(proxy, method.getName(), args));
    }

}
