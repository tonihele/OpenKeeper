/*
 * Copyright (C) 2014-2018 OpenKeeper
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
 * Until the physics handle this etc. This also determines what happens when we
 * land
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureFall implements EntityComponent {

    public enum FallType {

        /**
         * Dropped from the hand, lands stunned
         */
        DROPPED,
        /**
         * Conjured, comes down standing
         */
        CONJURED,
        /**
         * Dropped on the middle of its keeper's portal, falls through the floor
         * and leaves the dungeon
         */
        PORTAL_DROP,
        /**
         * Dropped into a Temple's pool, sinks to the bottom and is sacrificed
         * there
         */
        POOL_DROP
    }

    public FallType fallType = FallType.DROPPED;

    public CreatureFall() {
        // For serialization
    }

    public CreatureFall(FallType fallType) {
        this.fallType = fallType;
    }

}
