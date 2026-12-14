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
 * A creature that is rising from its grave. Keeps how many of the sounds made
 * while rising have been played, one every 3 seconds from the start of the
 * state.
 */
public final class CreatureRising implements EntityComponent {

    public final int soundsPlayed;

    public CreatureRising() {
        // For serialization
        this.soundsPlayed = 0;
    }

    public CreatureRising(int soundsPlayed) {
        this.soundsPlayed = soundsPlayed;
    }
}
