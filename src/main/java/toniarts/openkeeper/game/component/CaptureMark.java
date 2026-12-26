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
 * The keepers' "take this one first" marks on a creature. The workers of a
 * keeper that has marked it capture it before the other knocked out creatures
 * on its tile (DK II's creature field 0x3F7).
 */
public final class CaptureMark implements EntityComponent {

    /**
     * The keepers that have marked it, a bit for each player id
     */
    public int players;

    public CaptureMark() {
        // For serialization
    }

    public CaptureMark(int players) {
        this.players = players;
    }

    /**
     * Tells whether a keeper has marked the creature
     *
     * @param playerId the keeper
     * @return true if the creature carries the keeper's mark
     */
    public boolean isMarkedBy(short playerId) {
        return (players & 1 << playerId) != 0;
    }

}
