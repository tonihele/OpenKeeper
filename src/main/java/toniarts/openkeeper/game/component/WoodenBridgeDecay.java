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

/** Marks a wooden bridge tile that burns away over lava, and how far it is. */
public final class WoodenBridgeDecay implements EntityComponent {

    /** The planks are black from here on */
    public static final int BURNT_STAGE = 4;
    /** The tile goes */
    public static final int GONE_STAGE = 8;

    public int stage;

    public WoodenBridgeDecay() {
    }

    public WoodenBridgeDecay(int stage) {
        this.stage = stage;
    }
}
