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

/**
 * On a Combat Pit or a Torture Chamber: the game time the next water drips from
 * its ceiling, and the game time flies next buzz over its floor.
 */
public final class RoomDrips implements EntityComponent {

    public double nextDripTime;
    public double nextFliesTime;

    public RoomDrips() {
        // For serialization
    }

    public RoomDrips(double nextDripTime, double nextFliesTime) {
        this.nextDripTime = nextDripTime;
        this.nextFliesTime = nextFliesTime;
    }

}
