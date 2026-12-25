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
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CaptureMark;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.task.worker.ArmTrapTask;
import toniarts.openkeeper.game.task.worker.BuildDoorTask;
import toniarts.openkeeper.game.task.worker.CaptureEnemyCreatureTask;
import toniarts.openkeeper.game.task.worker.ClaimTileTask;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The order in which unemployed workers take tasks
 * ({@link TaskWorkerPriorityComparator})
 */
class WorkerTaskOrderTest {

    private static final Instant CREATED = Instant.parse("2026-10-21T12:00:00Z");

    @Test
    void floorIsClaimedBeforeWalls() {

        // An imp just claimed a tile, another imp already works on the floor next to it. The wall next
        // to it is free, but the closer floor tile is still claimed first
        TaskManager.TaskWorkerPriority takenFloor = pair(TaskType.CLAIM_TILE, 1, 101);
        TaskManager.TaskWorkerPriority wall = pair(TaskType.CLAIM_WALL, 0, 177);
        TaskManager.TaskWorkerPriority farFloor = pair(TaskType.CLAIM_TILE, 0, 106);

        assertEquals(List.of(takenFloor, farFloor, wall), sorted(wall, takenFloor, farFloor));
    }

    @Test
    void blueprintsAreServedInTheOrderTheyWerePlaced() {

        // A far crate for the first blueprint, a door's, comes before a near one for a trap placed later (0x464A80)
        TaskManager.TaskWorkerPriority laterNear = new TaskManager.TaskWorkerPriority(new ArmTrapTask(null, null, null, null, null, null,
                new EntityId(9), new Point(1, 1), new EntityId(10), (short) 3), null, 10, Integer.MAX_VALUE, false, null);
        TaskManager.TaskWorkerPriority firstFar = new TaskManager.TaskWorkerPriority(new BuildDoorTask(null, null, null, null, null, null,
                new EntityId(5), new Point(1, 1), new EntityId(6), (short) 3), null, 50, Integer.MAX_VALUE, false, null);

        assertEquals(List.of(firstFar, laterNear), sorted(laterNear, firstFar));
    }

    @Test
    void wallsComeAfterEveryOtherTask() {
        TaskManager.TaskWorkerPriority wall = pair(TaskType.CLAIM_WALL, 0, 1);
        TaskManager.TaskWorkerPriority repair = pair(TaskType.REPAIR_WALL, 3, 500);
        TaskManager.TaskWorkerPriority dig = pair(TaskType.DIG_TILE, 2, 400);
        TaskManager.TaskWorkerPriority gold = pair(TaskType.CARRY_GOLD_TO_TREASURY, 1, 300);

        assertEquals(List.of(gold, dig, wall, repair), sorted(wall, repair, dig, gold));
    }

    @Test
    void damagedWallsAreRepairedWithTheOtherWallWork() {

        // As in the original, repairing is not done first: it comes after the usual work, together with
        // reinforcing, the free and closest first
        TaskManager.TaskWorkerPriority repair = pair(TaskType.REPAIR_WALL, 0, 140);
        TaskManager.TaskWorkerPriority dig = pair(TaskType.DIG_TILE, 0, 12);
        TaskManager.TaskWorkerPriority claim = pair(TaskType.CLAIM_TILE, 0, 101);
        TaskManager.TaskWorkerPriority gold = pair(TaskType.CARRY_GOLD_TO_TREASURY, 0, 105);
        TaskManager.TaskWorkerPriority wall = pair(TaskType.CLAIM_WALL, 0, 177);

        assertEquals(List.of(dig, claim, gold, repair, wall), sorted(wall, gold, claim, dig, repair));
    }

    @Test
    void wallsAreReinforcedWhenThereIsNothingElse() {
        TaskManager.TaskWorkerPriority farWall = pair(TaskType.CLAIM_WALL, 0, 190);
        TaskManager.TaskWorkerPriority nearWall = pair(TaskType.CLAIM_WALL, 0, 177);

        assertEquals(List.of(nearWall, farWall), sorted(farWall, nearWall));
    }

    @Test
    void nearestTaskWinsWhateverTheWorkers() {

        // The points (distance and priority) decide, a task that already has a worker is not put last
        TaskManager.TaskWorkerPriority takenNearDig = pair(TaskType.DIG_TILE, 1, 11);
        TaskManager.TaskWorkerPriority freeFarFloor = pair(TaskType.CLAIM_TILE, 0, 130);
        TaskManager.TaskWorkerPriority freeNearFloor = pair(TaskType.CLAIM_TILE, 0, 102);

        assertEquals(List.of(takenNearDig, freeNearFloor, freeFarFloor), sorted(takenNearDig, freeFarFloor, freeNearFloor));
    }

    @Test
    void droppedImpTakesTheClosestWorkAroundTheDrop() {

        // Dropped next to a wall, with floor to claim two tiles away and digging elsewhere: the wall comes first,
        // whatever kind of work it is
        TaskManager.TaskWorkerPriority wallNextToDrop = pair(TaskType.CLAIM_WALL, 0, 177, 1);
        TaskManager.TaskWorkerPriority claimTwoTilesAway = pair(TaskType.CLAIM_TILE, 0, 102, 2);
        TaskManager.TaskWorkerPriority dig = pair(TaskType.DIG_TILE, 0, 11);

        assertEquals(List.of(wallNextToDrop, claimTwoTilesAway, dig), sorted(dig, claimTwoTilesAway, wallNextToDrop));
    }

    @Test
    void dropAreaIsTwoTilesInEveryDirection() {
        Point drop = new Point(10, 10);

        assertEquals(0, TaskManager.getDropRing(task(TaskType.CLAIM_TILE, new Point(10, 10)), drop));
        assertEquals(1, TaskManager.getDropRing(task(TaskType.DIG_TILE, new Point(11, 9)), drop));
        assertEquals(2, TaskManager.getDropRing(task(TaskType.CLAIM_WALL, new Point(12, 12)), drop));
        assertEquals(2, TaskManager.getDropRing(task(TaskType.REPAIR_WALL, new Point(8, 11)), drop));
        assertEquals(Integer.MAX_VALUE, TaskManager.getDropRing(task(TaskType.CLAIM_TILE, new Point(13, 10)), drop));
        assertEquals(Integer.MAX_VALUE, TaskManager.getDropRing(task(TaskType.CARRY_GOLD_TO_TREASURY, null), drop));
    }

    @Test
    void claimingImpCarriesOnWithTheClosestClaim() {

        // The imp just claimed a tile: it carries on claiming, although digging is closer and worth more
        TaskManager.TaskWorkerPriority nextClaim = sameWorkPair(TaskType.CLAIM_TILE, 0, 101);
        TaskManager.TaskWorkerPriority dig = pair(TaskType.DIG_TILE, 0, 12);

        assertEquals(List.of(nextClaim, dig), sorted(dig, nextClaim));
    }

    @Test
    void carryingOnTakesTheClosestHoweverFarAndWhoeverWorksThere() {

        // As in the original, the closest of the same kind of work, not a free one further away
        TaskManager.TaskWorkerPriority takenNearClaim = sameWorkPair(TaskType.CLAIM_TILE, 1, 102);
        TaskManager.TaskWorkerPriority freeFarClaim = sameWorkPair(TaskType.CLAIM_TILE, 0, 140);

        assertEquals(List.of(takenNearClaim, freeFarClaim), sorted(freeFarClaim, takenNearClaim));
    }

    @Test
    void diggingImpCarriesOnDigging() {

        // The imp just dug a tile, another marked tile is 20 tiles away: it digs on, although there is
        // floor to claim right next to it and gold to carry
        TaskManager.TaskWorkerPriority nextDig = sameWorkPair(TaskType.DIG_TILE, 0, 30);
        TaskManager.TaskWorkerPriority claim = pair(TaskType.CLAIM_TILE, 0, 101);
        TaskManager.TaskWorkerPriority gold = pair(TaskType.CARRY_GOLD_TO_TREASURY, 0, 5);

        assertEquals(nextDig, sorted(claim, gold, nextDig).getFirst());
    }

    @Test
    void cratesForTheBlueprintsComeAfterTheSameWorkAndDugFloorIsClaimedInItsTurn() {

        // On the original's work list (DKII.EXE 0x698658) the crates for the blueprints come before digging and
        // claiming, however near those are. An imp that is digging digs on first (0x463DF0). The floor that digging
        // has left heads the list, but the list never hands it out (0x468520 has no case for it), so it is claimed
        // like the other floor here. Workers walking over it claim it (0x464170)
        TaskManager.TaskWorkerPriority dugFloor = new TaskManager.TaskWorkerPriority(dugFloorTask(), null, 108, Integer.MAX_VALUE, false, null);
        TaskManager.TaskWorkerPriority dig = pair(TaskType.DIG_TILE, 0, 11);
        TaskManager.TaskWorkerPriority claim = pair(TaskType.CLAIM_TILE, 0, 101);
        TaskManager.TaskWorkerPriority crate = pair(TaskType.FETCH_OBJECT, 0, 110);
        TaskManager.TaskWorkerPriority trapCrate = pair(TaskType.FETCH_TRAP_CRATE, 0, 120);
        TaskManager.TaskWorkerPriority nextDig = sameWorkPair(TaskType.DIG_TILE, 0, 130);

        assertEquals(List.of(nextDig, trapCrate, dig, claim, dugFloor, crate), sorted(claim, crate, trapCrate, dig, dugFloor, nextDig));
    }

    @Test
    void markedEnemyOnATileIsCapturedBeforeOurOwnAndTheOtherEnemies() {
        EntityData entityData = new DefaultEntityData();
        TaskManager.TaskWorkerPriority unmarked = capture(entityData, 0, 105);
        TaskManager.TaskWorkerPriority markedByAnother = capture(entityData, 1 << 4, 105);
        TaskManager.TaskWorkerPriority own = pair(TaskType.RESCUE_CREATURE, 0, 105);
        TaskManager.TaskWorkerPriority marked = capture(entityData, 1 << 3 | 1 << 4, 105);
        List<TaskManager.TaskWorkerPriority> sorted = sorted(markedByAnother, unmarked, own, marked);

        assertEquals(List.of(marked, own), sorted.subList(0, 2));

        // The mark doesn't reach further than the tile
        TaskManager.TaskWorkerPriority nearer = capture(entityData, 0, 104);
        assertEquals(List.of(nearer, marked), sorted(marked, nearer));
    }

    private static TaskManager.TaskWorkerPriority capture(EntityData entityData, int marks, int points) {
        EntityId entityId = entityData.createEntity();
        entityData.setComponent(entityId, new CaptureMark(marks));
        ICreatureController creature = (ICreatureController) Proxy.newProxyInstance(ICreatureController.class.getClassLoader(),
                new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getEntityId" ->
                entityId;
            case "getPosition" ->
                WorldUtils.pointToVector3f(5, 5);
            case "hashCode" ->
                entityId.hashCode();
            case "equals" ->
                proxy == args[0];
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        return new TaskManager.TaskWorkerPriority(new CaptureEnemyCreatureTask(null, null, entityData, creature, (short) 3, null),
                null, points, Integer.MAX_VALUE, false, null);
    }

    private static Task dugFloorTask() {
        IMapTileInformation tile = (IMapTileInformation) Proxy.newProxyInstance(IMapTileInformation.class.getClassLoader(),
                new Class<?>[]{IMapTileInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "isSelected" ->
                false;
            case "getLocation" ->
                new Point(5, 5);
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        IMapDataInformation<?> mapData = (IMapDataInformation<?>) Proxy.newProxyInstance(IMapDataInformation.class.getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> tile);
        IMapController mapController = (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> mapData);
        return new ClaimTileTask(null, mapController, new Point(5, 5), (short) 3, true);
    }

    @Test
    void dropAreaStillComesFirst() {
        TaskManager.TaskWorkerPriority nextClaim = sameWorkPair(TaskType.CLAIM_TILE, 0, 101);
        TaskManager.TaskWorkerPriority claimNextToDrop = pair(TaskType.CLAIM_TILE, 0, 103, 1);

        assertEquals(List.of(claimNextToDrop, nextClaim), sorted(nextClaim, claimNextToDrop));
    }

    @Test
    void claimingRoomsIsClaimingToo() {
        assertTrue(TaskManager.isClaiming(task(TaskType.CLAIM_TILE, null)));
        assertTrue(TaskManager.isClaiming(task(TaskType.CLAIM_ROOM, null)));
        assertFalse(TaskManager.isClaiming(task(TaskType.CLAIM_WALL, null)));
        assertTrue(TaskManager.isDigging(task(TaskType.DIG_TILE, null)));
        assertFalse(TaskManager.isDigging(task(TaskType.CLAIM_TILE, null)));
    }

    @Test
    void onlyFreeDiggingTheImpCanReachCountsAsMoreDigging() {

        // A digging imp with gold only digs on if there is a free dig task it can reach, otherwise it brings
        // its gold home first
        assertTrue(TaskManager.hasMoreDigging(List.of(digTask(false, true)), null));
        assertFalse(TaskManager.hasMoreDigging(List.of(digTask(true, true), digTask(false, false)), null));
        assertFalse(TaskManager.hasMoreDigging(List.of(task(TaskType.CLAIM_TILE, null)), null));
    }

    private static Task digTask(boolean full, boolean reachable) {
        return (Task) Proxy.newProxyInstance(Task.class.getClassLoader(), new Class<?>[]{Task.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getTaskType" ->
                TaskType.DIG_TILE;
            case "isFull" ->
                full;
            case "canAssign" ->
                reachable;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
    }

    private static List<TaskManager.TaskWorkerPriority> sorted(TaskManager.TaskWorkerPriority... pairs) {
        List<TaskManager.TaskWorkerPriority> result = new ArrayList<>(List.of(pairs));
        result.sort(new TaskWorkerPriorityComparator());
        return result;
    }

    private static TaskManager.TaskWorkerPriority pair(TaskType taskType, int assignees, int points) {
        return pair(taskType, assignees, points, Integer.MAX_VALUE);
    }

    private static TaskManager.TaskWorkerPriority pair(TaskType taskType, int assignees, int points, int dropRing) {
        return new TaskManager.TaskWorkerPriority(task(taskType, assignees, points, null), null, points, dropRing, false, null);
    }

    /**
     * A task of the same kind as the worker's work, digging on or claiming on
     */
    private static TaskManager.TaskWorkerPriority sameWorkPair(TaskType taskType, int assignees, int points) {
        return new TaskManager.TaskWorkerPriority(task(taskType, assignees, points, null), null, points, Integer.MAX_VALUE, true, null);
    }

    private static Task task(TaskType taskType, Point location) {
        return task(taskType, 0, 0, location);
    }

    private static Task task(TaskType taskType, int assignees, int points, Point location) {
        return (Task) Proxy.newProxyInstance(Task.class.getClassLoader(), new Class<?>[]{Task.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getTaskType" ->
                taskType;
            case "getAssigneeCount" ->
                assignees;
            case "getTaskLocation" ->
                location;
            case "getTaskCreated" ->
                CREATED;
            case "toString" ->
                taskType + " (" + assignees + " workers, " + points + " points)";
            case "hashCode" ->
                System.identityHashCode(proxy);
            case "equals" ->
                proxy == args[0];
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
    }

}
