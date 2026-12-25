/*
 * Copyright (C) 2014-2019 OpenKeeper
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
 * On a creature the computer players have decided about: the computer players
 * whose workers carry it to the Prison before anybody else that lies on the
 * same tile, once it is knocked out (DK II creature +0x3F7).
 */
public final class KeeperAiPrisoner implements EntityComponent {

    /**
     * A bit for each player id
     */
    public int players;

    public KeeperAiPrisoner() {
        // For serialization
    }

    public KeeperAiPrisoner(int players) {
        this.players = players;
    }

}
