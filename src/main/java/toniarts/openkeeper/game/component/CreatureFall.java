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

import com.jme3.math.Vector3f;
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
        PORTAL_DROP
    }

    public FallType fallType = FallType.DROPPED;
    public boolean thrown; // Flies with its velocity, or just drops
    public Vector3f velocity = new Vector3f(); // Tiles per turn. Never null, that can't be sent to the clients
    public int damage; // Taken on landing

    public CreatureFall() {
        // For serialization
    }

    /**
     * A creature thrown through the air, it flies with gravity and bounces off
     * the walls
     *
     * @param velocity tiles per turn
     * @param damage the damage it takes as it lands
     */
    public CreatureFall(Vector3f velocity, int damage) {
        this.thrown = true;
        this.velocity = velocity;
        this.damage = damage;
    }

    public CreatureFall(FallType fallType) {
        this.fallType = fallType;
    }

}
