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
 * The news a scout runs to a Guard Room with: where the enemy is and how
 * strong
 */
public final class GuardCall implements EntityComponent {

    /**
     * Where the enemy was when the scout set off
     */
    public Point enemyTile;

    /**
     * The threat the guards have to exceed
     */
    public int threatToMeet;

    public GuardCall() {
        // For serialization
    }

    public GuardCall(Point enemyTile, int threatToMeet) {
        this.enemyTile = enemyTile;
        this.threatToMeet = threatToMeet;
    }

}
