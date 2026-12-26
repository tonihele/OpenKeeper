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
 * A creature struck by lightning. DK II keeps a lightning timer on the
 * creature (DKII.EXE 0x4AF1E0 starts it at 20 game ticks). While it runs,
 * electric arcs jump over the creature's body each time its animation changes
 * (0x48BE50). The component stays when the time is up, like the timer that
 * stays at 0.
 */
public final class LightningStruck implements EntityComponent {

    public double startTime;
    public double endTime;

    public LightningStruck() {
        // For serialization
    }

    public LightningStruck(double startTime, double endTime) {
        this.startTime = startTime;
        this.endTime = endTime;
    }

}
