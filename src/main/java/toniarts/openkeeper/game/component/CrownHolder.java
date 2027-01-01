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
 * The player that the level script shows as the crown holder (the Display
 * Slab Owner action). The level has one at most, on an entity of its own
 */
public final class CrownHolder implements EntityComponent {

    public short playerId;

    /**
     * For serialization
     */
    public CrownHolder() {
    }

    /**
     * The crown holder
     *
     * @param playerId the player that holds the crown
     */
    public CrownHolder(short playerId) {
        this.playerId = playerId;
    }

}
