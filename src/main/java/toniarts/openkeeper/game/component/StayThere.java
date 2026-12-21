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
 * A chicken that a creature has picked to eat. It stops and pecks where it is
 * until it is eaten or the time runs out, like DK II's StayThere
 */
public final class StayThere implements EntityComponent {

    /**
     * Game time when the chicken may move again
     */
    public double endTime;

    public StayThere() {
        // For serialization
    }

    public StayThere(double endTime) {
        this.endTime = endTime;
    }

}
