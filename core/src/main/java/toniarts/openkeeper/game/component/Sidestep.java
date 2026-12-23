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
 * A creature that is walking off the random step it took away from a trap or
 * other non-creature threat outside a fight. It is not scared again until it
 * has got there (DK II 0x488930)
 */
public final class Sidestep implements EntityComponent {

    /**
     * The tile the creature steps to
     */
    public Point tile;

    public Sidestep() {
        // For serialization
    }

    public Sidestep(Point tile) {
        this.tile = tile;
    }

}
