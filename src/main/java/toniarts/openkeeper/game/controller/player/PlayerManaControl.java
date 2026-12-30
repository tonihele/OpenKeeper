/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.game.controller.player;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import java.util.Map;
import toniarts.openkeeper.game.component.KeeperComponent;
import toniarts.openkeeper.game.component.PlayerMana;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;

/**
 * The player's mana, kept in the {@link PlayerMana} component on the player's
 * entity
 *
 * @author ArchDemon
 */
public final class PlayerManaControl {

    private final Keeper keeper;
    private final EntityData entityData;

    public PlayerManaControl(Keeper keeper, EntityData entityData,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings) {
        this.keeper = keeper;
        this.entityData = entityData;

        setMana(new PlayerMana(0, (int) gameSettings.get(MiscType.MAXIMUM_MANA_THRESHOLD).getValue(), 0, 0));
    }

    /**
     * Updates gain and loose and adds/removes mana accordingly to the player
     *
     * @param gain mana gain
     * @param loose mana loose
     * @param manaRegeneration the mana regeneration option of the game: 0 is
     * low, 1 normal and 2 high
     */
    public void updateMana(int gain, int loose, int manaRegeneration) {
        PlayerMana mana = getPlayerMana();

        // Like DK II (0x4C10E0), low halves the change of the second, rounding towards zero, and high doubles it. That
        // goes for a loss too
        int change = switch (manaRegeneration) {
            case 0 -> (gain - loose) / 2;
            case 2 -> (gain - loose) * 2;
            default -> gain - loose;
        };
        setMana(new PlayerMana(limit(mana.mana + change, mana.maxMana), mana.maxMana, gain, loose));
    }

    public void addMana(int value) {
        PlayerMana mana = getPlayerMana();
        setMana(new PlayerMana(limit(mana.mana + value, mana.maxMana), mana.maxMana, mana.manaGain, mana.manaLoose));
    }

    /**
     * Get the player's mana
     *
     * @return the mana, its maximum, gain and loose
     */
    public PlayerMana getPlayerMana() {
        return entityData.getComponent(getEntityId(), PlayerMana.class);
    }

    public int getMana() {
        return getPlayerMana().mana;
    }

    /**
     * Get the mana the player can spend, the mana less what is being drained
     *
     * @return the available mana
     */
    public int getAvailableMana() {
        PlayerMana mana = getPlayerMana();
        return mana.mana - mana.manaLoose;
    }

    public boolean hasEnoughMana(int manaDrain) {
        PlayerMana mana = getPlayerMana();
        return mana.mana - manaDrain + mana.manaGain - mana.manaLoose > 0;
    }

    private static int limit(int value, int maxMana) {
        return Math.min(Math.max(0, value), maxMana);
    }

    private void setMana(PlayerMana mana) {
        entityData.setComponent(getEntityId(), mana);
    }

    private EntityId getEntityId() {
        return entityData.findEntity(new FieldFilter(KeeperComponent.class, "playerId", keeper.getId()), KeeperComponent.class);
    }
}
