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
 * When a trap last showed its idle effect, the Freeze Trap's cold mist for one
 */
public final class TrapIdleEffect implements EntityComponent {

    /**
     * Game time of the last idle effect, or of the placing of a trap that
     * hasn't shown one yet
     */
    public double lastTime;

    public TrapIdleEffect() {
        // For serialization
    }

    public TrapIdleEffect(double lastTime) {
        this.lastTime = lastTime;
    }

}
