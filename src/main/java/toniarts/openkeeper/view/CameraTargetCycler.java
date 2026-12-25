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
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Selects camera targets among owned rooms, doors and traps,
 * including door and trap blueprints.
 */
public final class CameraTargetCycler implements AutoCloseable {

    private static final int MIN_TOUR_ROOMS = 3;

    private final EntitySet doors;
    private final EntitySet traps;
    private final EntitySet rooms;
    private final Map<Short, EntityId> lastDoors = new HashMap<>();
    private final Map<Short, EntityId> lastTraps = new HashMap<>();
    private final Map<Short, EntityId> lastRooms = new HashMap<>();
    private boolean closed;

    public CameraTargetCycler(EntityData entityData, short playerId) {
        var owner = new FieldFilter(Owner.class, "ownerId", playerId);
        doors = entityData.getEntities(owner, DoorViewState.class, Owner.class, Position.class);
        traps = entityData.getEntities(owner, TrapViewState.class, Owner.class, Position.class);
        rooms = entityData.getEntities(owner, RoomComponent.class, Owner.class);
    }

    /** Consume replicated changes every frame, even when no icon is clicked. */
    public void update() {
        if (closed) {
            return;
        }
        doors.applyChanges();
        traps.applyChanges();
        rooms.applyChanges();
    }

    public Vector3f nextDoor(short doorId) {
        return next(doors, lastDoors, doorId,
                entity -> entity.get(DoorViewState.class).doorId == doorId,
                entity -> entity.get(Position.class).position.clone());
    }

    public Vector3f nextTrap(short trapId) {
        return next(traps, lastTraps, trapId,
                entity -> entity.get(TrapViewState.class).trapId == trapId,
                entity -> entity.get(Position.class).position.clone());
    }

    public Vector3f nextRoom(short roomId) {
        return next(rooms, lastRooms, roomId,
                entity -> {
                    RoomComponent room = entity.get(RoomComponent.class);
                    return room.roomId == roomId
                            && !room.destroyed
                            && room.location != null;
                },
                entity -> WorldUtils.pointToVector3f(
                        entity.get(RoomComponent.class).location));
    }

    /**
     * One of the rooms at random, for the tour of an idle keeper's dungeon.
     * DK II never picks the room the keeper has had the longest, and doesn't
     * mind the same room twice (DKII.EXE 0x409990).
     *
     * @return the centre of the room, or {@code null} with less than 3 rooms
     */
    public Vector3f randomRoom() {
        if (closed) {
            return null;
        }

        rooms.applyChanges();
        List<Point> centres = rooms.stream()
                .sorted(Comparator.comparingLong(entity -> entity.getId().getId()))
                .map(entity -> entity.get(RoomComponent.class))
                .filter(room -> !room.destroyed && room.location != null)
                .map(room -> room.location)
                .toList();
        return centres.size() < MIN_TOUR_ROOMS ? null
                : WorldUtils.pointToVector3f(Utils.getRandomItem(centres.subList(1, centres.size())));
    }

    // TODO: Verify cycling order against DKII, including whether the last
    // selection is remembered per type and how removed entities affect cycling.
    private Vector3f next(EntitySet entities,
            Map<Short, EntityId> previous, short typeId,
            Predicate<Entity> matches,
            Function<Entity, Vector3f> position) {

        if (closed) {
            return null;
        }

        // Refresh on every click, including while the game is paused.
        entities.applyChanges();

        EntityId last = previous.get(typeId);
        Entity first = null;
        Entity following = null;

        for (Entity entity : entities) {
            if (!matches.test(entity)) {
                continue;
            }

            long id = entity.getId().getId();

            if (first == null || id < first.getId().getId()) {
                first = entity;
            }

            if (last != null && id > last.getId() && (following == null || id < following.getId().getId())) {
                following = entity;
            }
        }

        Entity selected = following != null ? following : first;

        if (selected == null) {
            previous.remove(typeId);
            return null;
        }

        previous.put(typeId, selected.getId());
        // The position extractor must not expose mutable replicated component data.
        return position.apply(selected);
    }

    @Override
    public void close() {
        if (!closed) {
            closed = true;
            doors.release();
            traps.release();
            rooms.release();
            lastDoors.clear();
            lastTraps.clear();
            lastRooms.clear();
        }
    }
}
