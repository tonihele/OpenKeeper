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
 * A door whose lock has been picked. It stays open, for anyone, until the time
 * runs out, like DK II's lock picked timer (DKII.EXE 0x4A6DF0 sets it, the
 * door's update 0x4A55F0 counts it down and holds the door open meanwhile).
 */
public final class DoorPicked implements EntityComponent {

    /**
     * The lock has just been picked, the door's timer starts again from the
     * level's DOOR_PICKED_TIME_SECONDS
     */
    public static final double PICKED_NOW = -1;

    /**
     * How long the door still stays open, in seconds, or {@link #PICKED_NOW}
     */
    public double timeLeft;

    public DoorPicked() {
        // For serialization
    }

    public DoorPicked(double timeLeft) {
        this.timeLeft = timeLeft;
    }

}
