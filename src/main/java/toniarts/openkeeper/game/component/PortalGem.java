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
 * Basically a tagging component for owning a portal gem... Since nobody can't
 * really own anything, just gold, this is the easiest way
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PortalGem implements EntityComponent {

    /**
     * Who the gem belongs to. In DK II the gem stays an object of its own
     * while it is carried, so it keeps the owner it was made with: the owner
     * of the creature it was attached to (DKII.EXE 0x49AC80). A dropped gem
     * still has it (0x48B3A0).
     */
    public short ownerId;

    public PortalGem() {
        // For serialization
    }

    public PortalGem(short ownerId) {
        this.ownerId = ownerId;
    }

}
