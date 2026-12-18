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
 * The mana of a player, kept on the player's entity next to
 * {@link KeeperComponent}. Not to be mixed with {@link Mana}, which is the
 * mana an entity generates or drains.
 */
public final class PlayerMana implements EntityComponent {

    public int mana;
    public int maxMana;
    public int manaGain;
    public int manaLoose;

    public PlayerMana() {
        // For serialization
    }

    public PlayerMana(int mana, int maxMana, int manaGain, int manaLoose) {
        this.mana = mana;
        this.maxMana = maxMana;
        this.manaGain = manaGain;
        this.manaLoose = manaLoose;
    }

}
