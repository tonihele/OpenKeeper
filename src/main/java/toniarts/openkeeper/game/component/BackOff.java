/*
 * Copyright (C) 2014-2017 OpenKeeper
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
 * A fighting creature's fear of the enemies it fights. When the threat on it
 * stays over its fear, it backs off from its target for a while
 */
public final class BackOff implements EntityComponent {

    /**
     * Fight checks in a row that found the threat over our fear
     */
    public int overThreatChecks;

    /**
     * The game time the back-off ends
     */
    public double endTime;

    /**
     * The game time we dropped out of the fight without withdrawing
     */
    public double dropOutTime;

    /**
     * The tile we stood on then, {@code null} when we didn't drop out
     */
    public Point dropOutTile;

    public BackOff() {
        // For serialization
    }

    public BackOff(int overThreatChecks, double endTime) {
        this.overThreatChecks = overThreatChecks;
        this.endTime = endTime;
    }

    public BackOff(BackOff backOff, double dropOutTime, Point dropOutTile) {
        this(backOff.overThreatChecks, backOff.endTime);
        this.dropOutTime = dropOutTime;
        this.dropOutTile = dropOutTile;
    }

}
