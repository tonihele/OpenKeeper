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
 * When the keeper's next pay day is and when the last one was, in game time.
 * The keeper's {@link PayDayClock} entity gets it when the clock starts.
 */
public final class PayDay implements EntityComponent {

    public double nextPayDay;
    /**
     * The last pay day, or the start of the clock before the first one
     */
    public double lastPayDay;

    /**
     * For serialization
     */
    public PayDay() {
    }

    /**
     * The pay days of a keeper
     *
     * @param nextPayDay the game time of the next pay day
     * @param lastPayDay the game time of the last pay day, or of the start of
     * the clock before the first one
     */
    public PayDay(double nextPayDay, double lastPayDay) {
        this.nextPayDay = nextPayDay;
        this.lastPayDay = lastPayDay;
    }

}
