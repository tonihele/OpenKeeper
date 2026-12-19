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
 * The level has been won. Set once, on the logic loop, in the same step that
 * sends the Horned Reaper for the Portal Gem. So whoever sees it also sees the
 * Reaper if one has been sent, and with no Reaper there is no gem to fetch.
 */
public final class LevelWon implements EntityComponent {

    /**
     * The keeper who won
     */
    public short playerId;

    public LevelWon() {
        // For serialization
    }

    public LevelWon(short playerId) {
        this.playerId = playerId;
    }

}
