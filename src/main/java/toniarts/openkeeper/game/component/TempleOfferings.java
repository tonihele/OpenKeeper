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
 * What was sacrificed to a Temple lately and completed no recipe yet, the
 * latest last
 */
public final class TempleOfferings implements EntityComponent {

    /**
     * The values of the
     * {@link toniarts.openkeeper.tools.convert.map.Variable.SacrificeType}
     */
    public int[] types;
    public short[] ids;
    public int[] levels;

    public TempleOfferings() {
        // For serialization
    }

    public TempleOfferings(int[] types, short[] ids, int[] levels) {
        this.types = types;
        this.ids = ids;
        this.levels = levels;
    }

}
