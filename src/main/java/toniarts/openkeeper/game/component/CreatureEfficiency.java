/*
 * Copyright (C) 2014-2017 OpenKeeper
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
 * Entity efficiency, for working etc.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureEfficiency implements EntityComponent {

    /**
     * What a slap and the work the keeper dropped the creature for each add
     * (DKII.EXE 0x489589)
     */
    public static final int WORK_BONUS = 10;

    public int efficiencyPercentage;

    public CreatureEfficiency() {
        // For serialization
    }

    public CreatureEfficiency(int efficiencyPercentage) {
        this.efficiencyPercentage = efficiencyPercentage;
    }

}
