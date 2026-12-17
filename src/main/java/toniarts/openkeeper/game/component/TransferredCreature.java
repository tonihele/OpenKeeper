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
 * A creature taken along to the next level by the Transfer Creature special
 */
public final class TransferredCreature implements EntityComponent {

    public short ownerId;
    public short creatureId;
    public int level;

    public TransferredCreature() {
        // For serialization
    }

    public TransferredCreature(short ownerId, short creatureId, int level) {
        this.ownerId = ownerId;
        this.creatureId = creatureId;
        this.level = level;
    }
}
