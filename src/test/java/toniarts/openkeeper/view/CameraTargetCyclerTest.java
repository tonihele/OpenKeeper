/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.view;

import com.jme3.math.Vector3f;
import com.simsilica.es.ComponentFilter;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import static org.junit.jupiter.api.Assertions.*;

class CameraTargetCyclerTest {
    private static final short PLAYER = 3;
    private static final short ENEMY = 4;
    private static final short TYPE = 1;
    private static final short LAIR = 1;
    private static final short TREASURY = 2;
    private TrackingEntityData data;
    private CameraTargetCycler cycling;

    @BeforeEach
    void setUp() {
        data = new TrackingEntityData();
        // Rejects direct lookups and all client-side entity mutations.
        cycling = new CameraTargetCycler(new ClientEntityData(data), PLAYER);
    }

    @AfterEach
    void tearDown() {
        cycling.close();
        data.close();
    }

    @Test
    void cyclesBuiltDoorsAndBlueprintsByTypeAndWraps() {
        door(TYPE, PLAYER, false, 1);
        door(TYPE, ENEMY, false, 2);
        door((short) 2, PLAYER, false, 3);
        door(TYPE, PLAYER, true, 4);
        assertEquals(position(1), cycling.nextDoor(TYPE));
        assertEquals(position(4), cycling.nextDoor(TYPE));
        assertEquals(position(1), cycling.nextDoor(TYPE));
        assertEquals(position(3), cycling.nextDoor((short) 2));
        assertEquals(position(4), cycling.nextDoor(TYPE));
    }

    @Test
    void cyclesTrapsAndBlueprintsSeparatelyFromDoorsIncludingBarricades() {
        EntityId barricade = door(TYPE, PLAYER, true, 1);
        // Barricades have trap gameplay data as well as their door identity.
        data.setComponent(barricade, new TrapComponent(TYPE));
        trap(TYPE, PLAYER, false, 2);
        trap(TYPE, ENEMY, true, 3);
        trap(TYPE, PLAYER, true, 4);
        trap((short) 2, PLAYER, false, 5);
        assertEquals(position(1), cycling.nextDoor(TYPE));
        assertEquals(position(2), cycling.nextTrap(TYPE));
        assertEquals(position(4), cycling.nextTrap(TYPE));
        assertEquals(position(2), cycling.nextTrap(TYPE));
        assertEquals(position(5), cycling.nextTrap((short) 2));
        assertEquals(position(1), cycling.nextDoor(TYPE));
    }

    @Test
    void followsSalesRemovalCaptureAndPositionChangesBetweenClicks() {
        EntityId first = door(TYPE, PLAYER, false, 1);
        EntityId second = door(TYPE, PLAYER, true, 2);
        EntityId third = door(TYPE, PLAYER, false, 3);
        EntityId enemy = door(TYPE, ENEMY, false, 4);
        assertEquals(position(1), cycling.nextDoor(TYPE));
        assertEquals(position(2), cycling.nextDoor(TYPE));
        data.removeEntity(first); // Removing an earlier entry must not skip the next identity.
        data.removeEntity(second); // Includes selling the most recently visited instance.
        data.setComponent(third, new Position(0, position(7)));
        assertEquals(position(7), cycling.nextDoor(TYPE));
        data.setComponent(third, new Owner(ENEMY, PLAYER)); // Actual owner decides, not controlId.
        assertNull(cycling.nextDoor(TYPE));
        data.setComponent(enemy, new Owner(PLAYER, PLAYER));
        assertEquals(position(4), cycling.nextDoor(TYPE));
    }

    @Test
    void skipsRemovedTrapViewsAndUsesLatestBlueprintAndOwnerData() {
        EntityId first = trap(TYPE, PLAYER, true, 1);
        EntityId second = trap(TYPE, PLAYER, false, 2);
        assertEquals(position(1), cycling.nextTrap(TYPE));
        data.removeComponent(second, TrapViewState.class);
        data.setComponent(first, new TrapViewState(TYPE, false)); // Blueprint completes in place.
        assertEquals(position(1), cycling.nextTrap(TYPE));
        data.setComponent(first, new Owner(ENEMY, ENEMY));
        assertNull(cycling.nextTrap(TYPE));
        data.setComponent(first, new Owner(PLAYER, PLAYER));
        assertEquals(position(1), cycling.nextTrap(TYPE));
    }

    @Test
    void emptyOrIncompleteSetsDoNothingAndReturnedPositionsAreCopies() {
        assertNull(cycling.nextDoor(TYPE));
        assertNull(cycling.nextTrap(TYPE));
        var incomplete = data.createEntity();
        data.setComponents(incomplete, new DoorViewState(TYPE, false, true, false), new Owner(PLAYER, PLAYER));
        assertNull(cycling.nextDoor(TYPE));
        EntityId id = trap(TYPE, PLAYER, true, 3);
        cycling.nextTrap(TYPE).set(99, 99, 99);
        assertEquals(position(3), data.getComponent(id, Position.class).position);
        assertEquals(position(3), cycling.nextTrap(TYPE));
    }

    @Test
    void consumesAllSubscriptionsWithoutClicksAndKeepsCyclePosition() {
        EntityId firstDoor = door(TYPE, PLAYER, true, 1);
        EntityId secondDoor = door(TYPE, PLAYER, false, 2);
        EntityId firstTrap = trap(TYPE, PLAYER, true, 3);
        EntityId capturedTrap = trap(TYPE, ENEMY, false, 4);
        EntityId firstRoom = room(LAIR, PLAYER, new Point(5, 5));
        EntityId capturedRoom = room(LAIR, ENEMY, new Point(6, 6));

        assertEquals(3, data.subscriptions.size());

        // No camera navigation is needed to consume any subscription.
        cycling.update();
        assertSubscriptionsDrained();

        assertTrue(data.subscriptions.get(0).containsId(firstDoor));
        assertTrue(data.subscriptions.get(1).containsId(firstTrap));
        assertFalse(data.subscriptions.get(1).containsId(capturedTrap));
        assertTrue(data.subscriptions.get(2).containsId(firstRoom));
        assertFalse(data.subscriptions.get(2).containsId(capturedRoom));

        assertEquals(position(1), cycling.nextDoor(TYPE));
        assertEquals(position(3), cycling.nextTrap(TYPE));
        assertEquals(roomPosition(5), cycling.nextRoom(LAIR));

        data.removeEntity(firstDoor);
        data.setComponent(secondDoor, new Position(0, position(7)));
        data.setComponent(firstTrap, new Owner(ENEMY, ENEMY));
        data.setComponent(capturedTrap, new Owner(PLAYER, PLAYER));
        data.removeEntity(firstRoom);
        data.setComponent(capturedRoom, new Owner(PLAYER, PLAYER));

        cycling.update();
        assertSubscriptionsDrained();

        assertFalse(data.subscriptions.get(0).containsId(firstDoor));
        assertFalse(data.subscriptions.get(1).containsId(firstTrap));
        assertTrue(data.subscriptions.get(1).containsId(capturedTrap));
        assertFalse(data.subscriptions.get(2).containsId(firstRoom));
        assertTrue(data.subscriptions.get(2).containsId(capturedRoom));

        assertEquals(position(7), cycling.nextDoor(TYPE));
        assertEquals(position(4), cycling.nextTrap(TYPE));
        assertEquals(roomPosition(6), cycling.nextRoom(LAIR));

        // Background updates must not advance the camera's per-type cursor.
        door(TYPE, PLAYER, false, 8);
        trap(TYPE, PLAYER, false, 9);
        room(LAIR, PLAYER, new Point(10, 10));

        cycling.update();
        cycling.update();
        assertSubscriptionsDrained();

        assertEquals(position(8), cycling.nextDoor(TYPE));
        assertEquals(position(9), cycling.nextTrap(TYPE));
        assertEquals(roomPosition(10), cycling.nextRoom(LAIR));
    }

    @Test
    void cyclesOwnedRoomsByTypeAndWraps() {
        room(LAIR, PLAYER, new Point(1, 1));
        room(LAIR, ENEMY, new Point(2, 2));
        room(TREASURY, PLAYER, new Point(3, 3));
        room(LAIR, PLAYER, new Point(4, 4));

        assertEquals(roomPosition(1), cycling.nextRoom(LAIR));
        assertEquals(roomPosition(4), cycling.nextRoom(LAIR));
        assertEquals(roomPosition(1), cycling.nextRoom(LAIR));
        assertEquals(roomPosition(3), cycling.nextRoom(TREASURY));
        assertEquals(roomPosition(4), cycling.nextRoom(LAIR));
    }

    @Test
    void followsRoomRemovalDestructionAndCaptureBetweenClicks() {
        EntityId first = room(LAIR, PLAYER, new Point(1, 1));
        EntityId second = room(LAIR, PLAYER, new Point(2, 2));
        EntityId enemy = room(LAIR, ENEMY, new Point(3, 3));

        assertEquals(roomPosition(1), cycling.nextRoom(LAIR));

        data.removeEntity(second);
        assertEquals(roomPosition(1), cycling.nextRoom(LAIR));

        data.setComponent(enemy, new Owner(PLAYER, PLAYER));
        assertEquals(roomPosition(3), cycling.nextRoom(LAIR));

        data.setComponent(first,
                new RoomComponent(LAIR, true, new Point(1, 1)));
        data.setComponent(enemy, new Owner(ENEMY, ENEMY));

        assertNull(cycling.nextRoom(LAIR));

        room(LAIR, PLAYER, new Point(4, 4));
        assertEquals(roomPosition(4), cycling.nextRoom(LAIR));
    }

    @Test
    void keepsRoomCyclePositionWhenOtherRoomsChange() {
        EntityId first = room(LAIR, PLAYER, new Point(1, 1));
        room(LAIR, PLAYER, new Point(2, 2));
        EntityId third = room(LAIR, PLAYER, new Point(3, 3));

        assertEquals(roomPosition(1), cycling.nextRoom(LAIR));
        assertEquals(roomPosition(2), cycling.nextRoom(LAIR));

        data.removeEntity(first);
        data.setComponent(third,
                new RoomComponent(LAIR, false, new Point(7, 7)));

        assertEquals(roomPosition(7), cycling.nextRoom(LAIR));
    }

    @Test
    void ignoresMissingRoomLocationsAndDoesNothingAfterCleanup() {
        room(LAIR, PLAYER, null);
        assertNull(cycling.nextRoom(LAIR));

        room(LAIR, PLAYER, new Point(1, 1));

        cycling.close();
        cycling.close();

        assertDoesNotThrow(cycling::update);
        assertNull(cycling.nextRoom(LAIR));
        assertNull(cycling.nextDoor(TYPE));
        assertNull(cycling.nextTrap(TYPE));
    }

    @Test
    void continuesCyclingAfterSelectedRoomIsRemoved() {
        room(LAIR, PLAYER, new Point(1, 1));
        EntityId second = room(LAIR, PLAYER, new Point(2, 2));
        room(LAIR, PLAYER, new Point(3, 3));

        assertEquals(roomPosition(1), cycling.nextRoom(LAIR));
        assertEquals(roomPosition(2), cycling.nextRoom(LAIR));

        data.removeEntity(second);

        assertEquals(roomPosition(3), cycling.nextRoom(LAIR));
        assertEquals(roomPosition(1), cycling.nextRoom(LAIR));
    }

    @Test
    void randomRoomIsAnyOwnRoomButTheOldest() {
        room(LAIR, PLAYER, new Point(1, 1));
        room(LAIR, ENEMY, new Point(2, 2));
        room(TREASURY, PLAYER, new Point(3, 3));
        assertNull(cycling.randomRoom(), "2 rooms are too few");

        room(LAIR, PLAYER, new Point(4, 4));
        Set<Vector3f> shown = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            shown.add(cycling.randomRoom());
        }
        assertEquals(Set.of(roomPosition(3), roomPosition(4)), shown);
    }

    private void assertSubscriptionsDrained() {
        for (EntitySet subscription : data.subscriptions) {
            assertFalse(subscription.applyChanges(), "Pending changes must be consumed without clicking");
        }
    }

    private EntityId door(short type, short owner, boolean blueprint, int x) {
        EntityId id = data.createEntity();
        data.setComponents(id, new DoorViewState(type, false, blueprint, false),
                new Owner(owner, owner), new Position(0, position(x)));
        return id;
    }

    private EntityId trap(short type, short owner, boolean blueprint, int x) {
        EntityId id = data.createEntity();
        data.setComponents(id, new TrapViewState(type, blueprint),
                new Owner(owner, owner), new Position(0, position(x)));
        return id;
    }

    private EntityId room(short type, short owner, Point location) {
        EntityId id = data.createEntity();
        data.setComponents(id,
                new RoomComponent(type, false, location),
                new Owner(owner, owner));
        return id;
    }

    private static Vector3f roomPosition(int x) {
        return WorldUtils.pointToVector3f(new Point(x, x));
    }

    private static Vector3f position(int x) {
        return new Vector3f(x, 1, x);
    }

    private static final class TrackingEntityData extends DefaultEntityData {
        private final List<EntitySet> subscriptions = new ArrayList<>();

        @Override
        public EntitySet getEntities(ComponentFilter filter, Class... types) {
            EntitySet entities = super.getEntities(filter, types);
            subscriptions.add(entities);
            return entities;
        }
    }
}
