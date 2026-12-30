/*
 * Copyright (C) 2026 OpenKeeper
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
import com.simsilica.es.EntityId;
import toniarts.openkeeper.utils.Point;

/** A summoned Reaper approaching a chicken, then playing his stamp animation. */
public final class ReaperStamp implements EntityComponent {

    public EntityId chicken;
    public Point tile;
    public double endTime;

    public ReaperStamp() {
    }

    public ReaperStamp(EntityId chicken, Point tile, double endTime) {
        this.chicken = chicken;
        this.tile = tile;
        this.endTime = endTime;
    }

    public boolean isStamping() {
        return endTime > 0;
    }
}
