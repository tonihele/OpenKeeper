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
package toniarts.openkeeper.game.event;

import com.simsilica.event.EventType;

/**
 * Holds server side event types, raised where the game logic learns of
 * something so that other parts don't have to look for it every tick
 */
public final class ServerEvents {

    /**
     * A creature looked for a room its keeper has none of
     */
    public static final EventType<RoomWanted> ROOM_WANTED = EventType.create("RoomWanted", RoomWanted.class);

    /**
     * A creature looked for a room and found the rooms of the kind its keeper
     * has full
     */
    public static final EventType<RoomWanted> ROOM_TOO_SMALL = EventType.create("RoomTooSmall", RoomWanted.class);

    /**
     * A keeper took a room from another keeper
     */
    public static final EventType<RoomTaken> ROOM_TAKEN = EventType.create("RoomTaken", RoomTaken.class);

    /**
     * Another keeper took one of a keeper's rooms
     */
    public static final EventType<RoomTaken> ROOM_LOST = EventType.create("RoomLost", RoomTaken.class);

    /**
     * Something of a keeper was attacked
     */
    public static final EventType<KeeperAttacked> KEEPER_ATTACKED = EventType.create("KeeperAttacked", KeeperAttacked.class);

    /**
     * A creature turned unhappy or angry
     */
    public static final EventType<CreatureUpset> CREATURE_UPSET = EventType.create("CreatureUpset", CreatureUpset.class);

    /**
     * A player got a living creature: it entered the game or changed owner
     */
    public static final EventType<PlayerCreature> PLAYER_CREATURE_ADDED = EventType.create("PlayerCreatureAdded", PlayerCreature.class);

    /**
     * A player lost a living creature: it died, left the game or changed
     * owner
     */
    public static final EventType<PlayerCreature> PLAYER_CREATURE_REMOVED = EventType.create("PlayerCreatureRemoved", PlayerCreature.class);

    private ServerEvents() {
        // Just collection of events we can use with our event bus
    }

}
