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
package toniarts.openkeeper.game.component;

import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.utils.Point;

/** A scout reporting a threat, or a guard on the way to the reported tile. */
public final class GuardCall implements EntityComponent {

    public short ownerId;
    public Point threat;
    /** The scout's destination. Null for a responding guard. */
    public EntityId room;
    public int strength;

    public GuardCall() {
        // For serialization
    }

    public GuardCall(short ownerId, Point threat, EntityId room, int strength) {
        this.ownerId = ownerId;
        this.threat = threat;
        this.room = room;
        this.strength = strength;
    }
}
