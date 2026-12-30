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
package toniarts.openkeeper.game.component;

import com.simsilica.es.EntityComponent;
import toniarts.openkeeper.utils.Point;

/**
 * Marks a hero that wrecks the keepers' rooms on its way (the DESTROY_ROOMS
 * flag)
 */
public final class RoomDestroyer implements EntityComponent {

    /**
     * The tile the hero was last on, {@code null} while it has no position. It
     * only looks for a room to wreck when it steps on a new tile
     */
    public Point lastTile;

    public RoomDestroyer() {
        // For serialization
    }

    public RoomDestroyer(Point lastTile) {
        this.lastTile = lastTile;
    }

}
